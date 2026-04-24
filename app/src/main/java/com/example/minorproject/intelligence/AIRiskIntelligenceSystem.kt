package com.example.minorproject.intelligence

import android.content.Context
import android.util.Log
import com.example.minorproject.intelligence.models.ContextMerger
import com.example.minorproject.intelligence.models.RiskAnalyzer
import com.example.minorproject.intelligence.models.ThreatScorer
import com.example.minorproject.intelligence.processors.UPIQRAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

/**
 * AI Risk Intelligence System (ARIS)
 * Three-layer analysis pipeline:
 *   1. Pre-Processor: Transform text to features
 *   2. Reasoning Core: Parallel text, link, and payment analysis
 *   3. Context Merger: Fuse results with dynamic risk curve
 *
 * Currently uses ScamDetectionEngine patterns (via RiskAnalyzer bridge).
 * Architecture is ready for TFLite model integration.
 */
class AIRiskIntelligenceSystem(private val context: Context) {

    companion object {
        private const val TAG = "ARIS"
    }

    private val riskAnalyzer = RiskAnalyzer()
    private val upiAnalyzer = UPIQRAnalyzer()
    private val contextMerger = ContextMerger()
    private val threatScorer = ThreatScorer()

    private var userTrustProfile = 1.0f

    /**
     * Initialize the system (placeholder for TFLite model loading).
     */
    suspend fun initialize() = withContext(Dispatchers.IO) {
        // Future: Load TFLite models
        // fraudDetectorInterpreter = Interpreter(loadModelFile("fraud_detector.tflite"))
        // linkAnalyzerInterpreter = Interpreter(loadModelFile("link_analyzer.tflite"))
        Log.d(TAG, "AI Risk Intelligence System initialized")
    }

    /**
     * Main entry point: analyze text content for threats.
     */
    suspend fun analyzeText(text: String, sourceApp: String): RiskAssessment {
        return withContext(Dispatchers.Default) {
            try {
                // Step 1: Parallel analysis
                val textAnalysis = async { riskAnalyzer.analyzeText(text) }
                val linkAnalysis = async { riskAnalyzer.analyzeLinks(extractLinks(text)) }
                val upiAnalysis = async { upiAnalyzer.analyzeUpiContent(text) }

                val textResult = textAnalysis.await()
                val linkResult = linkAnalysis.await()
                val upiResult = upiAnalysis.await()

                // Step 2: Merge signals
                val mergedRisk = contextMerger.merge(
                    textScore = textResult.score,
                    textThreats = textResult.threats,
                    textConfidence = textResult.confidence,
                    linkScore = linkResult.score,
                    linkThreats = linkResult.threats,
                    linkConfidence = linkResult.confidence,
                    paymentScore = upiResult.score,
                    paymentThreats = upiResult.threats,
                    paymentConfidence = if (upiResult.threats.isNotEmpty()) 0.9f else 0.5f,
                    appContext = sourceApp
                )

                // Step 3: Final scoring
                val scoredThreat = threatScorer.calculateFinalScore(mergedRisk, userTrustProfile)

                RiskAssessment(
                    score = scoredThreat.finalScore,
                    severity = scoredThreat.severity,
                    explanation = scoredThreat.explanation,
                    intentType = scoredThreat.intentType,
                    confidence = scoredThreat.confidence,
                    threats = scoredThreat.threats,
                    timestamp = System.currentTimeMillis(),
                    sourceApp = sourceApp,
                    // Also include the original detailed analysis for UI display
                    textCategory = textResult.category,
                    textExplanation = textResult.explanation,
                    actionAdvice = textResult.actionAdvice
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error analyzing text content", e)
                RiskAssessment(
                    score = 0f,
                    severity = ThreatScorer.ThreatSeverity.SAFE,
                    explanation = "Unable to analyze content",
                    intentType = ThreatScorer.IntentType.GENERAL,
                    confidence = 0f,
                    threats = emptyList(),
                    timestamp = System.currentTimeMillis(),
                    sourceApp = sourceApp,
                    textCategory = "",
                    textExplanation = "",
                    actionAdvice = ""
                )
            }
        }
    }

    /**
     * Analyze a QR code / UPI URI for fraud.
     */
    fun analyzeQRCode(content: String): UPIQRAnalyzer.UpiAnalysisResult {
        return upiAnalyzer.analyzeUpiContent(content)
    }

    /**
     * Update user trust profile based on feedback.
     */
    fun updateUserTrustProfile(wasCorrect: Boolean) {
        if (wasCorrect) {
            userTrustProfile = (userTrustProfile * 0.95f + 0.05f).coerceIn(0.5f, 1.5f)
        } else {
            userTrustProfile = (userTrustProfile * 1.05f).coerceIn(0.5f, 1.5f)
        }
        Log.d(TAG, "Trust profile updated: $userTrustProfile")
    }

    private fun extractLinks(text: String): List<String> {
        val urlPattern = Regex(
            "(https?://[\\w\\-.~:/?#\\[\\]@!$&'()*+,;=%]+)" +
            "|(www\\.[\\w\\-.~:/?#\\[\\]@!$&'()*+,;=%]+)",
            RegexOption.IGNORE_CASE
        )
        return urlPattern.findAll(text).map { it.value.trim() }.toList()
    }

    fun cleanup() {
        Log.d(TAG, "ARIS cleanup complete")
    }

    data class RiskAssessment(
        val score: Float,
        val severity: ThreatScorer.ThreatSeverity,
        val explanation: String,
        val intentType: ThreatScorer.IntentType,
        val confidence: Float,
        val threats: List<String>,
        val timestamp: Long,
        val sourceApp: String,
        val textCategory: String,
        val textExplanation: String,
        val actionAdvice: String
    )
}
