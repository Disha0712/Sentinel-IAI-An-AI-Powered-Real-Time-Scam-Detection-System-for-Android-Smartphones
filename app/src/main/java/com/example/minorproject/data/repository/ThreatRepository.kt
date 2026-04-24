package com.example.minorproject.data.repository

import com.example.minorproject.analytics.FraudInsightAnalyticsConsole
import com.example.minorproject.data.local.entities.ThreatEvent
import com.example.minorproject.intelligence.AIRiskIntelligenceSystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Threat Repository
 * In-memory threat storage + analytics integration.
 * (When Room is added, this will wrap DAO operations.)
 */
class ThreatRepository {

    private val _threats = MutableStateFlow<List<ThreatEvent>>(emptyList())
    val threats: StateFlow<List<ThreatEvent>> = _threats.asStateFlow()

    private val analyticsConsole = FraudInsightAnalyticsConsole()

    fun saveThreat(assessment: AIRiskIntelligenceSystem.RiskAssessment): ThreatEvent {
        val event = ThreatEvent(
            id = System.currentTimeMillis(),
            timestamp = assessment.timestamp,
            riskScore = assessment.score,
            severity = assessment.severity.name,
            intentType = assessment.intentType.name,
            sourceApp = assessment.sourceApp,
            explanation = assessment.explanation,
            actionAdvice = assessment.actionAdvice,
            threats = assessment.threats.joinToString("|"),
            textCategory = assessment.textCategory
        )

        _threats.value = (_threats.value + event).takeLast(500)
        analyticsConsole.recordThreat(assessment)
        return event
    }

    fun getRecentThreats(count: Int = 20): List<ThreatEvent> {
        return _threats.value.takeLast(count).reversed()
    }

    fun getThreatsAboveScore(minScore: Float): List<ThreatEvent> {
        return _threats.value.filter { it.riskScore >= minScore }
    }

    fun getThreatById(id: Long): ThreatEvent? {
        return _threats.value.find { it.id == id }
    }

    fun updateFeedback(id: Long, feedback: String) {
        _threats.value = _threats.value.map {
            if (it.id == id) it.copy(userFeedback = feedback) else it
        }
    }

    fun markAsReported(id: Long) {
        _threats.value = _threats.value.map {
            if (it.id == id) it.copy(wasReported = true) else it
        }
    }

    fun getAnalytics(): FraudInsightAnalyticsConsole = analyticsConsole

    fun clearAll() {
        _threats.value = emptyList()
        analyticsConsole.clearHistory()
    }
}
