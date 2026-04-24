// ============================================================
// FILE: app/src/main/java/com/sentinelx/logging/SupabaseLogger.kt
// ============================================================
package com.sentinelx.logging

import android.util.Log
import com.sentinelx.auth.SessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import com.sentinelx.BuildConfig

object SupabaseLogger {

    private const val TAG = "SupabaseLogger"

    private val client by lazy {
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY
        ) {
            install(Postgrest)
        }
    }

    /**
     * Log detection result.
     * CRITICAL: Only the SHA-256 hash is stored. Raw text is NEVER logged.
     */
    suspend fun logDetection(
        textHash: String,           // SHA-256 of the message — never raw text
        onDeviceScore: Float,
        cloudScore: Float?,         // null if cloud was not called (score < 0.35)
        finalScore: Float,
        sourceApp: String,
        onDeviceLatencyMs: Long,
        cloudLatencyMs: Long?
    ) {
        val uid = SessionManager.currentUID() ?: run {
            Log.w(TAG, "Skipping log — user not authenticated")
            return
        }

        try {
            client.postgrest["detection_logs"].insert(
                buildMap {
                    put("uid", uid)
                    put("text_hash", textHash)
                    put("on_device_score", onDeviceScore)
                    cloudScore?.let { put("cloud_score", it) }
                    put("final_score", finalScore)
                    put("source_app", sourceApp)
                    put("latency_on_device_ms", onDeviceLatencyMs)
                    cloudLatencyMs?.let { put("latency_cloud_ms", it) }
                }
            )
            Log.d(TAG, "Detection logged: hash=${textHash.take(8)}... score=$finalScore")
        } catch (e: Exception) {
            // IMPORTANT: Logging failure must NEVER crash the detection pipeline
            Log.e(TAG, "Logging failed (non-fatal): ${e.message}")
        }
    }

    /**
     * Log user feedback on a detection.
     */
    suspend fun logFeedback(
        textHash: String,
        action: FeedbackAction
    ) {
        val uid = SessionManager.currentUID() ?: return
        try {
            client.postgrest["feedback"].insert(
                mapOf(
                    "uid" to uid,
                    "text_hash" to textHash,
                    "action" to action.name
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Feedback log failed: ${e.message}")
        }
    }

    /**
     * Get threat count for current user (for dashboard "Threats Detected" field).
     * Returns count of detections where final_score > 0.7 in last 30 days.
     */
    suspend fun getThreatCount(): Int {
        val uid = SessionManager.currentUID() ?: return 0
        return try {
            val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
            val result = client.postgrest["detection_logs"]
                .select {
                    filter {
                        eq("uid", uid)
                        gt("final_score", 0.7)
                        gt("created_at", thirtyDaysAgo)
                    }
                    count(io.github.jan.supabase.postgrest.query.Count.EXACT)
                }
            result.countOrNull()?.toInt() ?: 0
        } catch (e: Exception) {
            Log.e(TAG, "getThreatCount failed: ${e.message}")
            0
        }
    }

    /**
     * Get recent detections for dashboard history list.
     */
    suspend fun getRecentDetections(limit: Int = 10): List<DetectionLogEntry> {
        val uid = SessionManager.currentUID() ?: return emptyList()
        return try {
            client.postgrest["detection_logs"]
                .select {
                    filter { eq("uid", uid) }
                    order("created_at", ascending = false)
                    limit(limit.toLong())
                }
                .decodeList<DetectionLogEntry>()
        } catch (e: Exception) {
            Log.e(TAG, "getRecentDetections failed: ${e.message}")
            emptyList()
        }
    }

    enum class FeedbackAction { MARK_SAFE, BLOCK, REPORT }
}

data class DetectionLogEntry(
    val id: String,
    val uid: String,
    val text_hash: String,
    val final_score: Float,
    val source_app: String,
    val created_at: String
)


// ============================================================
// Supabase SQL Schema — Run once in Supabase SQL editor
// ============================================================
/*
CREATE TABLE detection_logs (
    id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    uid TEXT NOT NULL,
    text_hash TEXT NOT NULL,       -- SHA-256 ONLY. NEVER raw message text.
    on_device_score FLOAT NOT NULL,
    cloud_score FLOAT,             -- NULL when cloud not called (score < 0.35)
    final_score FLOAT NOT NULL,
    source_app TEXT,
    latency_on_device_ms INT,
    latency_cloud_ms INT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE feedback (
    id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    uid TEXT NOT NULL,
    text_hash TEXT NOT NULL,
    action TEXT NOT NULL CHECK (action IN ('MARK_SAFE', 'BLOCK', 'REPORT')),
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE retraining_data (
    id UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    text_hash TEXT NOT NULL,
    human_label INT CHECK (human_label IN (0, 1)),
    model_score FLOAT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

-- Row Level Security (users only see their own logs)
ALTER TABLE detection_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE feedback ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users see own logs"
    ON detection_logs FOR ALL
    USING (uid = auth.uid()::text);

CREATE POLICY "Users see own feedback"
    ON feedback FOR ALL
    USING (uid = auth.uid()::text);

-- Index for fast dashboard queries
CREATE INDEX idx_detection_uid_score ON detection_logs(uid, final_score);
CREATE INDEX idx_detection_uid_time ON detection_logs(uid, created_at DESC);
*/


// ============================================================
// FILE: app/src/main/java/com/sentinelx/SentinelXApp.kt
// ============================================================
package com.sentinelx

import android.app.Application
import com.google.firebase.FirebaseApp

class SentinelXApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Initialize Firebase
        FirebaseApp.initializeApp(this)
    }
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/BootReceiver.kt
// ============================================================
package com.sentinelx

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.sentinelx.auth.SessionManager

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {

            Log.i("BootReceiver", "Boot completed — SentinelX ready")

            // The AccessibilityService restarts automatically via system
            // if user has already granted accessibility permission.
            // No manual start needed.

            // However, if user is not logged in, we don't want to run detection
            if (!SessionManager.isLoggedIn() || !SessionManager.isEmailVerified()) {
                Log.w("BootReceiver", "User not authenticated — detection will not run")
            }
        }
    }
}


