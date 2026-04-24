package com.example.minorproject.intelligence.processors

import android.util.Log

/**
 * UPI QR Analyzer
 * Analyzes UPI payment contexts and QR code content for fraud patterns.
 * Detects collect-request scams, fake merchant IDs, and suspicious amounts.
 */
class UPIQRAnalyzer {

    companion object {
        private const val TAG = "UPIQRAnalyzer"

        private val SUSPICIOUS_VPA_PATTERNS = listOf(
            ".*\\d{10,}.*", // Long number strings
            ".*refund.*", ".*cashback.*", ".*prize.*",
            ".*lottery.*", ".*winning.*", ".*claim.*"
        )

        private val TRUSTED_VPA_SUFFIXES = listOf(
            "@ybl", "@paytm", "@oksbi", "@okaxis", "@okicici",
            "@okhdfcbank", "@axl", "@ibl", "@upi"
        )
    }

    fun analyzeUpiContent(content: String): UpiAnalysisResult {
        return try {
            if (content.startsWith("upi://")) {
                analyzeUpiUri(content)
            } else {
                analyzeGenericPaymentText(content)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error analyzing UPI content", e)
            UpiAnalysisResult(score = 0f, threats = emptyList(), paymentType = PaymentType.UNKNOWN)
        }
    }

    private fun analyzeUpiUri(upiUri: String): UpiAnalysisResult {
        val params = try {
            upiUri.substringAfter("?")
                .split("&")
                .filter { it.contains("=") }
                .associate { param ->
                    val parts = param.split("=", limit = 2)
                    parts[0] to (parts.getOrNull(1) ?: "")
                }
        } catch (e: Exception) {
            emptyMap()
        }

        val vpa = params["pa"] ?: ""
        val amount = params["am"]?.toDoubleOrNull()
        val merchant = params["pn"] ?: ""
        val note = params["tn"] ?: ""
        val mode = params["mode"] ?: ""

        val threats = mutableListOf<String>()
        var score = 0f

        // Check for collect request (most common scam)
        if (mode.equals("02", ignoreCase = true)) {
            score += 0.3f
            threats.add("This is a COLLECT REQUEST — money will be DEDUCTED from your account")
        }

        // Check VPA for suspicious patterns
        SUSPICIOUS_VPA_PATTERNS.forEach { pattern ->
            if (Regex(pattern, RegexOption.IGNORE_CASE).matches(vpa)) {
                score += 0.2f
                threats.add("Suspicious VPA pattern detected")
            }
        }

        // Check if VPA lacks trusted suffix
        val hasTrustedSuffix = TRUSTED_VPA_SUFFIXES.any { vpa.endsWith(it) }
        if (!hasTrustedSuffix && vpa.isNotBlank()) {
            score += 0.1f
            threats.add("VPA does not use a recognized payment provider")
        }

        // Check for unusually high amounts
        amount?.let {
            if (it > 10000) {
                score += 0.15f
                threats.add("High transaction amount: ₹${it.toInt()}")
            }
            if (it > 50000) {
                score += 0.15f
                threats.add("Very high amount — verify recipient carefully")
            }
        }

        // Check transaction note for scam indicators
        val lowerNote = note.lowercase()
        if (lowerNote.contains("refund") || lowerNote.contains("cashback") || lowerNote.contains("prize")) {
            score += 0.2f
            threats.add("Transaction note contains scam keywords")
        }

        val paymentType = if (params.containsKey("am")) PaymentType.SEND else PaymentType.RECEIVE

        return UpiAnalysisResult(
            score = score.coerceIn(0f, 1f),
            threats = threats,
            paymentType = paymentType,
            vpa = vpa,
            amount = amount,
            merchant = merchant,
            transactionNote = note
        )
    }

    private fun analyzeGenericPaymentText(text: String): UpiAnalysisResult {
        val lowerText = text.lowercase()
        val threats = mutableListOf<String>()
        var score = 0f

        if (lowerText.contains("collect request") || lowerText.contains("payment collect")) {
            score += 0.3f
            threats.add("Possible collect request scam")
        }
        if (lowerText.contains("pay to receive") || lowerText.contains("send money to get")) {
            score += 0.4f
            threats.add("Pay-to-receive scam pattern detected")
        }
        if (lowerText.contains("processing fee") || lowerText.contains("registration fee")) {
            score += 0.25f
            threats.add("Suspicious fee request detected")
        }
        if (lowerText.contains("scan qr") && lowerText.contains("receive")) {
            score += 0.35f
            threats.add("QR code scam — scanning QR to 'receive' money is always a scam")
        }

        return UpiAnalysisResult(
            score = score.coerceIn(0f, 1f),
            threats = threats,
            paymentType = PaymentType.UNKNOWN
        )
    }

    data class UpiAnalysisResult(
        val score: Float,
        val threats: List<String>,
        val paymentType: PaymentType,
        val vpa: String = "",
        val amount: Double? = null,
        val merchant: String = "",
        val transactionNote: String = ""
    )

    enum class PaymentType {
        SEND, RECEIVE, UNKNOWN
    }
}
