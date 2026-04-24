package com.example.minorproject.data.local.entities

/**
 * ThreatEvent entity for Room database.
 * Records each detected threat for persistence and analytics.
 */
data class ThreatEvent(
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val riskScore: Float = 0f,
    val severity: String = "SAFE",
    val intentType: String = "GENERAL",
    val sourceApp: String = "",
    val explanation: String = "",
    val actionAdvice: String = "",
    val threats: String = "", // JSON-serialized list
    val textCategory: String = "",
    val wasReported: Boolean = false,
    val userFeedback: String? = null // "correct", "false_positive", null
)
