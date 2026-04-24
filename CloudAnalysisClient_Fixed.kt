// ============================================================
// FILE: app/src/main/java/com/sentinelx/cloud/CloudAnalysisClient.kt
// REPLACES: The CloudAnalysisClient in RiskScoringOverlay.kt
//
// KEY CHANGES vs original:
// 1. Uses Firebase ID Token (via SessionManager) — not plain device_token
// 2. Fixed Android Keystore encryption — no more ByteArray(32) fallback
// 3. Removed certificate pinning placeholder (add back when domain is live)
// 4. Category returned from backend (no keyword detection)
// ============================================================

package com.sentinelx.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.sentinelx.auth.SessionManager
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
import javax.crypto.spec.GCMParameterSpec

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
        private const val API_BASE_URL = "https://api.sentinelx.app"
        private const val TIMEOUT_MS = 5000L
        private const val KEY_ALIAS = "sentinelx_aes_key"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        // Certificate pinning removed — add back once domain is live
        // Get hash with: openssl s_client -connect api.sentinelx.app:443 | openssl x509 -pubkey -noout | openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | base64
        .build()

    /**
     * Sends encrypted hash to cloud for analysis.
     * Returns null on failure (caller falls back to on-device score).
     *
     * IMPORTANT: Raw text is encrypted with AES-256-GCM before sending.
     * Firebase ID Token is used for authentication.
     */
    suspend fun analyzeText(
        messageHash: String,
        onDeviceScore: Float,
        text: String,           // Encrypted before sending
        sourceApp: String
    ): CloudResult? = withContext(Dispatchers.IO) {

        // Get fresh Firebase ID token — this is the ONLY authentication method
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
                    .url("$API_BASE_URL/v1/analyze")
                    .addHeader("Authorization", "Bearer $idToken")  // Firebase ID token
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

    /**
     * AES-256-GCM encryption using Android Keystore hardware-backed key.
     * NO ByteArray(32) fallback — if key cannot be created, throws exception.
     */
    fun encryptText(text: String): String {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv                              // 12 bytes, auto-generated
        val ciphertext = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        val combined = iv + ciphertext                  // Prepend IV for decryption
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    /**
     * Gets existing AES-256-GCM key from Android Keystore,
     * or generates a new hardware-backed one on first call.
     *
     * Hardware-backed = key never leaves the secure enclave.
     * No plaintext key material is ever accessible.
     */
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
                .setUserAuthenticationRequired(false) // Don't require biometric for detection
                .build()
            )
            keyGenerator.generateKey()
        }

        return (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)
            ?: throw RuntimeException("Failed to retrieve key from Android Keystore — should never happen")
    }
}


// ============================================================
// UPDATE NEEDED IN SentinelXAccessibilityService.kt
// ============================================================
// The existing analyzeText() in SentinelXAccessibilityService.kt calls:
//   cloudClient.analyzeText(messageHash, onDeviceScore, textLength, sourceApp, encryptedText)
//
// Update the call signature to use the new CloudAnalysisClient:
//   val cloudResult = cloudClient.analyzeText(
//       messageHash = onDeviceResult.messageHash,
//       onDeviceScore = onDeviceResult.scamProbability,
//       text = rawText,              // Encrypted inside analyzeText()
//       sourceApp = packageName
//   )
//
// And update the triggerOverlay() call to pass cloudResult?.category
// so the overlay shows the ML-based category from the cloud, not keyword rules.
