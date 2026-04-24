package com.example.minorproject.data.model

data class Alert(
    val id: String = System.currentTimeMillis().toString(),
    val title: String,
    val description: String,
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val source: String,
    val sourceIcon: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val category: AlertCategory = AlertCategory.GENERAL
)

enum class AlertCategory {
    OTP_SCAM,
    PHISHING_LINK,
    UPI_FRAUD,
    SOCIAL_ENGINEERING,
    QR_SCAM,
    FAKE_BANK_ALERT,
    GENERAL
}
