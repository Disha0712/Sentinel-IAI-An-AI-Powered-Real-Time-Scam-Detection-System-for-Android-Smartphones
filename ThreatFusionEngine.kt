package com.sentinelx.threat

import com.sentinelx.ml.ThreatLevel

data class FusionResult(
    val finalScore: Float,
    val threatLevel: ThreatLevel,
    val mlProbability: Float,
    val urlRisk: Float,
    val otpRisk: Float,
    val behavioralRisk: Float,
    val breakdown: Map<String, Float>
)

object ThreatFusionEngine {

    // Signal weights — ML remains dominant at 70%
    private const val WEIGHT_ML = 0.70f
    private const val WEIGHT_URL = 0.15f
    private const val WEIGHT_OTP = 0.10f
    private const val WEIGHT_BEHAVIORAL = 0.05f

    /**
     * Combines all four signals into a single weighted final score.
     *
     * finalScore = 0.70*ML + 0.15*URL + 0.10*OTP + 0.05*Behavioral
     *
     * Thresholds:
     *   SAFE      < 0.30
     *   WARNING   0.30 – 0.69
     *   DANGER   >= 0.70
     */
    fun compute(
        mlProbability: Float,
        urlRisk: Float,
        otpRisk: Float,
        behavioralRisk: Float
    ): FusionResult {
        val finalScore = (
            WEIGHT_ML * mlProbability +
            WEIGHT_URL * urlRisk +
            WEIGHT_OTP * otpRisk +
            WEIGHT_BEHAVIORAL * behavioralRisk
        ).coerceIn(0.0f, 1.0f)

        val threatLevel = when {
            finalScore >= 0.70f -> ThreatLevel.DANGER
            finalScore >= 0.30f -> ThreatLevel.WARNING
            else -> ThreatLevel.SAFE
        }

        val breakdown = mapOf(
            "ml_contribution" to WEIGHT_ML * mlProbability,
            "url_contribution" to WEIGHT_URL * urlRisk,
            "otp_contribution" to WEIGHT_OTP * otpRisk,
            "behavioral_contribution" to WEIGHT_BEHAVIORAL * behavioralRisk,
            "ml_raw" to mlProbability,
            "url_raw" to urlRisk,
            "otp_raw" to otpRisk,
            "behavioral_raw" to behavioralRisk
        )

        return FusionResult(
            finalScore = finalScore,
            threatLevel = threatLevel,
            mlProbability = mlProbability,
            urlRisk = urlRisk,
            otpRisk = otpRisk,
            behavioralRisk = behavioralRisk,
            breakdown = breakdown
        )
    }
}
