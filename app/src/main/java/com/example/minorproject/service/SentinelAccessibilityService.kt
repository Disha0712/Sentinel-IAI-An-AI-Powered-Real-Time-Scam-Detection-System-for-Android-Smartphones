package com.example.minorproject.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.example.minorproject.MainActivity
import com.example.minorproject.R
import com.example.minorproject.data.ScanLogEntity
import com.example.minorproject.data.SentinelDatabase
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.engine.MessageType
import com.example.minorproject.engine.ThreatInput
import com.example.minorproject.engine.UnifiedThreatEngine
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.overlay.SentinelOverlayManager
import kotlinx.coroutines.*
import java.security.MessageDigest

class SentinelAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "SentinelX"
        private val TARGET_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "org.telegram.messenger",
            "com.instagram.android",
            "com.android.chrome",
            "org.mozilla.firefox"
        )

        // Packages that should NEVER trigger scam detection
        private val SAFE_PACKAGES = setOf(
            "com.google.android.apps.docs",     // Google Drive / Docs
            "com.google.android.apps.docs.editors.docs",
            "com.google.android.apps.docs.editors.sheets",
            "com.adobe.reader",                 // PDF readers
            "com.microsoft.office.word",
            "com.microsoft.office.excel",
            "cn.wps.moffice_eng",               // WPS Office
            "com.android.documentsui",           // File manager
            "com.mi.android.globalFileexplorer", // Xiaomi file manager
            "com.google.android.apps.nbu.files", // Google Files
            "com.android.providers.downloads.ui"
        )
        private const val SCAN_INTERVAL_MS = 2000L       // Min gap between scans
        private const val PERIODIC_RESCAN_MS = 10000L     // Re-scan every 10s while app is open
        private const val HASH_TTL_MS = 120_000L          // Re-scan same text after 2 min
        private const val OVERLAY_COOLDOWN_MS = 5000L     // Min gap between overlay shows
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val handler = Handler(Looper.getMainLooper())

    // Hash → timestamp when it was last scanned (TTL-based cache)
    private val processedHashes = LinkedHashMap<String, Long>(100, 0.75f, true)
    private val maxCacheSize = 200

    private var lastScanTime = 0L           // When last scan completed
    private var lastOverlayTime = 0L        // When last overlay was shown
    private var currentForegroundPkg = ""    // Currently visible target app
    private var scanPending = false         // Flag: a scan has been requested
    private var scanJob: Job? = null        // Currently running scan

    private lateinit var overlayManager: SentinelOverlayManager
    private lateinit var db: SentinelDatabase
    private var wakeLock: PowerManager.WakeLock? = null
    private var eventCount = 0L  // Total events received (heartbeat tracker)

    // Periodic re-scan runnable — keeps detection alive
    private val periodicScanRunnable = object : Runnable {
        override fun run() {
            if (currentForegroundPkg.isNotEmpty()) {
                Log.d(TAG, "⏰ Periodic re-scan for $currentForegroundPkg")
                triggerScan(currentForegroundPkg)
                handler.postDelayed(this, PERIODIC_RESCAN_MS)
            }
        }
    }

    override fun onServiceConnected() {
        Log.d(TAG, "✅ SentinelAccessibilityService connected!")

        // ── Persistent foreground notification keeps service alive ──
        ensureForegroundNotification()

        // ── Partial WakeLock keeps CPU alive for event processing ──
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SentinelX::DetectionWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 1000L) // 10 min, renewed by heartbeat
            }
            Log.d(TAG, "✅ WakeLock acquired")
        } catch (e: Exception) {
            Log.e(TAG, "⚠️ WakeLock failed (non-fatal): ${e.message}")
        }

        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = (
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            )
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 100
        }

        // Initialize UnifiedThreatEngine — THE single detection pipeline
        try {
            UnifiedThreatEngine.init(applicationContext)
            Log.d(TAG, "✅ UnifiedThreatEngine initialized")
        } catch (e: Exception) {
            Log.e(TAG, "❌ UnifiedThreatEngine init failed: ${e.message}", e)
        }

        // Initialize ThreatManager so scan results flow to the History UI
        ThreatManager.initialize(applicationContext)

        overlayManager = SentinelOverlayManager(applicationContext)
        db = SentinelDatabase.getInstance(applicationContext)

        // Start heartbeat watchdog — logs every 30s to prove service is alive
        startHeartbeat()

        Log.d(TAG, "✅ All components ready — continuous detection active")
    }

    /**
     * Heartbeat: logs every 30s so we can verify the service is still alive.
     * Also renews the WakeLock.
     */
    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            Log.d(TAG, "💓 Heartbeat — events=$eventCount, fg=$currentForegroundPkg, hashes=${processedHashes.size}")
            // Renew WakeLock
            try {
                wakeLock?.let {
                    if (!it.isHeld) it.acquire(10 * 60 * 1000L)
                }
            } catch (_: Exception) {}
            handler.postDelayed(this, 30_000)
        }
    }

    private fun startHeartbeat() {
        handler.removeCallbacks(heartbeatRunnable)
        handler.postDelayed(heartbeatRunnable, 30_000)
    }

    /**
     * Creates a persistent notification. Tries startForeground() first.
     * If that fails (some devices block it on accessibility services),
     * falls back to NotificationManager.notify() which still helps keep
     * the process in memory.
     */
    private fun ensureForegroundNotification() {
        val channelId = "sentinelx_protection"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "SentinelX Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "SentinelX is actively monitoring for scam threats"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("🛡 SentinelX Active")
            .setContentText("Real-time scam protection is running")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        // Try startForeground first (best for keeping alive)
        try {
            startForeground(9001, notification)
            Log.d(TAG, "✅ startForeground succeeded — maximum persistence")
            return
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ startForeground failed (${e.message}), using fallback notification")
        }

        // Fallback: show a regular persistent notification
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(9001, notification)
            Log.d(TAG, "✅ Fallback notification shown")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Even fallback notification failed: ${e.message}")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        eventCount++

        // ── Background protection toggle ──
        val prefs = applicationContext.getSharedPreferences("sentinelx_settings", Context.MODE_PRIVATE)
        val backgroundEnabled = prefs.getBoolean("pref_background_protection", true)
        if (!backgroundEnabled) {
            Log.d(TAG, "⏸ Background scanning disabled by user")
            return
        }

        // If user navigated to a NON-target app, clear state so re-entry triggers fresh scan
        if (pkg !in TARGET_PACKAGES) {
            if (currentForegroundPkg.isNotEmpty()) {
                Log.d(TAG, "👋 Left target app, was: $currentForegroundPkg, now: $pkg")
                currentForegroundPkg = ""
                handler.removeCallbacks(periodicScanRunnable)
            }
            return
        }

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                Log.d(TAG, "📱 Window state changed: $pkg")
                // ALWAYS clear hash cache on window state change
                // This handles: app reopen, chat switch, screen navigation
                processedHashes.clear()
                currentForegroundPkg = pkg
                // Restart periodic re-scan timer
                handler.removeCallbacks(periodicScanRunnable)
                handler.postDelayed(periodicScanRunnable, PERIODIC_RESCAN_MS)
                // Scan immediately
                triggerScan(pkg)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                currentForegroundPkg = pkg
                triggerScan(pkg)
            }
        }
    }

    /**
     * Time-gated scan trigger. Does NOT cancel running scans.
     * Ensures at most one scan per SCAN_INTERVAL_MS.
     */
    private fun triggerScan(pkg: String) {
        val now = System.currentTimeMillis()
        if (now - lastScanTime < SCAN_INTERVAL_MS) {
            // Too soon since last scan — mark pending so it runs after current completes
            if (!scanPending) {
                scanPending = true
                handler.postDelayed({
                    scanPending = false
                    if (currentForegroundPkg.isNotEmpty()) {
                        runScanPipeline(currentForegroundPkg)
                    }
                }, SCAN_INTERVAL_MS - (now - lastScanTime) + 100)
            }
            return
        }
        // If a scan is already running, don't start another
        if (scanJob?.isActive == true) {
            scanPending = true
            return
        }
        runScanPipeline(pkg)
    }

    private fun runScanPipeline(pkg: String) {
        // Check Firebase login
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Log.d(TAG, "⚠ No Firebase user logged in, skipping scan")
            return
        }

        scanJob = serviceScope.launch {
            try {
                val rootNode = rootInActiveWindow ?: return@launch
                val text = extractText(rootNode, 0).trim()
                try { rootNode.recycle() } catch (_: Exception) {}
                if (text.length < 30) return@launch  // Too short for meaningful scan

                val hash = sha256(text)

                // Check TTL-based cache — allow re-scan after HASH_TTL_MS
                val lastScanned = processedHashes[hash]
                val now = System.currentTimeMillis()
                if (lastScanned != null && (now - lastScanned) < HASH_TTL_MS) {
                    return@launch  // Recently scanned, skip
                }
                processedHashes[hash] = now
                trimCache()

                lastScanTime = now
                Log.d(TAG, "🔍 Scanning text (${text.length} chars) from $pkg")
                Log.d(TAG, "📝 DEBUG_PREVIEW: hash=$hash, first80='${text.take(80).replace("\n", " ").trim()}'")

                // ── Unified detection — single source of truth ──────────────
                val messageType = when (pkg) {
                    "com.whatsapp", "com.whatsapp.w4b" -> MessageType.WHATSAPP
                    "com.google.android.apps.messaging", "com.android.mms",
                    "com.samsung.android.messaging"     -> MessageType.SMS
                    else                                -> MessageType.UNKNOWN
                }
                val threatInput = ThreatInput(
                    text          = text,
                    sourceApp     = pkg,
                    sourceContext = "overlay",
                    timestamp     = now,
                    messageType   = messageType
                )
                val unifiedResult = UnifiedThreatEngine.analyze(threatInput)
                val snippet = text.take(120).replace("\n", " ").trim()

                Log.d(TAG, "📊 ml=${"%.3f".format(unifiedResult.mlScore)} " +
                    "url=${"%.3f".format(unifiedResult.urlScore)} " +
                    "beh=${"%.3f".format(unifiedResult.behaviorScore)} " +
                    "str=${"%.3f".format(unifiedResult.structuralScore)} " +
                    "final=${"%.3f".format(unifiedResult.finalScore)} " +
                    "level=${unifiedResult.level} ${unifiedResult.processingTimeMs}ms hash=$hash")

                // ── Firestore telemetry (hash-only, no raw text) ──
                writeTelemetry(hash, pkg, unifiedResult.mlScore, unifiedResult.finalScore,
                    floatArrayOf(1f - unifiedResult.mlScore, unifiedResult.mlScore),
                    unifiedResult.level.name, unifiedResult.processingTimeMs)

                // Persist to Room
                val preview = text.take(80).replace("\n", " ").trim()
                db.scanLogDao().insert(
                    ScanLogEntity(
                        messageHash     = hash,
                        scamProbability = unifiedResult.finalScore,
                        threatLevel     = unifiedResult.level.name,
                        inferenceTimeMs = unifiedResult.processingTimeMs,
                        sourceApp       = pkg,
                        textPreview     = preview
                    )
                )

                // Show overlay for threats + push to ThreatManager for History UI
                ThreatManager.recordScan()
                if (unifiedResult.level != ThreatLevel.SAFE) {
                    Log.w(TAG, "🚨 THREAT DETECTED: ${unifiedResult.level} (${unifiedResult.finalScorePct}%)")

                    val appName = getAppLabel(pkg)
                    val riskPct = unifiedResult.finalScorePct
                    val riskLvl = when (unifiedResult.level) {
                        ThreatLevel.DANGER  -> RiskLevel.DANGER
                        ThreatLevel.WARNING -> RiskLevel.MEDIUM
                        else                -> RiskLevel.SAFE
                    }
                    val category = detectCategory(text)
                    val title = when {
                        category == AlertCategory.OTP_SCAM      -> "OTP Scam Detected"
                        category == AlertCategory.PHISHING_LINK -> "Phishing Link Detected"
                        category == AlertCategory.UPI_FRAUD     -> "UPI Fraud Attempt"
                        riskLvl  == RiskLevel.DANGER            -> "High Scam Risk"
                        else                                     -> "Suspicious Content"
                    }

                    ThreatManager.addThreat(
                        title       = title,
                        description = preview,
                        riskScore   = riskPct,
                        riskLevel   = riskLvl,
                        source      = appName,
                        category    = category
                    )

                    if (now - lastOverlayTime > OVERLAY_COOLDOWN_MS) {
                        val settingsPrefs = applicationContext.getSharedPreferences(
                            "sentinelx_settings", android.content.Context.MODE_PRIVATE)
                        val overlayEnabled = settingsPrefs.getBoolean("overlay_alerts", true)
                        if (overlayEnabled) {
                            lastOverlayTime = now
                            // Convert ThreatResult → InferenceResult for overlay renderer
                            val overlayResult = unifiedResult.toInferenceResult(
                                textSnippet = snippet,
                                category    = category.name
                            )
                            withContext(Dispatchers.Main) {
                                overlayManager.show(overlayResult)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Inference error: ${e.message}", e)
            } finally {
                // If another scan was pending while this ran, kick it off
                if (scanPending) {
                    scanPending = false
                    delay(500)
                    if (currentForegroundPkg.isNotEmpty()) {
                        runScanPipeline(currentForegroundPkg)
                    }
                }
            }
        }
    }

    // ─── Text extraction ────────────────────────────────────────────────────

    private fun extractText(node: AccessibilityNodeInfo?, depth: Int): String {
        if (node == null || depth > 8) return ""
        val sb = StringBuilder()
        node.text?.let { sb.append(it).append(' ') }
        node.contentDescription?.let { sb.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            try {
                sb.append(extractText(node.getChild(i), depth + 1))
            } catch (_: Exception) { /* node may be recycled concurrently */ }
        }
        return sb.toString()
    }

    // ─── Categorization helpers ──────────────────────────────────────────────

    private fun getAppLabel(pkg: String): String {
        return try {
            val pm = applicationContext.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast(".")
        }
    }

    private fun detectCategory(text: String): AlertCategory {
        val lower = text.lowercase()
        return when {
            lower.contains("otp") || lower.contains("one time password") ||
            lower.contains("verification code") -> AlertCategory.OTP_SCAM

            lower.contains("http://") || lower.contains("https://") ||
            lower.contains("bit.ly") || lower.contains("tinyurl") ||
            lower.contains("click here") || lower.contains("click the link") -> AlertCategory.PHISHING_LINK

            lower.contains("upi") || lower.contains("paytm") ||
            lower.contains("phonepe") || lower.contains("gpay") ||
            lower.contains("transfer money") || lower.contains("pay now") -> AlertCategory.UPI_FRAUD

            lower.contains("bank") || lower.contains("account blocked") ||
            lower.contains("account suspended") || lower.contains("kyc") -> AlertCategory.FAKE_BANK_ALERT

            lower.contains("won a prize") || lower.contains("lottery") ||
            lower.contains("congratulations") || lower.contains("act now") -> AlertCategory.SOCIAL_ENGINEERING

            else -> AlertCategory.GENERAL
        }
    }

    // ─── Hashing & cache ────────────────────────────────────────────────────

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun trimCache() {
        while (processedHashes.size > maxCacheSize) {
            val oldest = processedHashes.keys.iterator().next()
            processedHashes.remove(oldest)
        }
    }

    // ─── Firestore telemetry (hash-only, privacy-safe) ─────────────────────

    private fun writeTelemetry(
        hash: String, pkg: String, mlProb: Float, boostedProb: Float,
        logits: FloatArray, level: String, inferenceMs: Long
    ) {
        try {
            val prefs = applicationContext.getSharedPreferences("sentinelx_settings", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("pref_telemetry", false)) return // telemetry disabled

            val data = hashMapOf(
                "messageHash" to hash,
                "pkg" to pkg,
                "mlProbability" to mlProb.toDouble(),
                "boostedProbability" to boostedProb.toDouble(),
                "logit0" to logits.getOrElse(0) { 0f }.toDouble(),
                "logit1" to logits.getOrElse(1) { 0f }.toDouble(),
                "threatLevel" to level,
                "inferenceTimeMs" to inferenceMs,
                "timestamp" to com.google.firebase.Timestamp.now()
            )
            FirebaseFirestore.getInstance()
                .collection("detection_logs")
                .add(data)
                .addOnSuccessListener { Log.d(TAG, "📡 Telemetry written: $hash") }
                .addOnFailureListener { Log.w(TAG, "📡 Telemetry failed: ${it.message}") }
        } catch (e: Exception) {
            Log.w(TAG, "📡 Telemetry error: ${e.message}")
        }
    }

    // ─── Lifecycle ──────────────────────────────────────────────────────────

    override fun onInterrupt() {
        Log.d(TAG, "SentinelAccessibilityService interrupted")
        scanJob?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "⚠️ SentinelAccessibilityService destroyed!")
        handler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
        try { overlayManager.dismissAll() } catch (_: Exception) {}
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
    }
}
