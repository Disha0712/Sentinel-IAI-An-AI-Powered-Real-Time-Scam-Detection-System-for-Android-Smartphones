package com.example.minorproject.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.google.firebase.auth.FirebaseAuth
import com.example.minorproject.data.ScanLogEntity
import com.example.minorproject.data.SentinelDatabase
import com.example.minorproject.ml.TFLiteInferenceEngine
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.overlay.SentinelOverlayManager
import com.example.minorproject.threat.SharedThreatEngine
import kotlinx.coroutines.*
import java.security.MessageDigest

class SentinelAccessibilityService : AccessibilityService() {
    companion object {
        private const val TAG = "SentinelX.Service"
        private const val DEBOUNCE_MS = 800L
        private const val MIN_TEXT_LEN = 10
        private const val MAX_CACHE = 500
        private const val COOLDOWN_MS = 3000L
        val TARGET_PACKAGES = setOf(
            "com.whatsapp","com.whatsapp.w4b","com.google.android.apps.messaging",
            "com.android.mms","org.telegram.messenger","com.instagram.android",
            "com.android.chrome","org.mozilla.firefox"
        )
        val BOILERPLATE = setOf("type a message","search","reply","forward","message","send","compose","caption")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var debounceJob: Job? = null
    private val hashCache = LinkedHashSet<String>()
    private var lastOverlayMs = 0L
    private lateinit var overlayManager: SentinelOverlayManager
    private lateinit var db: SentinelDatabase

    override fun onServiceConnected() {
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 100
            packageNames = TARGET_PACKAGES.toTypedArray()
        }
        SharedThreatEngine.init(applicationContext)
        overlayManager = SentinelOverlayManager(applicationContext)
        db = SentinelDatabase.getInstance(applicationContext)
        Log.i(TAG, "Service connected. SharedThreatEngine ready.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in TARGET_PACKAGES) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> hashCache.clear()
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                extractText(event)?.let { scheduleAnalysis(it, pkg) }
            }
        }
    }

    private fun extractText(event: AccessibilityEvent): String? {
        val parts = mutableListOf<String>()
        event.text?.forEach { cs -> cs?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) } }
        event.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        val combined = parts.joinToString(" ").trim()
        if (combined.length < MIN_TEXT_LEN) return null
        if (!combined.any { it.isLetterOrDigit() }) return null
        if (combined.lowercase().trim() in BOILERPLATE) return null
        return combined
    }

    private fun scheduleAnalysis(text: String, pkg: String) {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            runAnalysis(text, pkg)
        }
    }

    private suspend fun runAnalysis(text: String, pkg: String) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null || !user.isEmailVerified) return
        val hash = sha256(text)
        if (hash in hashCache) return
        if (hashCache.size >= MAX_CACHE) hashCache.remove(hashCache.iterator().next())
        hashCache.add(hash)

        val result = SharedThreatEngine.analyze(text)
        Log.i(TAG, "[$pkg] final=%.3f ml=%.3f otp=%.3f url=%.3f beh=%.3f level=%s %dms"
            .format(result.finalScore, result.mlProbability, result.otpRisk,
                result.urlRisk, result.behavioralRisk, result.threatLevel, result.inferenceTimeMs))

        db.scanLogDao().insert(ScanLogEntity(
            messageHash = result.messageHash, scamProbability = result.finalScore,
            threatLevel = result.threatLevel.name, inferenceTimeMs = result.inferenceTimeMs,
            sourceApp = pkg, textPreview = result.textPreview,
            mlProbability = result.mlProbability, urlRisk = result.urlRisk,
            otpRisk = result.otpRisk, behavioralRisk = result.behavioralRisk
        ))

        if (result.threatLevel != ThreatLevel.SAFE) {
            val now = System.currentTimeMillis()
            if (now - lastOverlayMs > COOLDOWN_MS) {
                lastOverlayMs = now
                withContext(Dispatchers.Main) { overlayManager.showThreat(result) }
            }
        }
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    override fun onInterrupt() { debounceJob?.cancel() }
    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        overlayManager.dismissAll()
        TFLiteInferenceEngine.close()
    }
}
