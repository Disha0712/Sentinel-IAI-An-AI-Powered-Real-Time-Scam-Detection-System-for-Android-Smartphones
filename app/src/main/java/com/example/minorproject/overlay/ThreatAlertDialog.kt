package com.example.minorproject.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.minorproject.R
import com.example.minorproject.detectors.OTPScamDetector

/**
 * ThreatAlertDialog — Full-Screen Threat Warning
 *
 * Features:
 * - Gradient background (color-coded by severity)
 * - Large warning icon (shield / exclamation)
 * - Clear threat description + confidence percentage
 * - Why it's dangerous
 * - What to do (recommendations)
 * - "Got It" button to dismiss
 * - Auto-vibrate + optional sound alert
 * - Works as WindowManager overlay (shown over any app)
 */
class ThreatAlertDialog(private val context: Context) {

    private var windowManager: WindowManager? = null
    private var alertView: View? = null
    private var isShowing = false
    private var onDismissListener: (() -> Unit)? = null

    fun setOnDismissListener(listener: () -> Unit) {
        onDismissListener = listener
    }

    /**
     * Show a full-screen threat alert.
     */
    @SuppressLint("SetTextI18n")
    fun show(
        title: String,
        description: String,
        threatLevel: OTPScamDetector.ThreatLevel,
        confidence: Float,
        threats: List<String>,
        recommendations: List<String>
    ) {
        if (isShowing) return

        // Vibrate immediately
        vibrateDevice()

        try {
            windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val colors = getColorsForLevel(threatLevel)

            alertView = buildAlertLayout(
                title = title,
                description = description,
                threatLevel = threatLevel,
                confidence = confidence,
                threats = threats,
                recommendations = recommendations,
                primaryColor = colors.first,
                secondaryColor = colors.second
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            windowManager?.addView(alertView, params)
            isShowing = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Dismiss the alert.
     */
    fun dismiss() {
        if (!isShowing) return
        try {
            windowManager?.removeView(alertView)
            alertView = null
            isShowing = false
            onDismissListener?.invoke()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isVisible(): Boolean = isShowing

    // ── Build the alert layout programmatically ─────────────────────

    @SuppressLint("SetTextI18n")
    private fun buildAlertLayout(
        title: String,
        description: String,
        threatLevel: OTPScamDetector.ThreatLevel,
        confidence: Float,
        threats: List<String>,
        recommendations: List<String>,
        primaryColor: Int,
        secondaryColor: Int
    ): View {
        val dp = { value: Int -> dpToPx(value) }
        val density = context.resources.displayMetrics.density

        // Root: semi-transparent dark background
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#CC000000"))
            setPadding(dp(24), dp(48), dp(24), dp(48))
        }

        // Card container
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                colors = intArrayOf(primaryColor, secondaryColor)
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
            }
            background = bg
            setPadding(dp(24), dp(32), dp(24), dp(24))
            elevation = 16f * density
        }
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginStart = dp(16)
            marginEnd = dp(16)
        }

        // Scrollable content
        val scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
        }
        val scrollContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // ── Warning icon ──
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
        }
        scrollContent.addView(icon)

        // ── Severity badge ──
        val badge = TextView(context).apply {
            text = when (threatLevel) {
                OTPScamDetector.ThreatLevel.CRITICAL -> "⚠️ CRITICAL SCAM DETECTED"
                OTPScamDetector.ThreatLevel.HIGH -> "🚨 HIGH RISK THREAT"
                OTPScamDetector.ThreatLevel.MEDIUM -> "⚠️ MEDIUM RISK"
                OTPScamDetector.ThreatLevel.SAFE -> "✅ SAFE"
            }
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(8))
            paint.isFakeBoldText = true
        }
        scrollContent.addView(badge)

        // ── Title ──
        val titleView = TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(12))
        }
        scrollContent.addView(titleView)

        // ── Description ──
        val descView = TextView(context).apply {
            text = description
            setTextColor(Color.parseColor("#E0E0E0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(12))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        scrollContent.addView(descView)

        // ── Confidence bar ──
        val confView = TextView(context).apply {
            text = "Confidence: ${(confidence * 100).toInt()}%"
            setTextColor(Color.parseColor("#B0B0B0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(16))
        }
        scrollContent.addView(confView)

        // ── Threats list (red flags) ──
        if (threats.isNotEmpty()) {
            threats.forEach { threat ->
                val threatView = TextView(context).apply {
                    text = "❌ $threat"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, dp(3), 0, dp(3))
                }
                scrollContent.addView(threatView)
            }
            // spacer
            scrollContent.addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(12)
                )
            })
        }

        // ── Recommendations ──
        if (recommendations.isNotEmpty()) {
            recommendations.forEach { rec ->
                val recView = TextView(context).apply {
                    text = "✅ $rec"
                    setTextColor(Color.parseColor("#B8F5B8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, dp(3), 0, dp(3))
                }
                scrollContent.addView(recView)
            }
            // spacer
            scrollContent.addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(16)
                )
            })
        }

        // ── Got It button ──
        val button = Button(context).apply {
            text = "Got It"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            paint.isFakeBoldText = true
            val btnBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#33FFFFFF"))
                setStroke(dp(1), Color.parseColor("#55FFFFFF"))
            }
            background = btnBg
            setPadding(dp(32), dp(14), dp(32), dp(14))
            setOnClickListener { dismiss() }
        }
        button.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        scrollContent.addView(button)

        scrollView.addView(scrollContent)
        card.addView(scrollView)
        root.addView(card)

        // Tap outside card to dismiss
        root.setOnClickListener { dismiss() }
        card.setOnClickListener { /* consume to prevent dismiss */ }

        return root
    }

    private fun vibrateDevice() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val vibrator = vibratorManager.defaultVibrator
                vibrator.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(300)
                }
            }
        } catch (e: Exception) {
            // Vibration permission may not be granted
        }
    }

    private fun getColorsForLevel(level: OTPScamDetector.ThreatLevel): Pair<Int, Int> {
        return when (level) {
            OTPScamDetector.ThreatLevel.CRITICAL -> Pair(
                Color.parseColor("#D32F2F"), Color.parseColor("#B71C1C")
            )
            OTPScamDetector.ThreatLevel.HIGH -> Pair(
                Color.parseColor("#E64A19"), Color.parseColor("#BF360C")
            )
            OTPScamDetector.ThreatLevel.MEDIUM -> Pair(
                Color.parseColor("#F57C00"), Color.parseColor("#E65100")
            )
            OTPScamDetector.ThreatLevel.SAFE -> Pair(
                Color.parseColor("#388E3C"), Color.parseColor("#1B5E20")
            )
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
