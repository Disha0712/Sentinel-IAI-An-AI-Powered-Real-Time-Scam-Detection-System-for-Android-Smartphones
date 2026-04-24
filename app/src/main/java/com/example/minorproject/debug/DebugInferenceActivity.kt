package com.example.minorproject.debug

import android.app.Activity
import android.os.Bundle
import android.widget.*
import com.example.minorproject.engine.MessageType
import com.example.minorproject.engine.ThreatInput
import com.example.minorproject.engine.UnifiedThreatEngine

/**
 * DebugInferenceActivity — thin UI wrapper over UnifiedThreatEngine.
 *
 * ALL scoring is delegated to UnifiedThreatEngine.analyze().
 * There is ZERO inline scoring logic here, which guarantees that
 * the in-app result is bit-for-bit identical to the overlay result
 * for the same input text.
 */
class DebugInferenceActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Init engine (idempotent — safe to call multiple times)
        UnifiedThreatEngine.init(applicationContext)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
            setBackgroundColor(0xFF0F0F1A.toInt())
        }

        val title = TextView(this).apply {
            text = "🔬 SentinelX Debug Console"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, 24)
        }

        val inputField = EditText(this).apply {
            hint = "Paste message to test inference…"
            setHintTextColor(0xFF666666.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF1E1E30.toInt())
            minLines = 4
            maxLines = 6
            setPadding(24, 24, 24, 24)
        }

        val runBtn = Button(this).apply {
            text = "▶ Run Inference"
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF6366F1.toInt())
        }

        val scrollView = ScrollView(this)
        val resultView = TextView(this).apply {
            setTextColor(0xFF00FF88.toInt())
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(16, 16, 16, 16)
        }
        scrollView.addView(resultView)

        runBtn.setOnClickListener {
            val text = inputField.text.toString()
            if (text.isBlank()) {
                resultView.text = "⚠ Enter text to analyze"
                return@setOnClickListener
            }
            analyzeWithUnifiedEngine(text, resultView)
        }

        layout.addView(title)
        layout.addView(inputField)
        layout.addView(runBtn)
        layout.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))
        setContentView(layout)
    }

    private fun analyzeWithUnifiedEngine(text: String, output: TextView) {
        Thread {
            try {
                val input = ThreatInput(
                    text          = text,
                    sourceApp     = "com.example.minorproject.debug",
                    sourceContext = "in_app",
                    messageType   = MessageType.UNKNOWN,
                    timestamp     = System.currentTimeMillis()
                )
                val result = UnifiedThreatEngine.analyze(input)

                val sb = StringBuilder()
                sb.appendLine("═══════════ UNIFIED ENGINE RESULTS ═══════════")
                sb.appendLine()
                sb.appendLine("📋 INPUT")
                sb.appendLine("  Hash:    ${result.textHash}")
                sb.appendLine("  Length:  ${text.length} chars")
                sb.appendLine("  Preview: ${text.take(80)}")
                sb.appendLine()
                sb.appendLine("📊 ENSEMBLE SCORES")
                sb.appendLine("  ML Model:   ${"%.4f".format(result.mlScore)}  (weight 0.70)")
                sb.appendLine("  URL Risk:   ${"%.4f".format(result.urlScore)}  (weight 0.20)")
                sb.appendLine("  Behavioral: ${"%.4f".format(result.behaviorScore)}  (weight 0.05)")
                sb.appendLine("  Structural: ${"%.4f".format(result.structuralScore)}  (weight 0.05)")
                sb.appendLine("  ─────────────────────────────────────────")
                sb.appendLine("  Final Score: ${"%.4f".format(result.finalScore)} (${result.finalScorePct}%)")
                sb.appendLine("  Threat Level: ${result.level.name}")
                sb.appendLine("  Processing: ${result.processingTimeMs}ms on-device")
                sb.appendLine()
                if (result.triggeredRules.isNotEmpty()) {
                    sb.appendLine("🔍 TRIGGERED SIGNALS")
                    result.triggeredRules.forEach { sb.appendLine("  • $it") }
                    sb.appendLine()
                }
                sb.appendLine("🎯 THRESHOLDS: SAFE < 0.40  WARNING < 0.70  DANGER ≥ 0.70")
                sb.appendLine()
                sb.appendLine("ℹ️  NOTE: This result is IDENTICAL to the overlay result")
                sb.appendLine("   for the same text. Both use UnifiedThreatEngine.analyze().")
                sb.appendLine("═══════════════════════════════════════════════")

                runOnUiThread {
                    output.text = sb.toString()
                    output.setTextColor(
                        when (result.level.name) {
                            "DANGER"  -> 0xFFFF4444.toInt()
                            "WARNING" -> 0xFFFF9800.toInt()
                            else      -> 0xFF00FF88.toInt()
                        }
                    )
                }
            } catch (e: Exception) {
                runOnUiThread {
                    output.text = "❌ Error: ${e.message}\n${e.stackTraceToString()}"
                    output.setTextColor(0xFFFF4444.toInt())
                }
            }
        }.start()
    }
}
