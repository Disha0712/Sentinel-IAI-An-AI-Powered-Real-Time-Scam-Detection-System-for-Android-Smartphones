package com.example.minorproject.data.model

data class UrlScanResult(
    val url: String,
    val domain: String,
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val sslStatus: String,
    val indicators: List<RiskIndicator>,
    val recommendation: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class RiskIndicator(
    val name: String,
    val description: String,
    val severity: RiskLevel,
    val score: Int
)
