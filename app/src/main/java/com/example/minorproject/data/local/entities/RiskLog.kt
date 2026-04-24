package com.example.minorproject.data.local.entities

/**
 * RiskLog entity.
 * Lightweight log entry for risk score timeline charts and trend analysis.
 */
data class RiskLog(
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val riskScore: Float = 0f,
    val category: String = "GENERAL",
    val sourceApp: String = "",
    val analysisTimeMs: Long = 0 // How long the analysis took (for perf tracking)
)
