package com.example.minorproject.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.minorproject.auth.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

data class CloudResult(
    val scamProbability: Float,
    val category: String,
    val explanation: String,
    val modelVersion: String,
    val latencyMs: Long
)

class CloudAnalysisClient(private val context: Context) {

    companion object {
        private const val TAG = "CloudClient"
        private val API_BASE_URL = com.example.minorproject.BuildConfig.CLOUD_API_URL
        private const val TIMEOUT_MS = 5000L
        private const val KEY_ALIAS = "sentinelx_aes_key"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .build()

    private fun getBaseUrl(): String {
        val prefs = context.getSharedPreferences("sentinelx_settings", Context.MODE_PRIVATE)
        return prefs.getString("cloud_api_url", API_BASE_URL)?.takeIf { it.isNotBlank() } ?: API_BASE_URL
    }

    suspend fun analyzeText(
        messageHash: String,
        onDeviceScore: Float,
        text: String,
        sourceApp: String
    ): CloudResult? = withContext(Dispatchers.IO) {

        val idToken = SessionManager.getIdToken()
        if (idToken == null) {
            Log.w(TAG, "Cannot call cloud — no Firebase token. User may have been signed out.")
            return@withContext null
        }

        val result = withTimeoutOrNull(TIMEOUT_MS) {
            try {
                val encryptedPayload = encryptText(text)

                val payload = JSONObject().apply {
                    put("message_hash", messageHash)
                    put("on_device_score", onDeviceScore)
                    put("encrypted_payload", encryptedPayload)
                    put("source_app", sourceApp)
                    put("client_version", "1.0.0")
                }.toString()

                val request = Request.Builder()
                    .url("${getBaseUrl()}/v1/analyze")
                    .addHeader("Authorization", "Bearer $idToken")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()

                val startTime = System.currentTimeMillis()
                val response = client.newCall(request).execute()
                val networkLatency = System.currentTimeMillis() - startTime

                if (!response.isSuccessful) {
                    Log.w(TAG, "Cloud API error: HTTP ${response.code}")
                    return@withTimeoutOrNull null
                }

                val body = response.body?.string() ?: return@withTimeoutOrNull null
                val json = JSONObject(body)

                CloudResult(
                    scamProbability = json.getDouble("scam_probability").toFloat(),
                    category = json.optString("category", "unknown_scam"),
                    explanation = json.optString("explanation", ""),
                    modelVersion = json.optString("model_version", "unknown"),
                    latencyMs = networkLatency
                )
            } catch (e: Exception) {
                Log.w(TAG, "Cloud request failed: ${e.message}")
                null
            }
        }

        if (result == null) {
            Log.w(TAG, "Cloud analysis timed out or failed — on-device score will be used alone")
        }
        result
    }

    fun encryptText(text: String): String {
        val prefs = context.getSharedPreferences("sentinelx_settings", Context.MODE_PRIVATE)
        val customKeyB64 = prefs.getString("cloud_encryption_key", null)
        val key: SecretKey = if (!customKeyB64.isNullOrBlank()) {
            try {
                val keyBytes = Base64.decode(customKeyB64, Base64.DEFAULT)
                javax.crypto.spec.SecretKeySpec(keyBytes, "AES")
            } catch (_: Exception) {
                getOrCreateKey()
            }
        } else {
            getOrCreateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        val combined = iv + ciphertext
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }

        if (!keyStore.containsAlias(KEY_ALIAS)) {
            Log.i(TAG, "Generating new hardware-backed AES-256-GCM key in Android Keystore")
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .build()
            )
            keyGenerator.generateKey()
        }

        return (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)
            ?: throw RuntimeException("Failed to retrieve key from Android Keystore")
    }
}
