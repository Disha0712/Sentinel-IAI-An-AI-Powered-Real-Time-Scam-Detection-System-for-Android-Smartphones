package com.example.minorproject.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import com.example.minorproject.R

/**
 * SentinelBubbleOverlay — Lave AI Style Floating Bubble
 *
 * Features:
 * - Always visible when monitoring apps open
 * - Draggable by user with smooth movement
 * - Snaps to screen edges when released
 * - Color changes based on threat level (green/orange/red)
 * - Pulsing animation (1.5s cycle)
 * - Scanning animation during analysis
 * - Tap to show threat details
 *
 * Size: 120dp diameter
 * Shape: Perfect circle with semi-transparent glass effect
 */
class SentinelBubbleOverlay(private val context: Context) {

    companion object {
        private const val TAG = "SentinelBubble"
        private const val BUBBLE_SIZE_DP = 64    // Compact bubble
        private const val SNAP_VELOCITY = 300     // ms for snap animation
        
        // Color scheme from master prompt
        val COLOR_SAFE = Color.parseColor("#4CAF50")       // Green
        val COLOR_MEDIUM = Color.parseColor("#FF9800")     // Orange
        val COLOR_HIGH = Color.parseColor("#FF5722")       // Deep Orange
        val COLOR_CRITICAL = Color.parseColor("#F44336")   // Red
    }

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isShowing = false
    private var currentColor = COLOR_SAFE
    private var pulseAnimator: ValueAnimator? = null
    private var onClickListener: (() -> Unit)? = null

    // Touch tracking
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var lastAction = 0

    fun setOnClickListener(listener: () -> Unit) {
        onClickListener = listener
    }

    /**
     * Show the bubble overlay on screen.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (isShowing) return
        try {
            windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val bubbleSizePx = (BUBBLE_SIZE_DP * context.resources.displayMetrics.density).toInt()

            // Create bubble view
            bubbleView = createBubbleView(bubbleSizePx)

            // Layout params for overlay
            layoutParams = WindowManager.LayoutParams(
                bubbleSizePx,
                bubbleSizePx,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 200
            }

            // Add touch listener for dragging
            bubbleView?.setOnTouchListener { v, event ->
                handleTouch(v, event)
            }

            windowManager?.addView(bubbleView, layoutParams)
            isShowing = true
            startPulseAnimation()
            Log.d(TAG, "Bubble overlay shown")
        } catch (e: Exception) {
            Log.e(TAG, "Error showing bubble", e)
        }
    }

    /**
     * Hide the bubble overlay.
     */
    fun hide() {
        if (!isShowing) return
        try {
            pulseAnimator?.cancel()
            windowManager?.removeView(bubbleView)
            bubbleView = null
            isShowing = false
            Log.d(TAG, "Bubble overlay hidden")
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding bubble", e)
        }
    }

    /**
     * Update the bubble color based on threat level.
     */
    fun setThreatLevel(level: ThreatDisplay) {
        currentColor = when (level) {
            ThreatDisplay.SAFE -> COLOR_SAFE
            ThreatDisplay.MEDIUM -> COLOR_MEDIUM
            ThreatDisplay.HIGH -> COLOR_HIGH
            ThreatDisplay.CRITICAL -> COLOR_CRITICAL
            ThreatDisplay.SCANNING -> COLOR_SAFE // Green while scanning
        }
        updateBubbleColor()
        if (level == ThreatDisplay.SCANNING) {
            startScanAnimation()
        }
    }

    // ── Private helpers ─────────────────────────────────────────────

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubbleView(sizePx: Int): View {
        val container = FrameLayout(context)

        // Background circle
        val background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(currentColor)
            alpha = 230 // Semi-transparent glass effect
        }
        container.background = background

        // Shield icon
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(sizePx / 5, sizePx / 5, sizePx / 5, sizePx / 5)
        }
        container.addView(icon, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Elevation shadow
        container.elevation = 12f

        return container
    }

    private fun updateBubbleColor() {
        try {
            val bg = (bubbleView as? FrameLayout)?.background as? GradientDrawable
            bg?.setColor(currentColor)
            bg?.alpha = 230
        } catch (e: Exception) {
            Log.e(TAG, "Error updating bubble color", e)
        }
    }

    private fun startPulseAnimation() {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(1f, 1.12f, 1f).apply {
            duration = 1500 // 1.5s cycle as specified
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val scale = it.animatedValue as Float
                bubbleView?.scaleX = scale
                bubbleView?.scaleY = scale
            }
            start()
        }
    }

    private fun startScanAnimation() {
        // Quick double-pulse for scanning indication
        bubbleView?.let { view ->
            val scanAnim = ValueAnimator.ofFloat(1f, 1.2f, 0.95f, 1.1f, 1f).apply {
                duration = 800
                interpolator = OvershootInterpolator()
                addUpdateListener {
                    val scale = it.animatedValue as Float
                    view.scaleX = scale
                    view.scaleY = scale
                }
            }
            scanAnim.start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun handleTouch(v: View, event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                initialX = layoutParams?.x ?: 0
                initialY = layoutParams?.y ?: 0
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                lastAction = MotionEvent.ACTION_DOWN
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                layoutParams?.x = initialX + (event.rawX - initialTouchX).toInt()
                layoutParams?.y = initialY + (event.rawY - initialTouchY).toInt()
                try {
                    windowManager?.updateViewLayout(bubbleView, layoutParams)
                } catch (e: Exception) { /* View not attached */ }
                lastAction = MotionEvent.ACTION_MOVE
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (lastAction == MotionEvent.ACTION_DOWN ||
                    (Math.abs(event.rawX - initialTouchX) < 10 && Math.abs(event.rawY - initialTouchY) < 10)) {
                    // It was a tap, not a drag
                    onClickListener?.invoke()
                } else {
                    // Snap to nearest edge
                    snapToEdge()
                }
                return true
            }
        }
        return false
    }

    private fun snapToEdge() {
        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val currentX = layoutParams?.x ?: 0

        val targetX = if (currentX < screenWidth / 2) 0 else screenWidth - (BUBBLE_SIZE_DP * displayMetrics.density).toInt()

        val animator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = SNAP_VELOCITY.toLong()
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener {
                layoutParams?.x = it.animatedValue as Int
                try {
                    windowManager?.updateViewLayout(bubbleView, layoutParams)
                } catch (e: Exception) { /* View not attached */ }
            }
        }
        animator.start()
    }

    fun isVisible(): Boolean = isShowing

    enum class ThreatDisplay {
        SAFE, MEDIUM, HIGH, CRITICAL, SCANNING
    }
}
