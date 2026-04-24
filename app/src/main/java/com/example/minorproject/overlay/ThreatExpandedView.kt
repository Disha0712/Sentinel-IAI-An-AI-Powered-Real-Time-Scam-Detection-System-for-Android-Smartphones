package com.example.minorproject.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Full-screen expanded threat detail view.
 *
 * Shows when the user taps the floating bubble.
 * Displays:
 *   - Threat level header with color
 *   - Title and description
 *   - Red flags / indicators list
 *   - Recommended actions
 *   - Dismiss button
 *
 * Used by ScamAccessibilityService when bubble is tapped.
 */
class ThreatExpandedView(private val context: Context) {

    companion object {
        private const val TAG = "ThreatExpandedView"
    }

    /**
     * Data model for expanded threat details.
     */
    data class ThreatData(
        val level: EnhancedSentinelBubble.ThreatLevel,
        val title: String,
        val message: String,
        val details: List<String> = emptyList(),
        val recommendations: List<String> = emptyList()
    )

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null
    private var isShowing = false

    /**
     * Show the expanded view with threat details.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun show(data: ThreatData) {
        if (isShowing) {
            dismiss()
        }

        try {
            val container = createContainer(data)
            val params = createLayoutParams()

            windowManager.addView(container, params)
            overlayView = container
            isShowing = true
            Log.d(TAG, "Expanded view shown: ${data.title}")
        } catch (e: Exception) {
            Log.e(TAG, "Error showing expanded view: ${e.message}")
        }
    }

    /**
     * Dismiss the expanded view.
     */
    fun dismiss() {
        try {
            if (isShowing && overlayView != null) {
                windowManager.removeView(overlayView)
                overlayView = null
                isShowing = false
                Log.d(TAG, "Expanded view dismissed")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error dismissing: ${e.message}")
        }
    }

    // ─── Internal ────────────────────────────────────────────────────

    private fun createContainer(data: ThreatData): View {
        val scrollView = ScrollView(context).apply {
            setBackgroundColor(Color.parseColor("#E0000000")) // Dark overlay
            setPadding(dpToPx(24), dpToPx(48), dpToPx(24), dpToPx(24))
            setOnClickListener { dismiss() } // Tap outside to dismiss
        }

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF1E1E2E"))
            setPadding(dpToPx(20), dpToPx(20), dpToPx(20), dpToPx(20))
            elevation = 16f
        }

        // Level indicator bar
        val levelBar = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(4)
            ).apply { bottomMargin = dpToPx(16) }
            setBackgroundColor(getColorForLevel(data.level))
        }
        layout.addView(levelBar)

        // Threat level label
        val levelLabel = TextView(context).apply {
            text = "⚠️ ${data.level.name}"
            textSize = 14f
            setTextColor(getColorForLevel(data.level))
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpToPx(8) }
        }
        layout.addView(levelLabel)

        // Title
        val titleView = TextView(context).apply {
            text = data.title
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpToPx(8) }
        }
        layout.addView(titleView)

        // Message
        val messageView = TextView(context).apply {
            text = data.message
            textSize = 14f
            setTextColor(Color.parseColor("#CCCCCC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpToPx(16) }
        }
        layout.addView(messageView)

        // Red flags
        if (data.details.isNotEmpty()) {
            val flagsHeader = TextView(context).apply {
                text = "🚩 Red Flags"
                textSize = 15f
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpToPx(8) }
            }
            layout.addView(flagsHeader)

            for (detail in data.details) {
                val item = TextView(context).apply {
                    text = "• $detail"
                    textSize = 13f
                    setTextColor(Color.parseColor("#FF9090"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(4) }
                }
                layout.addView(item)
            }
        }

        // Recommendations
        if (data.recommendations.isNotEmpty()) {
            val recHeader = TextView(context).apply {
                text = "✅ Recommendations"
                textSize = 15f
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dpToPx(12)
                    bottomMargin = dpToPx(8)
                }
            }
            layout.addView(recHeader)

            for (rec in data.recommendations) {
                val item = TextView(context).apply {
                    text = "→ $rec"
                    textSize = 13f
                    setTextColor(Color.parseColor("#90FF90"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(4) }
                }
                layout.addView(item)
            }
        }

        // Dismiss button
        val dismissBtn = TextView(context).apply {
            text = "DISMISS"
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#333344"))
            setPadding(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(20) }
            setOnClickListener { dismiss() }
        }
        layout.addView(dismissBtn)

        scrollView.addView(layout)
        return scrollView
    }

    private fun createLayoutParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams().apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            format = PixelFormat.TRANSLUCENT
        }
    }

    private fun getColorForLevel(level: EnhancedSentinelBubble.ThreatLevel): Int {
        return when (level) {
            EnhancedSentinelBubble.ThreatLevel.SAFE -> Color.parseColor("#4CAF50")
            EnhancedSentinelBubble.ThreatLevel.SCANNING -> Color.parseColor("#2196F3")
            EnhancedSentinelBubble.ThreatLevel.WARNING -> Color.parseColor("#FF9800")
            EnhancedSentinelBubble.ThreatLevel.DANGER -> Color.parseColor("#F44336")
            EnhancedSentinelBubble.ThreatLevel.CRITICAL -> Color.parseColor("#B71C1C")
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
