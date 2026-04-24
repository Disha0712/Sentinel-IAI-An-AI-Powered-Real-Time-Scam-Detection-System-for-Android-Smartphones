package com.example.minorproject.data.model

data class ScamAnalysis(
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val category: AlertCategory,
    val title: String,
    val explanation: String,
    val actionAdvice: String,
    val indicators: List<String>
)
