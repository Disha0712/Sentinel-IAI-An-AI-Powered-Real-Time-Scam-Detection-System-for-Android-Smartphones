package com.example.minorproject.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.minorproject.R
import com.example.minorproject.detectors.OTPScamDetector
import com.example.minorproject.overlay.SentinelBubbleOverlay
import com.example.minorproject.overlay.ThreatAlertDialog

/**
 * OverlayService — Manages SentinelX floating bubble + full-screen threat alerts.
 *
 * Controls:
 * - SentinelBubbleOverlay (draggable floating bubble, always visible when active)
 * - ThreatAlertDialog (full-screen warning when threats detected)
 * - Smart debouncing to prevent alert spam
 */
class OverlayService : Service() {

    companion object {
        private const val TAG = "OverlayService"
        const val CHANNEL_ID = "sentinelx_overlay"
        const val NOTIFICATION_ID = 1001

        const val ACTION_SHOW_ALERT = "com.example.minorproject.SHOW_ALERT"
        const val ACTION_SHOW_BUBBLE = "com.example.minorproject.SHOW_BUBBLE"
        const val ACTION_HIDE_BUBBLE = "com.example.minorproject.HIDE_BUBBLE"
        const val ACTION_UPDATE_BUBBLE = "com.example.minorproject.UPDATE_BUBBLE"

        const val EXTRA_TITLE = "title"
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_RISK_SCORE = "risk_score"
        const val EXTRA_THREAT_LEVEL = "threat_level"
        const val EXTRA_CONFIDENCE = "confidence"
        const val EXTRA_THREATS = "threats"
        const val EXTRA_RECOMMENDATIONS = "recommendations"

        private const val DEBOUNCE_MS = 3000L  // Minimum 3s between alerts

        fun startService(context: Context) {
            val intent = Intent(context, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }

        fun showBubble(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_SHOW_BUBBLE
            }
            context.startService(intent)
        }

        fun showAlert(
            context: Context,
            title: String,
            message: String,
            riskScore: Int,
            threatLevel: String = "HIGH",
            confidence: Float = 0.90f,
            threats: ArrayList<String> = arrayListOf(),
            recommendations: ArrayList<String> = arrayListOf()
        ) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_SHOW_ALERT
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, message)
                putExtra(EXTRA_RISK_SCORE, riskScore)
                putExtra(EXTRA_THREAT_LEVEL, threatLevel)
                putExtra(EXTRA_CONFIDENCE, confidence)
                putStringArrayListExtra(EXTRA_THREATS, threats)
                putStringArrayListExtra(EXTRA_RECOMMENDATIONS, recommendations)
            }
            context.startService(intent)
        }
    }

    private var bubble: SentinelBubbleOverlay? = null
    private var alertDialog: ThreatAlertDialog? = null
    private var lastAlertTime = 0L
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        // Initialize bubble
        bubble = SentinelBubbleOverlay(this)
        alertDialog = ThreatAlertDialog(this)

        alertDialog?.setOnDismissListener {
            // When alert is dismissed, set bubble back to safe
            handler.postDelayed({
                bubble?.setThreatLevel(SentinelBubbleOverlay.ThreatDisplay.SAFE)
            }, 500)
        }

        Log.d(TAG, "OverlayService created with bubble + alert dialog")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let { handleIntent(it) }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        bubble?.hide()
        alertDialog?.dismiss()
        bubble = null
        alertDialog = null
        Log.d(TAG, "OverlayService destroyed")
    }

    private fun handleIntent(intent: Intent) {
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "No overlay permission — skipping")
            return
        }

        when (intent.action) {
            ACTION_SHOW_BUBBLE -> {
                handler.post {
                    if (bubble?.isVisible() != true) {
                        bubble?.show()
                    }
                }
            }
            ACTION_HIDE_BUBBLE -> {
                handler.post {
                    bubble?.hide()
                }
            }
            ACTION_UPDATE_BUBBLE -> {
                val score = intent.getIntExtra(EXTRA_RISK_SCORE, 0)
                handler.post {
                    bubble?.setThreatLevel(scoreToBubbleLevel(score))
                }
            }
            ACTION_SHOW_ALERT -> {
                val now = System.currentTimeMillis()
                if (now - lastAlertTime < DEBOUNCE_MS) {
                    Log.d(TAG, "Alert debounced — too soon since last alert")
                    return
                }
                lastAlertTime = now

                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Threat Detected"
                val message = intent.getStringExtra(EXTRA_MESSAGE) ?: ""
                val riskScore = intent.getIntExtra(EXTRA_RISK_SCORE, 50)
                val levelStr = intent.getStringExtra(EXTRA_THREAT_LEVEL) ?: "HIGH"
                val confidence = intent.getFloatExtra(EXTRA_CONFIDENCE, 0.90f)
                val threats = intent.getStringArrayListExtra(EXTRA_THREATS) ?: arrayListOf()
                val recs = intent.getStringArrayListExtra(EXTRA_RECOMMENDATIONS) ?: arrayListOf()

                val threatLevel = try {
                    OTPScamDetector.ThreatLevel.valueOf(levelStr)
                } catch (e: Exception) {
                    OTPScamDetector.ThreatLevel.HIGH
                }

                handler.post {
                    // Update bubble to threat color
                    if (bubble?.isVisible() != true) {
                        bubble?.show()
                    }
                    bubble?.setThreatLevel(scoreToBubbleLevel(riskScore))

                    // Show full-screen alert
                    alertDialog?.show(
                        title = title,
                        description = message,
                        threatLevel = threatLevel,
                        confidence = confidence,
                        threats = threats,
                        recommendations = recs
                    )
                }
            }
        }
    }

    private fun scoreToBubbleLevel(score: Int): SentinelBubbleOverlay.ThreatDisplay {
        return when {
            score >= 80 -> SentinelBubbleOverlay.ThreatDisplay.CRITICAL
            score >= 60 -> SentinelBubbleOverlay.ThreatDisplay.HIGH
            score >= 35 -> SentinelBubbleOverlay.ThreatDisplay.MEDIUM
            else -> SentinelBubbleOverlay.ThreatDisplay.SAFE
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SentinelX Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "SentinelX real-time fraud protection is active"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SentinelX Active")
            .setContentText("Monitoring for fraud activity")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
}