// ============================================================
// FILE: app/src/main/java/com/sentinelx/overlay/FeedbackService.kt
// ============================================================
package com.sentinelx.overlay

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.sentinelx.db.DetectionDatabase
import com.sentinelx.logging.SupabaseLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FeedbackService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val hash = intent?.getStringExtra("message_hash") ?: return START_NOT_STICKY
        val feedback = intent.getStringExtra("feedback") ?: return START_NOT_STICKY

        scope.launch {
            try {
                // 1. Update local Room database
                val db = DetectionDatabase.getInstance(applicationContext)
                db.detectionDao().updateFeedback(hash, feedback)

                // 2. Log to Supabase
                val action = when (feedback) {
                    "SAFE" -> SupabaseLogger.FeedbackAction.MARK_SAFE
                    "BLOCK" -> SupabaseLogger.FeedbackAction.BLOCK
                    "REPORT" -> SupabaseLogger.FeedbackAction.REPORT
                    else -> return@launch
                }
                SupabaseLogger.logFeedback(hash, action)

                Log.i("FeedbackService", "Feedback logged: $feedback for hash=${hash.take(8)}")
            } catch (e: Exception) {
                Log.e("FeedbackService", "Feedback failed: ${e.message}")
            } finally {
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}


// ============================================================
// FIX: SentinelXInferenceEngine.kt — Two specific fixes needed
// ============================================================
// APPLY these two changes to your existing SentinelXInferenceEngine.kt:

// FIX 1: Change numThreads from 4 to 2 (battery optimization)
// BEFORE:
//   val cpuOptions = Interpreter.Options().apply { numThreads = 4 }
// AFTER:
//   val cpuOptions = Interpreter.Options().apply { numThreads = 2 }

// FIX 2: classifyThreat() — Remove keyword detection, use cloud category instead.
// The category should come from the cloud backend response (it has full context).
// Replace the entire classifyThreat() function with:
/*
private fun classifyThreat(cloudCategory: String?): ThreatCategory {
    // Category comes from cloud backend transformer model — NOT keyword rules
    return when (cloudCategory?.uppercase()) {
        "OTP_HARVEST" -> ThreatCategory.OTP_HARVEST
        "PHISHING" -> ThreatCategory.PHISHING
        "INVESTMENT_FRAUD" -> ThreatCategory.INVESTMENT_FRAUD
        "JOB_FRAUD" -> ThreatCategory.JOB_FRAUD
        "CRYPTO_SCAM" -> ThreatCategory.CRYPTO_SCAM
        "QR_PAYMENT_SCAM" -> ThreatCategory.QR_PAYMENT_SCAM
        "IMPERSONATION" -> ThreatCategory.IMPERSONATION
        "MALICIOUS_URL" -> ThreatCategory.MALICIOUS_URL
        else -> ThreatCategory.UNKNOWN_SCAM
    }
}
*/
// And update the cloud backend to return a "category" field.

// ============================================================
// FIX: RiskScoringOverlay.kt — Fix broken encryption key
// ============================================================
// Replace getEncryptionKey() with this proper Android Keystore implementation:
/*
private fun getEncryptionKey(): ByteArray {
    val keyAlias = "sentinelx_encryption_key"
    val keyStore = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }

    if (!keyStore.containsAlias(keyAlias)) {
        // Generate a new hardware-backed AES-256 key
        val keyGenerator = javax.crypto.KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        keyGenerator.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                keyAlias,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                android.security.keystore.KeyProperties.PURPOSE_DECRYPT
            )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        )
        keyGenerator.generateKey()
    }

    val secretKey = keyStore.getKey(keyAlias, null) as javax.crypto.SecretKey
    // For AES/GCM we use the key object directly — no need for encoded bytes
    // Refactor encryptText() to use the SecretKey object instead of ByteArray
    return secretKey.encoded ?: throw RuntimeException("Hardware key encoding unavailable — use SecretKey directly")
}
*/
// BETTER: Refactor encryptText() to accept SecretKey directly instead of ByteArray.
// See the updated CloudAnalysisClient below.


// ============================================================
// FIX: RiskScoringOverlay.kt — Fix certificate pinning crash
// ============================================================
// BEFORE (will crash):
//   .add("api.sentinelx.app", "sha256/REPLACE_WITH_YOUR_CERT_HASH")
//
// AFTER (remove cert pinning until you have a real deployed domain):
//   Remove the .certificatePinner block entirely for development.
//   Add it back once your server is deployed with a real TLS certificate.
//   Get your cert hash with: openssl s_client -connect api.sentinelx.app:443 | openssl x509 -pubkey -noout | openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | base64
