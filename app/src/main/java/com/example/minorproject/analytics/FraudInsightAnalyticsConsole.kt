package com.example.minorproject.analytics

import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.Alert
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.intelligence.AIRiskIntelligenceSystem
import com.example.minorproject.intelligence.models.ThreatScorer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Fraud Insight Analytics Console
 * Tracks, aggregates, and surfaces threat analytics data.
 * Now syncs from ThreatManager so Risk Trends matches Dashboard & History.
 */
class FraudInsightAnalyticsConsole {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _threatHistory = MutableStateFlow<List<ThreatRecord>>(emptyList())
    val threatHistory: StateFlow<List<ThreatRecord>> = _threatHistory.asStateFlow()

    private val _analytics = MutableStateFlow(AnalyticsSummary())
    val analytics: StateFlow<AnalyticsSummary> = _analytics.asStateFlow()

    init {
        // Observe ThreatManager alerts and convert to ThreatRecords
        scope.launch {
            ThreatManager.alerts.collect { alerts ->
                val records = alerts
                    .filter { it.riskLevel != RiskLevel.SAFE }
                    .map { it.toThreatRecord() }
                _threatHistory.value = records
                updateAnalytics(records)
            }
        }
    }

    /**
     * Record a new threat event from AIRiskIntelligenceSystem (legacy API).
     */
    fun recordThreat(assessment: AIRiskIntelligenceSystem.RiskAssessment) {
        val record = ThreatRecord(
            id = System.currentTimeMillis(),
            timestamp = assessment.timestamp,
            score = assessment.score,
            severity = assessment.severity,
            intentType = assessment.intentType,
            threats = assessment.threats,
            sourceApp = assessment.sourceApp,
            explanation = assessment.explanation
        )

        val updated = (_threatHistory.value + record).takeLast(500)
        _threatHistory.value = updated
        updateAnalytics(updated)
    }

    private fun Alert.toThreatRecord(): ThreatRecord {
        val severity = when (riskLevel) {
            RiskLevel.DANGER -> ThreatScorer.ThreatSeverity.CRITICAL
            RiskLevel.HIGH -> ThreatScorer.ThreatSeverity.HIGH
            RiskLevel.MEDIUM -> ThreatScorer.ThreatSeverity.MEDIUM
            RiskLevel.LOW -> ThreatScorer.ThreatSeverity.LOW
            RiskLevel.SAFE -> ThreatScorer.ThreatSeverity.SAFE
        }
        val intentType = when (category) {
            AlertCategory.OTP_SCAM -> ThreatScorer.IntentType.OTP_THEFT
            AlertCategory.PHISHING_LINK -> ThreatScorer.IntentType.PHISHING
            AlertCategory.UPI_FRAUD -> ThreatScorer.IntentType.PAYMENT_FRAUD
            AlertCategory.FAKE_BANK_ALERT -> ThreatScorer.IntentType.IMPERSONATION
            AlertCategory.SOCIAL_ENGINEERING -> ThreatScorer.IntentType.URGENCY_SCAM
            AlertCategory.QR_SCAM -> ThreatScorer.IntentType.PAYMENT_FRAUD
            AlertCategory.GENERAL -> ThreatScorer.IntentType.GENERAL
        }
        return ThreatRecord(
            id = timestamp,
            timestamp = timestamp,
            score = riskScore / 100f,
            severity = severity,
            intentType = intentType,
            threats = listOf(title),
            sourceApp = source,
            explanation = description
        )
    }

    private fun updateAnalytics(records: List<ThreatRecord>) {
        val now = System.currentTimeMillis()
        val last24h = records.filter { now - it.timestamp < 24 * 60 * 60 * 1000 }
        val last7d = records.filter { now - it.timestamp < 7 * 24 * 60 * 60 * 1000 }

        _analytics.value = AnalyticsSummary(
            totalThreats = records.size,
            threatsLast24h = last24h.size,
            threatsLast7d = last7d.size,
            averageRiskScore = if (records.isNotEmpty()) records.map { it.score }.average().toFloat() else 0f,
            categoryBreakdown = records.groupBy { it.intentType.name }
                .mapValues { it.value.size },
            severityBreakdown = records.groupBy { it.severity.name }
                .mapValues { it.value.size },
            topSources = records.groupBy { it.sourceApp }
                .mapValues { it.value.size }
                .entries
                .sortedByDescending { it.value }
                .take(5)
                .associate { it.key to it.value },
            riskTrend = calculateRiskTrend(records),
            lastUpdated = now
        )
    }

    private fun calculateRiskTrend(records: List<ThreatRecord>): RiskTrend {
        if (records.size < 2) return RiskTrend.STABLE

        val now = System.currentTimeMillis()
        val recentAvg = records
            .filter { now - it.timestamp < 24 * 60 * 60 * 1000 }
            .map { it.score }
            .let { if (it.isNotEmpty()) it.average().toFloat() else 0f }

        val olderAvg = records
            .filter { now - it.timestamp in (24 * 60 * 60 * 1000)..(7 * 24 * 60 * 60 * 1000) }
            .map { it.score }
            .let { if (it.isNotEmpty()) it.average().toFloat() else 0f }

        return when {
            recentAvg > olderAvg + 0.1f -> RiskTrend.INCREASING
            recentAvg < olderAvg - 0.1f -> RiskTrend.DECREASING
            else -> RiskTrend.STABLE
        }
    }

    fun getRecentThreats(count: Int = 10): List<ThreatRecord> {
        return _threatHistory.value.takeLast(count).reversed()
    }

    fun clearHistory() {
        _threatHistory.value = emptyList()
        _analytics.value = AnalyticsSummary()
    }

    data class ThreatRecord(
        val id: Long,
        val timestamp: Long,
        val score: Float,
        val severity: ThreatScorer.ThreatSeverity,
        val intentType: ThreatScorer.IntentType,
        val threats: List<String>,
        val sourceApp: String,
        val explanation: String
    )

    data class AnalyticsSummary(
        val totalThreats: Int = 0,
        val threatsLast24h: Int = 0,
        val threatsLast7d: Int = 0,
        val averageRiskScore: Float = 0f,
        val categoryBreakdown: Map<String, Int> = emptyMap(),
        val severityBreakdown: Map<String, Int> = emptyMap(),
        val topSources: Map<String, Int> = emptyMap(),
        val riskTrend: RiskTrend = RiskTrend.STABLE,
        val lastUpdated: Long = 0
    )

    enum class RiskTrend {
        INCREASING, DECREASING, STABLE
    }
}

