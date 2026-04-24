package com.example.minorproject.threat

import android.content.Context
import android.util.Log
import com.example.minorproject.ml.TFLiteInferenceEngine
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.ml.WordPieceTokenizer
import java.security.MessageDigest

/**
 * SharedThreatEngine — THE single pipeline for ALL scam analysis.
 *
 * Used identically by:
 *   • SentinelAccessibilityService  (overlay / external detection)
 *   • ScanViewModel                 (in-app manual/live scan)
 *
 * Guarantees: same text → same score, always, inside or outside the app.
 */
object SharedThreatEngine {

    private const val TAG = "SentinelX.ThreatEngine"

    @Volatile private var tokenizer: WordPieceTokenizer? = null
    private val engineLock = Any()

    fun init(context: Context) {
        synchronized(engineLock) {
            if (tokenizer == null) {
                tokenizer = WordPieceTokenizer(context.applicationContext)
                TFLiteInferenceEngine.init(context.applicationContext)
                Log.i(TAG, "SharedThreatEngine initialised")
            }
        }
    }

    fun isReady(): Boolean = tokenizer != null

    /**
     * Full analysis pipeline. Returns a [ThreatResult] with every signal,
     * the boosted final score, and human-readable reasons.
     * MUST be called from a background thread.
     */
    fun analyze(text: String): ThreatResult {
        val tok = tokenizer ?: error("SharedThreatEngine.init() must be called first")
        val startMs = System.currentTimeMillis()

        // Step 1 — ML inference (70% weight, primary signal)
        val tokenized  = tok.tokenize(text)
        val mlResult   = TFLiteInferenceEngine.runInference(tokenized.inputIds, tokenized.attentionMask)
        val mlProb     = mlResult.scamProbability

        // Step 2 — Supplementary signal analysers
        val urlRisk      = UrlRiskAnalyzer.compute(text)
        val otpRisk      = OtpRiskAnalyzer.compute(text)
        val behaviorRisk = BehavioralRiskEngine.compute(text)

        // Step 3 — Weighted fusion
        val rawFused = (0.70f * mlProb + 0.15f * urlRisk + 0.10f * otpRisk + 0.05f * behaviorRisk)
            .coerceIn(0f, 1f)

        // Step 4 — Calibration boost (solves ML under-confidence problem)
        val finalScore = ScamSignalBooster.boost(rawFused, mlProb, urlRisk, otpRisk, behaviorRisk)

        // Step 5 — Threat level
        val level = when {
            finalScore >= 0.70f -> ThreatLevel.DANGER
            finalScore >= 0.30f -> ThreatLevel.WARNING
            else                -> ThreatLevel.SAFE
        }

        // Step 6 — Human-readable reasons
        val reasons = ThreatExplanationEngine.explain(mlProb, urlRisk, otpRisk, behaviorRisk, finalScore)

        val totalMs = System.currentTimeMillis() - startMs
        Log.i(TAG, "analyze → ml=${"%.3f".format(mlProb)} url=${"%.3f".format(urlRisk)} " +
            "otp=${"%.3f".format(otpRisk)} beh=${"%.3f".format(behaviorRisk)} " +
            "raw=${"%.3f".format(rawFused)} final=${"%.3f".format(finalScore)} " +
            "level=$level ${totalMs}ms")

        return ThreatResult(
            finalScore      = finalScore,
            threatLevel     = level,
            mlProbability   = mlProb,
            urlRisk         = urlRisk,
            otpRisk         = otpRisk,
            behavioralRisk  = behaviorRisk,
            reasons         = reasons,
            inferenceTimeMs = mlResult.inferenceTimeMs,
            totalTimeMs     = totalMs,
            messageHash     = sha256(text),
            textPreview     = text.take(80).replace("\n", " ").trim()
        )
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

data class ThreatResult(
    val finalScore: Float,
    val threatLevel: ThreatLevel,
    val mlProbability: Float,
    val urlRisk: Float,
    val otpRisk: Float,
    val behavioralRisk: Float,
    val reasons: List<String>,
    val inferenceTimeMs: Long,
    val totalTimeMs: Long,
    val messageHash: String,
    val textPreview: String
) {
    val finalScorePct: Int get() = (finalScore * 100).toInt()
    val breakdown: Map<String, Float> get() = mapOf(
        "AI Model"   to mlProbability,
        "Link Risk"  to urlRisk,
        "OTP Risk"   to otpRisk,
        "Behavioral" to behavioralRisk
    )
}
