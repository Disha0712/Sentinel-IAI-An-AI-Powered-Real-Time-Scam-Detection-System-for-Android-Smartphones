package com.example.minorproject.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.*
import com.example.minorproject.ml.InferenceResult
import com.example.minorproject.ml.ThreatLevel

class SentinelOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val activeViews = mutableListOf<View>()
    private val handler = Handler(Looper.getMainLooper())

    private val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    else
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE

    private var bubbleView: View? = null
    private var expandedCard: View? = null
    private var lastResult: InferenceResult? = null

    // ─────────── PUBLIC API ─────────────────────────────────────────────────

    fun show(result: InferenceResult) {
        if (result.threatLevel == ThreatLevel.SAFE) return
        if (result.threatLevel == ThreatLevel.DANGER) vibrate()
        dismissAll()
        lastResult = result
        showFloatingCard(result)
    }

    fun dismissAll() {
        handler.removeCallbacksAndMessages(null) // cancel all pending auto-dismiss timers
        activeViews.forEach {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        activeViews.clear()
        expandedCard = null
        bubbleView = null
    }

    // ─────────── FLOATING CARD (auto-expands on detection) ──────────────────

    @SuppressLint("SetTextI18n", "ClickableViewAccessibility")
    private fun showFloatingCard(result: InferenceResult) {
        val isDanger = result.threatLevel == ThreatLevel.DANGER
        val pct = (result.scamProbability * 100).toInt()

        val accentColor = if (isDanger) Color.parseColor("#E53935") else Color.parseColor("#FF9800")
        val cardBg = Color.parseColor("#1A1A2E")
        val textPrimary = Color.WHITE
        val textSecondary = Color.parseColor("#B0B0B0")

        // ── Main card container
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedDrawable(cardBg, 20)
            elevation = 20f
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
        }

        // ── Row 1: Header (🔴 AI GUARDIAN  ^ X)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Red dot
        val dotView = View(context).apply {
            background = makeCircleDrawable(Color.parseColor("#E53935"))
            layoutParams = LinearLayout.LayoutParams(dpToPx(10), dpToPx(10)).also {
                it.rightMargin = dpToPx(8)
            }
        }

        val titleLabel = TextView(context).apply {
            text = "AI GUARDIAN"
            setTextColor(textPrimary)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        // Collapse button (^)
        val collapseBtn = TextView(context).apply {
            text = "∧"
            setTextColor(textSecondary)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(dpToPx(8), 0, dpToPx(8), 0)
        }

        // Close button (×)
        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(textSecondary)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dpToPx(8), 0, 0, 0)
        }

        headerRow.addView(dotView)
        headerRow.addView(titleLabel)
        headerRow.addView(collapseBtn)
        headerRow.addView(closeBtn)

        // ── Row 2: Badge + Score
        val badgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpToPx(10), 0, dpToPx(6))
        }

        // DANGER / WARNING badge
        val badge = TextView(context).apply {
            text = if (isDanger) "DANGER" else "WARNING"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            background = makeRoundedDrawable(accentColor, 6)
            setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
        }

        val scoreText = TextView(context).apply {
            text = "${pct}%"
            setTextColor(accentColor)
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setPadding(dpToPx(12), 0, 0, 0)
        }

        badgeRow.addView(badge)
        badgeRow.addView(scoreText)

        // ── Row 3: Threat title — use actual detected category
        val threatTitle = TextView(context).apply {
            text = when (result.category) {
                "OTP_SCAM" -> "OTP Scam Detected"
                "PHISHING_LINK" -> "Phishing Link Detected"
                "UPI_FRAUD" -> "UPI Fraud Attempt"
                "FAKE_BANK_ALERT" -> "Fake Bank Alert"
                "SOCIAL_ENGINEERING" -> "Social Engineering"
                "QR_SCAM" -> "QR Code Scam"
                else -> if (isDanger) "High Scam Risk Detected" else "Suspicious Content Detected"
            }
            setTextColor(textPrimary)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dpToPx(2), 0, dpToPx(2))
        }

        // ── Row 4: Description — category-specific advice
        val descText = TextView(context).apply {
            text = when (result.category) {
                "OTP_SCAM" -> "Never share your OTP with anyone.\nThis is likely a fraud attempt."
                "PHISHING_LINK" -> "Do NOT click any links in this message.\nThey may steal your credentials."
                "UPI_FRAUD" -> "Do NOT approve any UPI collect\nrequests from unknown sources."
                "FAKE_BANK_ALERT" -> "Banks never ask for credentials via\nmessages. Contact your bank directly."
                "SOCIAL_ENGINEERING" -> "This message uses urgency tactics\nto manipulate you. Stay cautious."
                "QR_SCAM" -> "Do NOT scan unknown QR codes.\nThey may initiate unauthorized payments."
                else -> if (isDanger)
                    "This message contains phishing or\nsocial engineering tactics"
                else
                    "Exercise caution — this message may\ncontain misleading content"
            }
            setTextColor(textSecondary)
            textSize = 12f
            setLineSpacing(dpToPx(2).toFloat(), 1f)
            setPadding(0, 0, 0, dpToPx(4))
        }

        // ── Row 4.5: Message preview (which text triggered detection)
        val snippetSection = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedDrawable(Color.parseColor("#0DFFFFFF"), 8)
            setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
        }

        val snippetLabel = TextView(context).apply {
            text = "📌 Detected in:"
            setTextColor(Color.parseColor("#888888"))
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dpToPx(3))
        }

        val snippetText = TextView(context).apply {
            val preview = if (result.textSnippet.length > 100)
                "\"${result.textSnippet.take(100)}…\""
            else
                "\"${result.textSnippet}\""
            text = preview
            setTextColor(Color.parseColor("#CCCCCC"))
            textSize = 11f
            maxLines = 3
            setLineSpacing(dpToPx(1).toFloat(), 1f)
        }

        snippetSection.addView(snippetLabel)
        snippetSection.addView(snippetText)

        val snippetMargins = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).also { it.bottomMargin = dpToPx(8) }
        snippetSection.layoutParams = snippetMargins

        // ── Row 5: Action button — category-specific
        val actionBtn = TextView(context).apply {
            text = when (result.category) {
                "OTP_SCAM" -> "⚡ Do NOT share OTP"
                "PHISHING_LINK" -> "⚡ Do NOT click links"
                "UPI_FRAUD" -> "⚡ Reject payment request"
                "FAKE_BANK_ALERT" -> "⚡ Call your bank directly"
                else -> if (isDanger) "⚡ Do NOT share personal info" else "⚡ Proceed with caution"
            }
            setTextColor(if (isDanger) Color.parseColor("#FF6B6B") else Color.parseColor("#FFB74D"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            background = makeRoundedDrawable(
                if (isDanger) Color.parseColor("#1A3D0000") else Color.parseColor("#1A3D2000"),
                10
            )
            setPadding(dpToPx(14), dpToPx(10), dpToPx(14), dpToPx(10))
            gravity = Gravity.CENTER
        }

        // ── Assemble card
        card.addView(headerRow)
        card.addView(badgeRow)
        card.addView(threatTitle)
        card.addView(descText)
        if (result.textSnippet.isNotEmpty()) {
            card.addView(snippetSection)
        }
        card.addView(actionBtn)

        // ── Card entry animation
        card.scaleX = 0.6f
        card.scaleY = 0.6f
        card.alpha = 0f

        val params = cardParams()
        addView(card, params)
        expandedCard = card

        card.animate()
            .scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(350)
            .setInterpolator(OvershootInterpolator(0.8f))
            .start()

        // ── Button handlers
        closeBtn.setOnClickListener { dismissAll() }
        collapseBtn.setOnClickListener { collapseToOrbBubble(result) }
        actionBtn.setOnClickListener { /* no-op, just informational */ }

        // ── Make card draggable
        var initialX = 0; var initialY = 0
        var initialTouchX = 0f; var initialTouchY = 0f
        var isDragging = false

        card.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x; initialY = params.y
                    initialTouchX = event.rawX; initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) isDragging = true
                    params.x = initialX + dx; params.y = initialY + dy
                    try { windowManager.updateViewLayout(card, params) } catch (_: Exception) {}
                    true
                }
                else -> false
            }
        }

        // ── Auto-dismiss rules by threat level ──
        if (result.threatLevel == ThreatLevel.DANGER) {
            // DANGER: NO auto-collapse — require explicit user dismiss
            // User must tap close or mark safe
        } else {
            // WARNING: auto-collapse to bubble after 6s, then auto-dismiss bubble after 10s
            handler.postDelayed({
                if (expandedCard != null) collapseToOrbBubble(result)
                // Auto-dismiss the bubble after 10 more seconds
                handler.postDelayed({
                    dismissAll()
                }, 10_000)
            }, 6000)
        }
    }

    // ─────────── ORB BUBBLE (collapsed state) ───────────────────────────────

    @SuppressLint("ClickableViewAccessibility")
    private fun collapseToOrbBubble(result: InferenceResult) {
        // Dismiss the card first
        expandedCard?.let {
            it.animate().scaleX(0.5f).scaleY(0.5f).alpha(0f)
                .setDuration(200)
                .withEndAction { removeView(it) }
                .start()
        }
        expandedCard = null

        // Show floating orb bubble
        handler.postDelayed({ showOrbBubble(result) }, 220)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOrbBubble(result: InferenceResult) {
        val sizePx = dpToPx(56)
        val bubbleColor = if (result.threatLevel == ThreatLevel.DANGER)
            Color.parseColor("#E53935") else Color.parseColor("#FF9800")
        val pulseColor = if (result.threatLevel == ThreatLevel.DANGER)
            Color.parseColor("#44E53935") else Color.parseColor("#44FF9800")

        // Outer container with pulse ring
        val container = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(dpToPx(72), dpToPx(72))
        }

        // Pulse ring background
        val pulseRing = View(context).apply {
            background = makeCircleDrawable(pulseColor)
            layoutParams = FrameLayout.LayoutParams(dpToPx(72), dpToPx(72)).also {
                it.gravity = Gravity.CENTER
            }
        }

        // Main bubble circle
        val bubble = FrameLayout(context).apply {
            background = makeCircleDrawable(bubbleColor)
            elevation = 12f
            layoutParams = FrameLayout.LayoutParams(sizePx, sizePx).also {
                it.gravity = Gravity.CENTER
            }
        }

        // Shield icon + percentage text
        val innerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val shieldText = TextView(context).apply {
            text = "🛡"
            textSize = 18f
            gravity = Gravity.CENTER
        }

        val pctText = TextView(context).apply {
            text = "${(result.scamProbability * 100).toInt()}%"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        innerLayout.addView(shieldText)
        innerLayout.addView(pctText)
        bubble.addView(innerLayout)

        container.addView(pulseRing)
        container.addView(bubble)

        // Pulse animation loop
        fun animatePulse() {
            pulseRing.scaleX = 1f; pulseRing.scaleY = 1f; pulseRing.alpha = 1f
            pulseRing.animate()
                .scaleX(1.3f).scaleY(1.3f).alpha(0f)
                .setDuration(1000)
                .withEndAction { animatePulse() }
                .start()
        }
        animatePulse()

        // Entry animation
        container.scaleX = 0f; container.scaleY = 0f; container.alpha = 0f

        val params = bubbleParams()
        addView(container, params)
        bubbleView = container

        container.animate()
            .scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(400)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        // Drag + tap handling
        var initialX = 0; var initialY = 0
        var initialTouchX = 0f; var initialTouchY = 0f
        var isDragging = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x; initialY = params.y
                    initialTouchX = event.rawX; initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) isDragging = true
                    params.x = initialX + dx; params.y = initialY + dy
                    try { windowManager.updateViewLayout(container, params) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        // Tap → re-expand card
                        dismissBubble()
                        showFloatingCard(result)
                    }
                    true
                }
                else -> false
            }
        }

        // Auto-dismiss bubble after 30 seconds
        handler.postDelayed({
            if (expandedCard == null && bubbleView != null) dismissBubble()
        }, 30000)
    }

    // ─────────── HELPERS ────────────────────────────────────────────────────

    private fun makeCircleDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun makeRoundedDrawable(color: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(radiusDp).toFloat()
            setColor(color)
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    // ─────────── WindowManager params ───────────────────────────────────────

    private fun cardParams() = WindowManager.LayoutParams(
        dpToPx(280),
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).also {
        it.gravity = Gravity.TOP or Gravity.END
        it.x = dpToPx(16)
        it.y = dpToPx(80)
    }

    private fun bubbleParams() = WindowManager.LayoutParams(
        dpToPx(72),
        dpToPx(72),
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).also {
        it.gravity = Gravity.TOP or Gravity.START
        it.x = context.resources.displayMetrics.widthPixels - dpToPx(80)
        it.y = dpToPx(200)
    }

    // ─────────── View management ────────────────────────────────────────────

    private fun addView(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.addView(view, params)
            activeViews.add(view)
        } catch (e: Exception) {
            android.util.Log.e("SentinelX", "Failed to add overlay: ${e.message}", e)
        }
    }

    private fun removeView(view: View) {
        try {
            if (activeViews.remove(view)) windowManager.removeViewImmediate(view)
        } catch (_: Exception) {}
    }

    private fun dismissBubble() {
        bubbleView?.let {
            it.animate().scaleX(0f).scaleY(0f).alpha(0f)
                .setDuration(200)
                .withEndAction { removeView(it) }
                .start()
        }
        bubbleView = null
    }

    private fun dismissCard() {
        expandedCard?.let {
            it.animate().alpha(0f).setDuration(200)
                .withEndAction { removeView(it) }
                .start()
        }
        expandedCard = null
    }


    fun removeView() {
        activeViews.toList().forEach { removeView(it) }
    }

    private fun vibrate() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 300, 100, 300), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 100, 300), -1))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(longArrayOf(0, 300, 100, 300), -1)
                }
            }
        } catch (_: Exception) {}
    }
}
