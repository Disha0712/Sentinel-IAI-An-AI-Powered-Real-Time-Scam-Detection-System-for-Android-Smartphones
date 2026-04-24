package com.example.minorproject.data.model

data class ChatMessage(
    val id: String = System.currentTimeMillis().toString(),
    val content: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val riskScore: Int? = null,
    val riskLevel: RiskLevel? = null,
    val category: String? = null
)

enum class RiskLevel(val label: String) {
    SAFE("Safe"),
    LOW("Low Risk"),
    MEDIUM("Medium Risk"),
    HIGH("High Risk"),
    DANGER("Danger")
}
