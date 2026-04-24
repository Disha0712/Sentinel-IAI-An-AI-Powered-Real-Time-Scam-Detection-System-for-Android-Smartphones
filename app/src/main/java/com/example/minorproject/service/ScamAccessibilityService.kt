package com.example.minorproject.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.example.minorproject.ai.AIModelManager
import com.example.minorproject.ai.SelfLearningManager
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.detectors.LinkSafetyDetector
import com.example.minorproject.detectors.OTPScamDetector
import com.example.minorproject.engine.RealScanningEngine
import com.example.minorproject.overlay.EnhancedSentinelBubble
import com.example.minorproject.overlay.ThreatExpandedView
import com.example.minorproject.security.BlockchainSecurityManager
import com.example.minorproject.security.CommunityThreatDatabase
import kotlinx.coroutines.*

/**
 * SENTINELX ACCESSIBILITY SERVICE
 *
 * Core service — monitors apps and detects threats using the full pipeline:
 *
 *   ScamAccessibilityService
 *       → RealScanningEngine (reads screen text)
 *           → OTPScamDetector (checks for OTP scams)
 *           → LinkSafetyDetector (checks links for phishing)
 *           → BlockchainSecurityManager (verifies + logs)
 *       → ThreatManager (saves alert to dashboard / history)
 *       → EnhancedSentinelBubble (shows result in Zave AI style overlay)
 *           → ThreatExpandedView (tap for full threat details)
 */
class ScamAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SentinelX"
    }

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    // UI Components
    private lateinit var bubble: EnhancedSentinelBubble
    private lateinit var expandedView: ThreatExpandedView

    // Security & Detection
    private lateinit var blockchain: BlockchainSecurityManager
    private lateinit var otpDetector: OTPScamDetector
    private lateinit var linkDetector: LinkSafetyDetector
    private lateinit var aiManager: AIModelManager
    private lateinit var selfLearning: SelfLearningManager

    // Real scanning engine (connects all detectors)
    private lateinit var scanEngine: RealScanningEngine

    // Monitored apps — reads from ThreatManager (user-configurable)
    private fun getMonitoredApps(): Set<String> = ThreatManager.monitoredApps.value

    private var currentPackage: String? = null
    private var currentThreatData: ThreatExpandedView.ThreatData? = null
    private var scanJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()

        Log.d(TAG, "🛡️ Service Connected - Initializing...")

        // Initialize ThreatManager first (ensures monitored apps are loaded even
        // if the service starts before/without the Activity, e.g., on device boot)
        ThreatManager.initialize(this)

        // Initialize blockchain security
        blockchain = BlockchainSecurityManager(this)

        // Initialize community database
        CommunityThreatDatabase.getDatabase(this)

        // Verify blockchain integrity
        if (!blockchain.verifyIntegrity()) {
            Log.e(TAG, "⚠️ Blockchain tampered!")
        } else {
            Log.d(TAG, "✅ Blockchain verified (${blockchain.getThreatCount()} threats logged)")
        }

        // Initialize AI
        aiManager = AIModelManager(this)
        aiManager.initialize()

        selfLearning = SelfLearningManager(this)

        // Initialize detectors WITH blockchain + AI
        otpDetector = OTPScamDetector(this, blockchain, aiManager, selfLearning)
        linkDetector = LinkSafetyDetector(this, blockchain, aiManager, selfLearning)

        // Initialize Real Scanning Engine (connects all detectors)
        scanEngine = RealScanningEngine(otpDetector, linkDetector, blockchain)

        // Initialize UI
        bubble = EnhancedSentinelBubble(this)
        expandedView = ThreatExpandedView(this)

        // Connect bubble click → expanded view
        bubble.setOnBubbleClickListener {
            currentThreatData?.let { expandedView.show(it) }
        }

        // Configure service
        try {
            serviceInfo = serviceInfo?.apply {
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                        AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                        AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                notificationTimeout = 100
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring service info", e)
        }

        Log.d(TAG, "🚀 SentinelX Active - Ready to protect! (AI: ${aiManager.isInitialized})")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val packageName = ev.packageName?.toString() ?: return

        when (ev.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handleAppChange(packageName)
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (packageName == currentPackage && getMonitoredApps().contains(packageName)) {
                    // Debounce content changes
                    scanJob?.cancel()
                    scanJob = scope.launch {
                        delay(500)
                        performScan()
                    }
                }
            }

            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                // Scan notification content for OTP scams, phishing links, etc.
                handleNotification(ev, packageName)
            }
        }
    }

    /**
     * Scan notification content for threats (SMS scams often arrive as notifications first).
     */
    private fun handleNotification(event: AccessibilityEvent, packageName: String) {
        val text = event.text?.joinToString(" ") ?: return
        if (text.isBlank()) return

        Log.d(TAG, "📩 Notification from $packageName: ${text.take(60)}...")

        scope.launch {
            try {
                val result = scanEngine.scanText(text, packageName)
                if (result != null && result.hasThreat) {
                    Log.w(TAG, "🚨 THREAT in notification: ${result.worstThreat?.title}")

                    // Show alert overlay
                    withContext(Dispatchers.Main) {
                        bubble.showWithAlert(
                            result.bubbleLevel(),
                            result.bubbleMessage()
                        )
                        currentThreatData = result.expandedData()
                        vibrate()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Notification scan error: ${e.message}")
            }
        }
    }

    private fun handleAppChange(packageName: String) {
        if (!getMonitoredApps().contains(packageName)) {
            if (currentPackage != null) {
                bubble.hide()
            }
            currentPackage = null
            return
        }

        currentPackage = packageName
        Log.d(TAG, "🔍 Monitoring: $packageName")

        // Show scanning bubble
        bubble.showWithAlert(
            EnhancedSentinelBubble.ThreatLevel.SCANNING,
            "🔍 Scanning..."
        )
        bubble.startScanning()

        // Perform scan
        scanJob?.cancel()
        scanJob = scope.launch {
            performScan()
        }
    }

    /**
     * Core scan pipeline using RealScanningEngine:
     *   Screen → RealScanningEngine → Bubble + ThreatManager
     */
    private suspend fun performScan() {
        try {
            // Delegate to RealScanningEngine
            val result = scanEngine.scan(
                rootNode = withContext(Dispatchers.Main) { rootInActiveWindow },
                sourcePackage = currentPackage
            )

            // null = identical content, skip
            if (result == null) return

            // Update UI on main thread
            withContext(Dispatchers.Main) {
                bubble.stopScanning()

                if (result.hasThreat) {
                    // Show threat in bubble (Zave AI style: "🚨 OTP Scam 97%")
                    bubble.updateAlert(result.bubbleLevel(), result.bubbleMessage())

                    // Store expanded data for tap-to-expand
                    currentThreatData = result.expandedData()

                    // Vibrate for attention
                    vibrate()

                    Log.w(TAG, "🚨 THREAT: ${result.worstThreat?.title}")
                } else {
                    // All clear
                    bubble.updateAlert(
                        EnhancedSentinelBubble.ThreatLevel.SAFE,
                        "✓ Safe"
                    )
                    Log.d(TAG, "✅ No threats detected")
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Scan error: ${e.message}")
            withContext(Dispatchers.Main) {
                bubble.stopScanning()
            }
        }
    }

    private fun vibrate() {
        try {
            val vibrator = getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    android.os.VibrationEffect.createOneShot(
                        500,
                        android.os.VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(500)
            }
        } catch (_: Exception) {
            // Vibration not critical
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        aiManager.close()
        bubble.hide()
        Log.d(TAG, "Service destroyed")
    }
}
