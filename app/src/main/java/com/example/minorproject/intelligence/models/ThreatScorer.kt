package com.example.minorproject.intelligence.models

/**
 * Threat Scorer
 * Applies dynamic risk curve formula:
 * risk = (content_threat + link_grade + transaction_anomaly) / user_trust_weight
 * Includes severity classification and explanation generation.
 */
class ThreatScorer {

    /**
     * Calculate final risk score using the dynamic risk curve.
     */
    fun calculateFinalScore(
        mergedRisk: ContextMerger.MergedRisk,
        userTrustProfile: Float = 1.0f
    ): ScoredThreat {
        val rawScore = (mergedRisk.contentScore + mergedRisk.linkScore + mergedRisk.paymentScore) / 3f
        val adjustedScore = (rawScore / userTrustProfile).coerceIn(0f, 1f)

        return ScoredThreat(
            finalScore = adjustedScore,
            severity = classifySeverity(adjustedScore),
            explanation = generateExplanation(mergedRisk, adjustedScore),
            intentType = classifyIntentType(mergedRisk),
            confidence = mergedRisk.confidence,
            threats = mergedRisk.threats
        )
    }

    private fun classifySeverity(score: Float): ThreatSeverity {
        return when {
            score >= 0.8f -> ThreatSeverity.CRITICAL
            score >= 0.6f -> ThreatSeverity.HIGH
            score >= 0.4f -> ThreatSeverity.MEDIUM
            score >= 0.2f -> ThreatSeverity.LOW
            else -> ThreatSeverity.SAFE
        }
    }

    private fun generateExplanation(mergedRisk: ContextMerger.MergedRisk, finalScore: Float): String {
        val reasons = mutableListOf<String>()

        if (mergedRisk.contentScore > 0.5f) {
            reasons.add("Suspicious language patterns detected in the message content")
        }
        if (mergedRisk.linkScore > 0.5f) {
            reasons.add("One or more links appear potentially malicious")
        }
        if (mergedRisk.paymentScore > 0.4f) {
            reasons.add("Unusual payment request or UPI transaction pattern detected")
        }

        return if (reasons.isEmpty()) {
            "No significant threats detected. The content appears to be safe."
        } else {
            reasons.joinToString(". ") + "."
        }
    }

    private fun classifyIntentType(mergedRisk: ContextMerger.MergedRisk): IntentType {
        if (mergedRisk.threats.isEmpty()) return IntentType.GENERAL

        val allThreats = mergedRisk.threats.joinToString(" ").lowercase()
        return when {
            allThreats.contains("otp") || allThreats.contains("pin") || allThreats.contains("cvv") -> IntentType.OTP_THEFT
            allThreats.contains("phishing") || allThreats.contains("credential") -> IntentType.PHISHING
            allThreats.contains("collect request") || allThreats.contains("payment") -> IntentType.PAYMENT_FRAUD
            allThreats.contains("prize") || allThreats.contains("lottery") || allThreats.contains("won") -> IntentType.LOTTERY_SCAM
            allThreats.contains("urgent") || allThreats.contains("immediately") -> IntentType.URGENCY_SCAM
            allThreats.contains("impersonat") || allThreats.contains("bank") -> IntentType.IMPERSONATION
            else -> IntentType.GENERAL
        }
    }

    data class ScoredThreat(
        val finalScore: Float,
        val severity: ThreatSeverity,
        val explanation: String,
        val intentType: IntentType,
        val confidence: Float,
        val threats: List<String>
    )

    enum class ThreatSeverity {
        SAFE, LOW, MEDIUM, HIGH, CRITICAL
    }

    enum class IntentType {
        URGENCY_SCAM,
        PHISHING,
        PAYMENT_FRAUD,
        OTP_THEFT,
        LOTTERY_SCAM,
        IMPERSONATION,
        GENERAL
    }
}
