package com.sentinelx.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.*
import android.widget.*
import com.sentinelx.ml.InferenceResult
import com.sentinelx.ml.ThreatLevel
import com.sentinelx.threat.FusionResult

class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val activeViews = mutableListOf<View>()

    private val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    else
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE

    // ─────────────────────────────────────────────────────────────────────────
    // Legacy entry point (SAFE badge only — WARNING/DANGER never call this)
    // ─────────────────────────────────────────────────────────────────────────

    fun show(result: InferenceResult) {
        if (result.threatLevel == ThreatLevel.SAFE) {
            showSafeBadge(result.scamProbability)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Primary entry point — called from pipeline with full fusion data
    // ─────────────────────────────────────────────────────────────────────────

    fun showWithReasons(
        fusion: FusionResult,
        reasons: List<String>,
        inferenceTimeMs: Long
    ) {
        when (fusion.threatLevel) {
            ThreatLevel.SAFE -> return
            ThreatLevel.WARNING -> showWarningSheet(fusion, reasons, inferenceTimeMs)
            ThreatLevel.DANGER -> showDangerAlert(fusion, reasons, inferenceTimeMs)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SAFE: small green badge bottom-right, auto-dismisses after 3s
    // ─────────────────────────────────────────────────────────────────────────

    @SuppressLint("SetTextI18n")
    private fun showSafeBadge(safeScore: Float) {
        val pct = (safeScore.coerceIn(0f, 1f) * 100).toInt()
        val tv = TextView(context).apply {
            text = "✓ SentinelX: ${pct}% Safe"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(24, 10, 24, 10)
            setBackgroundColor(Color.parseColor("#CC1B5E20"))
        }
        val params = badgeParams(Gravity.BOTTOM or Gravity.END)
        addView(tv, params)
        tv.postDelayed({ removeView(tv) }, 3000)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // WARNING: bottom sheet with breakdown and reasons
    // ─────────────────────────────────────────────────────────────────────────

    @SuppressLint("SetTextI18n")
    private fun showWarningSheet(
        fusion: FusionResult,
        reasons: List<String>,
        inferenceTimeMs: Long
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F0F57F00"))
            setPadding(36, 28, 36, 28)
        }

        // Header
        root.addView(TextView(context).apply {
            text = "⚠  SentinelX Warning"
            setTextColor(Color.BLACK)
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 8)
        })

        // Score line
        root.addView(TextView(context).apply {
            text = "Threat score: ${pct(fusion.finalScore)}%   |   Inference: ${inferenceTimeMs}ms"
            setTextColor(Color.parseColor("#3E2000"))
            textSize = 13f
            setPadding(0, 0, 0, 8)
        })

        // Signal breakdown
        root.addView(buildBreakdownView(fusion))

        // Divider
        root.addView(divider())

        // Reasons list
        if (reasons.isNotEmpty()) {
            root.addView(TextView(context).apply {
                text = "Why this was flagged:"
                setTextColor(Color.BLACK)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 8, 0, 4)
            })
            reasons.forEach { reason ->
                root.addView(TextView(context).apply {
                    text = "• $reason"
                    setTextColor(Color.parseColor("#3E2000"))
                    textSize = 12f
                    setPadding(8, 2, 0, 2)
                })
            }
        }

        // Buttons
        root.addView(buildButtonRow(root, root))

        val params = sheetParams()
        addView(root, params)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DANGER: full-screen red alert with vibration and top-3 reasons
    // ─────────────────────────────────────────────────────────────────────────

    @SuppressLint("SetTextI18n")
    private fun showDangerAlert(
        fusion: FusionResult,
        reasons: List<String>,
        inferenceTimeMs: Long
    ) {
        vibrate()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#CC8B0000"))
        }

        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 80, 48, 80)
        }

        // Big percentage
        inner.addView(TextView(context).apply {
            text = "${pct(fusion.finalScore)}%"
            setTextColor(Color.WHITE)
            textSize = 72f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        })

        // Label
        inner.addView(TextView(context).apply {
            text = "HIGH SCAM RISK"
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        })

        // Inference time
        inner.addView(TextView(context).apply {
            text = "AI confidence: ${pct(fusion.mlProbability)}%  •  ${inferenceTimeMs}ms"
            setTextColor(Color.parseColor("#FFCCCC"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        })

        // Signal breakdown
        inner.addView(buildBreakdownViewDark(fusion))

        // Top 3 reasons
        val top3 = reasons.take(3)
        if (top3.isNotEmpty()) {
            inner.addView(TextView(context).apply {
                text = "Reasons detected:"
                setTextColor(Color.WHITE)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 16, 0, 6)
            })
            top3.forEach { reason ->
                inner.addView(TextView(context).apply {
                    text = "• $reason"
                    setTextColor(Color.parseColor("#FFCCCC"))
                    textSize = 12f
                    setPadding(8, 2, 0, 2)
                })
            }
        }

        // Buttons
        inner.addView(Space(context).apply { minimumHeight = 28 })
        inner.addView(buildButtonRow(root, root, dark = true))

        root.addView(
            inner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ).also { it.gravity = Gravity.CENTER }
        )

        addView(root, fullscreenParams())
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Shared UI components
    // ─────────────────────────────────────────────────────────────────────────

    @SuppressLint("SetTextI18n")
    private fun buildBreakdownView(fusion: FusionResult): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 8)
            addView(buildBreakdownRow("AI model", fusion.mlProbability, "#1565C0"))
            addView(buildBreakdownRow("Link risk", fusion.urlRisk, "#6A1B9A"))
            addView(buildBreakdownRow("OTP risk", fusion.otpRisk, "#E65100"))
            addView(buildBreakdownRow("Behavioral", fusion.behavioralRisk, "#558B2F"))
        }
    }

    @SuppressLint("SetTextI18n")
    private fun buildBreakdownViewDark(fusion: FusionResult): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 8)
            addView(buildBreakdownRow("AI model", fusion.mlProbability, "#FF8A80", dark = true))
            addView(buildBreakdownRow("Link risk", fusion.urlRisk, "#EA80FC", dark = true))
            addView(buildBreakdownRow("OTP risk", fusion.otpRisk, "#FFD180", dark = true))
            addView(buildBreakdownRow("Behavioral", fusion.behavioralRisk, "#CCFF90", dark = true))
        }
    }

    @SuppressLint("SetTextI18n")
    private fun buildBreakdownRow(
        label: String,
        value: Float,
        color: String,
        dark: Boolean = false
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 2, 0, 2)

            addView(TextView(context).apply {
                text = "$label:"
                setTextColor(if (dark) Color.parseColor("#DDDDDD") else Color.DKGRAY)
                textSize = 12f
                minWidth = 200
            })
            addView(TextView(context).apply {
                text = "${pct(value)}%"
                setTextColor(Color.parseColor(color))
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setPadding(8, 0, 0, 0)
            })
        }
    }

    @SuppressLint("SetTextI18n")
    private fun buildButtonRow(
        dismissTarget: View,
        markSafeTarget: View,
        dark: Boolean = false
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 16, 0, 0)

            val btnSafe = Button(context).apply {
                text = "Mark Safe"
                setTextColor(if (dark) Color.WHITE else Color.parseColor("#1B5E20"))
                if (dark) setBackgroundColor(Color.parseColor("#2E7D32"))
                setOnClickListener { removeView(markSafeTarget) }
            }
            val btnDismiss = Button(context).apply {
                text = "Dismiss"
                setTextColor(if (dark) Color.WHITE else Color.DKGRAY)
                if (dark) setBackgroundColor(Color.DKGRAY)
                setOnClickListener { removeView(dismissTarget) }
            }

            addView(btnSafe)
            addView(Space(context).apply { minimumWidth = 16 })
            addView(btnDismiss)
        }
    }

    private fun divider(): View = View(context).apply {
        setBackgroundColor(Color.parseColor("#40000000"))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1
        ).also { it.setMargins(0, 12, 0, 12) }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // WindowManager layout params
    // ─────────────────────────────────────────────────────────────────────────

    private fun badgeParams(gravity: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).also { it.gravity = gravity }

    private fun sheetParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).also { it.gravity = Gravity.BOTTOM }

    private fun fullscreenParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    )

    // ─────────────────────────────────────────────────────────────────────────
    // View lifecycle
    // ─────────────────────────────────────────────────────────────────────────

    private fun addView(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.addView(view, params)
            activeViews.add(view)
        } catch (e: Exception) {
            // Prevent crash if window token is invalid
        }
    }

    fun removeView(view: View) {
        try {
            if (activeViews.remove(view)) {
                windowManager.removeViewImmediate(view)
            }
        } catch (_: Exception) {}
    }

    fun dismissAll() {
        activeViews.toList().forEach { removeView(it) }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Vibration
    // ─────────────────────────────────────────────────────────────────────────

    private fun vibrate() {
        val pattern = longArrayOf(0, 300, 100, 300)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(pattern, -1)
                }
            }
        } catch (_: Exception) {}
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private fun pct(value: Float): Int = (value.coerceIn(0f, 1f) * 100).toInt()
}
