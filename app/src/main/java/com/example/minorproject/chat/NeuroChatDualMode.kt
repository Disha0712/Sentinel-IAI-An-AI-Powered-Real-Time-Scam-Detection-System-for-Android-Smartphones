package com.example.minorproject.chat

import com.example.minorproject.ai.ScamDetectionEngine
import com.example.minorproject.intelligence.AIRiskIntelligenceSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * NeuroChatDualMode
 * AI assistant with two modes:
 * - Quick Explain: Fast, concise explanation of threats
 * - Deep Analysis: Detailed forensic breakdown
 */
class NeuroChatDualMode {

    /**
     * Quick Explain mode — fast, 2-3 sentence explanation.
     */
    suspend fun quickExplain(text: String): ChatResponse = withContext(Dispatchers.Default) {
        val analysis = ScamDetectionEngine.analyze(text)
        ChatResponse(
            mode = Mode.QUICK_EXPLAIN,
            title = analysis.title,
            explanation = analysis.explanation,
            riskScore = analysis.riskScore,
            actionAdvice = analysis.actionAdvice,
            indicators = analysis.indicators,
            followUpSuggestions = generateFollowUp(analysis.riskScore)
        )
    }

    /**
     * Deep Analysis mode — comprehensive forensic analysis.
     */
    suspend fun deepAnalysis(
        text: String,
        riskSystem: AIRiskIntelligenceSystem
    ): ChatResponse = withContext(Dispatchers.Default) {
        val assessment = riskSystem.analyzeText(text, "user_chat")

        val detailedExplanation = buildString {
            appendLine("🔍 **Deep Analysis Report**")
            appendLine()
            appendLine("**Severity:** ${assessment.severity.name}")
            appendLine("**Risk Score:** ${(assessment.score * 100).toInt()}%")
            appendLine("**Confidence:** ${(assessment.confidence * 100).toInt()}%")
            appendLine("**Intent Type:** ${assessment.intentType.name.replace("_", " ")}")
            appendLine()

            if (assessment.threats.isNotEmpty()) {
                appendLine("**Detected Threats:**")
                assessment.threats.forEach { threat ->
                    appendLine("  • $threat")
                }
                appendLine()
            }

            appendLine("**Analysis:** ${assessment.textExplanation}")
            appendLine()

            if (assessment.actionAdvice.isNotBlank()) {
                appendLine("**Recommended Action:** ${assessment.actionAdvice}")
            }
        }

        ChatResponse(
            mode = Mode.DEEP_ANALYSIS,
            title = "Deep Analysis Complete",
            explanation = detailedExplanation,
            riskScore = (assessment.score * 100).toInt(),
            actionAdvice = assessment.actionAdvice,
            indicators = assessment.threats,
            followUpSuggestions = generateDeepFollowUp(assessment)
        )
    }

    /**
     * Analyze a URL for threats.
     */
    suspend fun analyzeUrl(url: String, riskSystem: AIRiskIntelligenceSystem): ChatResponse = withContext(Dispatchers.Default) {
        val assessment = riskSystem.analyzeText(url, "url_analysis")
        ChatResponse(
            mode = Mode.DEEP_ANALYSIS,
            title = "URL Analysis",
            explanation = "URL: $url\n\n${assessment.explanation}",
            riskScore = (assessment.score * 100).toInt(),
            actionAdvice = assessment.actionAdvice,
            indicators = assessment.threats,
            followUpSuggestions = listOf("Scan another URL", "View threat history")
        )
    }

    private fun generateFollowUp(riskScore: Int): List<String> {
        return when {
            riskScore >= 70 -> listOf(
                "Report this number",
                "Block the sender",
                "View similar scams",
                "Get deep analysis"
            )
            riskScore >= 40 -> listOf(
                "Analyze in detail",
                "Check sender history",
                "Learn about this scam type"
            )
            else -> listOf(
                "Scan a URL",
                "View safety tips",
                "Check another message"
            )
        }
    }

    private fun generateDeepFollowUp(assessment: AIRiskIntelligenceSystem.RiskAssessment): List<String> {
        val suggestions = mutableListOf<String>()
        if (assessment.score > 0.5f) {
            suggestions.add("Report to Cyber Crime Portal")
            suggestions.add("Block & report sender")
        }
        suggestions.add("Scan another message")
        suggestions.add("View threat history")
        return suggestions
    }

    data class ChatResponse(
        val mode: Mode,
        val title: String,
        val explanation: String,
        val riskScore: Int,
        val actionAdvice: String,
        val indicators: List<String>,
        val followUpSuggestions: List<String>
    )

    enum class Mode {
        QUICK_EXPLAIN, DEEP_ANALYSIS
    }
}
