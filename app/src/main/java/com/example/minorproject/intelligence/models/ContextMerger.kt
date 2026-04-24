package com.example.minorproject.intelligence.models

/**
 * Context Merger
 * Fuses risk signals from multiple analysis streams into a unified assessment.
 * Implements weighted evidence fusion with confidence scoring.
 */
class ContextMerger {

    /**
     * Merge results from text, link, and payment analysis streams.
     */
    fun merge(
        textScore: Float,
        textThreats: List<String>,
        textConfidence: Float,
        linkScore: Float,
        linkThreats: List<String>,
        linkConfidence: Float,
        paymentScore: Float,
        paymentThreats: List<String>,
        paymentConfidence: Float,
        appContext: String
    ): MergedRisk {
        // Weight scores based on context confidence
        val weightedTextScore = textScore * textConfidence
        val weightedLinkScore = linkScore * linkConfidence
        val weightedPaymentScore = paymentScore * paymentConfidence

        // Calculate overall confidence
        val overallConfidence = calculateOverallConfidence(
            textConfidence, linkConfidence, paymentConfidence
        )

        // Apply app context boost
        val contextMultiplier = getAppContextMultiplier(appContext)

        // Merge threats
        val allThreats = (textThreats + linkThreats + paymentThreats).distinct()

        return MergedRisk(
            contentScore = weightedTextScore * contextMultiplier,
            linkScore = weightedLinkScore * contextMultiplier,
            paymentScore = weightedPaymentScore * contextMultiplier,
            confidence = overallConfidence,
            threats = allThreats,
            dominantSignal = determineDominantSignal(weightedTextScore, weightedLinkScore, weightedPaymentScore)
        )
    }

    private fun calculateOverallConfidence(
        textConf: Float,
        linkConf: Float,
        paymentConf: Float
    ): Float {
        // Use max confidence as baseline, boost if multiple signals agree
        val maxConf = maxOf(textConf, linkConf, paymentConf)
        val agreementBonus = listOf(textConf, linkConf, paymentConf)
            .count { it > 0.5f } * 0.05f
        return (maxConf + agreementBonus).coerceIn(0f, 1f)
    }

    private fun getAppContextMultiplier(appContext: String): Float {
        // Apps where scams are more common get a multiplier boost
        return when {
            appContext.contains("whatsapp", true) -> 1.2f
            appContext.contains("telegram", true) -> 1.3f
            appContext.contains("sms", true) || appContext.contains("message", true) -> 1.1f
            appContext.contains("chrome", true) || appContext.contains("browser", true) -> 1.15f
            appContext.contains("pay", true) || appContext.contains("upi", true) -> 1.25f
            else -> 1.0f
        }
    }

    private fun determineDominantSignal(text: Float, link: Float, payment: Float): SignalType {
        return when {
            payment >= text && payment >= link -> SignalType.PAYMENT
            link >= text && link >= payment -> SignalType.LINK
            else -> SignalType.TEXT
        }
    }

    data class MergedRisk(
        val contentScore: Float,
        val linkScore: Float,
        val paymentScore: Float,
        val confidence: Float,
        val threats: List<String>,
        val dominantSignal: SignalType
    )

    enum class SignalType {
        TEXT, LINK, PAYMENT
    }
}
