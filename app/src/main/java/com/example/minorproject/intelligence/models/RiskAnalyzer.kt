package com.example.minorproject.intelligence.models

import com.example.minorproject.ai.ScamDetectionEngine
import com.example.minorproject.intelligence.processors.LinkAnalyzer
import com.example.minorproject.intelligence.processors.TextPreprocessor

/**
 * Risk Analyzer
 * Bridges the existing ScamDetectionEngine with the new intelligence pipeline.
 * In the future, this will use TFLite models for inference.
 * Currently wraps the pattern-based detection engine with the new scoring framework.
 */
class RiskAnalyzer {

    private val textPreprocessor = TextPreprocessor()
    private val linkAnalyzer = LinkAnalyzer()

    /**
     * Analyze text content using the existing ScamDetectionEngine and normalize to 0-1 scale.
     */
    fun analyzeText(text: String): TextAnalysisResult {
        val processed = textPreprocessor.preprocess(text)
        val scamAnalysis = ScamDetectionEngine.analyze(text)

        // Normalize the 0-100 score to 0-1
        val normalizedScore = scamAnalysis.riskScore / 100f

        return TextAnalysisResult(
            score = normalizedScore,
            threats = scamAnalysis.indicators,
            confidence = calculateTextConfidence(processed.features, normalizedScore),
            category = scamAnalysis.category.name,
            explanation = scamAnalysis.explanation,
            actionAdvice = scamAnalysis.actionAdvice,
            features = processed.features
        )
    }

    /**
     * Analyze a list of URLs for malicious content.
     */
    fun analyzeLinks(links: List<String>): LinkAnalysisResult {
        if (links.isEmpty()) {
            return LinkAnalysisResult(
                score = 0f,
                threats = emptyList(),
                confidence = 1f,
                analyzedUrls = emptyList()
            )
        }

        val results = links.map { linkAnalyzer.analyzeUrl(it) }
        val highestRisk = results.maxByOrNull { it.score }
        val allThreats = results.flatMap { it.threats }.distinct()

        return LinkAnalysisResult(
            score = highestRisk?.score ?: 0f,
            threats = allThreats,
            confidence = if (links.isNotEmpty()) 0.85f else 1f,
            analyzedUrls = results
        )
    }

    private fun calculateTextConfidence(features: TextPreprocessor.TextFeatures, score: Float): Float {
        // Higher confidence when multiple indicators are present
        var confidence = 0.5f
        var indicators = 0
        if (features.hasOtpMention) indicators++
        if (features.hasUrl) indicators++
        if (features.hasUpiId) indicators++
        if (features.hasBankMention) indicators++
        if (features.hasPaymentMention) indicators++
        if (features.hasRewardClaim) indicators++
        if (features.urgencyScore > 0.3f) indicators++

        confidence += indicators * 0.07f

        // Higher score also increases confidence
        if (score > 0.6f) confidence += 0.1f

        return confidence.coerceIn(0.3f, 0.95f)
    }

    data class TextAnalysisResult(
        val score: Float,
        val threats: List<String>,
        val confidence: Float,
        val category: String,
        val explanation: String,
        val actionAdvice: String,
        val features: TextPreprocessor.TextFeatures
    )

    data class LinkAnalysisResult(
        val score: Float,
        val threats: List<String>,
        val confidence: Float,
        val analyzedUrls: List<LinkAnalyzer.LinkAnalysisResult>
    )
}
