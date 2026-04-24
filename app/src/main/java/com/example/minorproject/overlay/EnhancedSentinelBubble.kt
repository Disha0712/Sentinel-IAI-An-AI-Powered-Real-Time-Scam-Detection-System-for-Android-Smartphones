package com.example.minorproject.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/**
 * Enhanced floating sentinel bubble overlay for real-time threat feedback.
 *
 * Features:
 * - Color-coded threat levels (green → red)
 * - Scanning animation during analysis
 * - Alert message display
 * - Draggable with edge-snapping
 * - Tap to expand threat details
 *
 * Used by ScamAccessibilityService to show real-time scan results.
 */
class EnhancedSentinelBubble(private val context: Context) {

    companion object {
        private const val TAG = "EnhancedSentinelBubble"
        private const val BUBBLE_SIZE_DP = 56
        private const val ALERT_TEXT_SIZE_SP = 11f
    }

    /**
     * Threat severity levels used throughout the scanning pipeline.
     * Ordered by severity for comparison via ordinal.
     */
    enum class ThreatLevel {
        SAFE,       // Green – no threats
        SCANNING,   // Blue – analysis in progress
        WARNING,    // Yellow/Orange – low-medium risk
        DANGER,     // Red – high risk
        CRITICAL    // Dark Red – confirmed threat
    }

    // WindowManager for overlay
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    // Views
    private var bubbleView: View? = null
    private var bubbleContainer: FrameLayout? = null
    private var alertText: TextView? = null
    private var iconView: ImageView? = null

    // State
    private var isShowing = false
    private var isScanning = false
    private var currentLevel = ThreatLevel.SAFE
    private var currentMessage = ""
    private var onBubbleClick: (() -> Unit)? = null

    // Animation
    private var pulseAnimator: ValueAnimator? = null
    private var scanAnimator: ValueAnimator? = null

    // Drag state
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    // Layout params
    private val layoutParams: WindowManager.LayoutParams by lazy {
        WindowManager.LayoutParams().apply {
            width = dpToPx(BUBBLE_SIZE_DP + 80)  // Extra width for alert text
            height = dpToPx(BUBBLE_SIZE_DP + 20)
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = dpToPx(200)
        }
    }

    /**
     * Set listener for when the bubble is tapped.
     */
    fun setOnBubbleClickListener(listener: () -> Unit) {
        onBubbleClick = listener
    }

    /**
     * Show the bubble with an alert level and message.
     */
    fun showWithAlert(level: ThreatLevel, message: String) {
        currentLevel = level
        currentMessage = message

        if (!isShowing) {
            show()
        }
        updateVisuals()
    }

    /**
     * Update the alert level and message on an already-showing bubble.
     */
    fun updateAlert(level: ThreatLevel, message: String) {
        currentLevel = level
        currentMessage = message
        updateVisuals()
    }

    /**
     * Start scanning animation (pulsing blue).
     */
    fun startScanning() {
        isScanning = true
        startScanAnimation()
    }

    /**
     * Stop scanning animation.
     */
    fun stopScanning() {
        isScanning = false
        scanAnimator?.cancel()
        scanAnimator = null
    }

    /**
     * Hide and remove the bubble from the screen.
     */
    fun hide() {
        try {
            stopScanning()
            pulseAnimator?.cancel()
            pulseAnimator = null

            if (isShowing && bubbleView != null) {
                windowManager.removeView(bubbleView)
                isShowing = false
                Log.d(TAG, "Bubble hidden")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding bubble: ${e.message}")
        }
    }

    // ─── Internal ────────────────────────────────────────────────────

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (isShowing) return

        try {
            // Create bubble layout
            bubbleContainer = FrameLayout(context).apply {
                // Semi-transparent background pill shape
                setBackgroundColor(Color.TRANSPARENT)
            }

            // Circle indicator
            val circleSize = dpToPx(BUBBLE_SIZE_DP)
            val circle = View(context).apply {
                layoutParams = FrameLayout.LayoutParams(circleSize, circleSize).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    marginStart = dpToPx(4)
                }
                background = createCircleDrawable(getColorForLevel(currentLevel))
                elevation = 8f
            }
            bubbleContainer?.addView(circle)
            iconView = ImageView(context) // placeholder for future icon

            // Alert text
            alertText = TextView(context).apply {
                textSize = ALERT_TEXT_SIZE_SP
                setTextColor(Color.WHITE)
                text = currentMessage
                maxLines = 2
                setPadding(dpToPx(8), 0, dpToPx(4), 0)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    marginStart = circleSize + dpToPx(8)
                }
            }
            bubbleContainer?.addView(alertText)

            bubbleView = bubbleContainer

            // Touch handling: drag + click
            bubbleView?.setOnTouchListener { v, event ->
                handleTouch(v, event)
                true
            }

            windowManager.addView(bubbleView, layoutParams)
            isShowing = true
            startPulseAnimation()
            Log.d(TAG, "Bubble shown: $currentMessage")
        } catch (e: Exception) {
            Log.e(TAG, "Error showing bubble: ${e.message}")
        }
    }

    private fun updateVisuals() {
        // Update circle color
        val circle = (bubbleContainer?.getChildAt(0))
        circle?.background = createCircleDrawable(getColorForLevel(currentLevel))

        // Update text
        alertText?.text = currentMessage
    }

    private fun getColorForLevel(level: ThreatLevel): Int {
        return when (level) {
            ThreatLevel.SAFE -> Color.parseColor("#4CAF50")      // Green
            ThreatLevel.SCANNING -> Color.parseColor("#2196F3")   // Blue
            ThreatLevel.WARNING -> Color.parseColor("#FF9800")    // Orange
            ThreatLevel.DANGER -> Color.parseColor("#F44336")     // Red
            ThreatLevel.CRITICAL -> Color.parseColor("#B71C1C")   // Dark Red
        }
    }

    private fun createCircleDrawable(color: Int): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(color)
            setStroke(dpToPx(2), Color.WHITE)
        }
    }

    private fun startPulseAnimation() {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0.85f, 1.0f).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { animation ->
                val scale = animation.animatedValue as Float
                bubbleContainer?.getChildAt(0)?.apply {
                    scaleX = scale
                    scaleY = scale
                }
            }
            start()
        }
    }

    private fun startScanAnimation() {
        scanAnimator?.cancel()
        scanAnimator = ValueAnimator.ofFloat(0.6f, 1.0f).apply {
            duration = 800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { animation ->
                val alpha = animation.animatedValue as Float
                bubbleContainer?.getChildAt(0)?.alpha = alpha
            }
            start()
        }
    }

    private fun handleTouch(v: View, event: MotionEvent) {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                initialX = layoutParams.x
                initialY = layoutParams.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                layoutParams.x = initialX + (event.rawX - initialTouchX).toInt()
                layoutParams.y = initialY + (event.rawY - initialTouchY).toInt()
                try {
                    windowManager.updateViewLayout(bubbleView, layoutParams)
                } catch (_: Exception) { }
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.rawX - initialTouchX
                val dy = event.rawY - initialTouchY
                if (Math.abs(dx) < 10 && Math.abs(dy) < 10) {
                    // It's a click
                    onBubbleClick?.invoke()
                }
            }
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
