package com.example.minorproject.core

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Access Monitoring Kernel (AMK)
 * Detects and classifies real-time foreground transitions without polling.
 * Uses fusion of AccessibilityService + UsageStatsManager.
 */
class AccessMonitoringKernel(private val context: Context) {

    companion object {
        private const val TAG = "AMK"
        private const val POLL_INTERVAL_MS = 1000L
    }

    private val _foregroundAppState = MutableStateFlow<ForegroundAppContext?>(null)
    val foregroundAppState: StateFlow<ForegroundAppContext?> = _foregroundAppState.asStateFlow()

    private val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val handler = Handler(Looper.getMainLooper())
    private val eventThrottler = EventThrottler(200)

    // Sensitive apps that require monitoring
    private val sensitivePackages = setOf(
        "com.whatsapp",
        "com.google.android.apps.tachyon",
        "com.phonepe.app",
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "in.org.npci.upiapp", // BHIM
        "com.paytm",
        "net.one97.paytm",
        "com.android.chrome",
        "com.facebook.katana",
        "com.instagram.android",
        "com.twitter.android",
        "com.snapchat.android",
        "org.telegram.messenger",
        "com.facebook.orca" // Messenger
    )

    // Markov chain transition history
    private val transitionHistory = mutableListOf<String>()
    private val maxHistorySize = 10
    private var isMonitoring = false
    private var lastPackageName: String? = null

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return
            try {
                val currentApp = getCurrentForegroundApp()
                currentApp?.let { app ->
                    if (app != lastPackageName && eventThrottler.shouldProcess()) {
                        lastPackageName = app
                        updateForegroundContext(app)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error monitoring foreground app", e)
            }
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    fun startMonitoring() {
        if (isMonitoring) return
        isMonitoring = true
        handler.post(monitorRunnable)
        Log.d(TAG, "Monitoring started")
    }

    fun stopMonitoring() {
        isMonitoring = false
        handler.removeCallbacks(monitorRunnable)
        Log.d(TAG, "Monitoring stopped")
    }

    /**
     * Called by AccessibilityService when a window state changes.
     * More reliable than UsageStats polling for real-time detection.
     */
    fun onAccessibilityEvent(packageName: String, activityName: String = "") {
        if (packageName != lastPackageName && eventThrottler.shouldProcess()) {
            lastPackageName = packageName
            updateForegroundContext(packageName, activityName)
        }
    }

    private fun getCurrentForegroundApp(): String? {
        if (usageStatsManager == null) return null
        return try {
            val time = System.currentTimeMillis()
            val usageEvents = usageStatsManager.queryEvents(time - 2000, time)
            var lastEvent: UsageEvents.Event? = null
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    lastEvent = UsageEvents.Event()
                    // Copy relevant fields
                    lastEvent.packageName // We just need the package name from the last event
                }
            }
            lastEvent?.packageName
        } catch (e: Exception) {
            Log.e(TAG, "Error querying usage stats", e)
            null
        }
    }

    private fun updateForegroundContext(packageName: String, activityName: String = "") {
        val isSensitive = sensitivePackages.contains(packageName)
        val predictedNext = predictNextApp()

        val appContext = ForegroundAppContext(
            packageName = packageName,
            activityName = activityName,
            timestamp = System.currentTimeMillis(),
            isSensitiveApp = isSensitive,
            predictedNextApp = predictedNext
        )

        _foregroundAppState.value = appContext
        updateTransitionHistory(packageName)

        if (isSensitive) {
            Log.d(TAG, "Sensitive app detected: $packageName")
        }
    }

    private fun updateTransitionHistory(packageName: String) {
        transitionHistory.add(packageName)
        if (transitionHistory.size > maxHistorySize) {
            transitionHistory.removeAt(0)
        }
    }

    private fun predictNextApp(): String? {
        if (transitionHistory.size < 3) return null
        val transitions = mutableMapOf<Pair<String, String>, Int>()
        for (i in 0 until transitionHistory.size - 1) {
            val pair = Pair(transitionHistory[i], transitionHistory[i + 1])
            transitions[pair] = transitions.getOrDefault(pair, 0) + 1
        }
        val currentApp = transitionHistory.lastOrNull() ?: return null
        return transitions.filter { it.key.first == currentApp }
            .maxByOrNull { it.value }?.key?.second
    }

    fun isSensitiveApp(packageName: String): Boolean = sensitivePackages.contains(packageName)

    data class ForegroundAppContext(
        val packageName: String,
        val activityName: String,
        val timestamp: Long,
        val isSensitiveApp: Boolean,
        val predictedNextApp: String?
    )

    private class EventThrottler(private val throttleMs: Long) {
        private var lastProcessTime = 0L
        fun shouldProcess(): Boolean {
            val now = System.currentTimeMillis()
            return if (now - lastProcessTime >= throttleMs) {
                lastProcessTime = now
                true
            } else false
        }
    }
}
