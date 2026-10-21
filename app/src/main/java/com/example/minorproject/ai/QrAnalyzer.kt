package com.example.minorproject.ai

import com.example.minorproject.data.model.RiskLevel

object QrAnalyzer {

    data class QrAnalysisResult(
        val decodedContent: String,
        val type: QrType,
        val riskScore: Int,
        val riskLevel: RiskLevel,
        val title: String,
        val description: String,
        val actionAdvice: String,
        val isCollectRequest: Boolean = false,
        val amount: String? = null,
        val payeeName: String? = null,
        val upiId: String? = null
    )

    enum class QrType {
        UPI_PAYMENT,
        UPI_COLLECT,
        URL,
        PHONE,
        EMAIL,
        TEXT,
        WIFI,
        UNKNOWN
    }

    fun analyzeQrContent(content: String): QrAnalysisResult {
        val trimmed = content.trim()

        return when {
            trimmed.startsWith("upi://pay") -> analyzeUpiQr(trimmed)
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> analyzeUrlQr(trimmed)
            trimmed.startsWith("tel:") -> analyzePhoneQr(trimmed)
            trimmed.startsWith("mailto:") -> analyzeEmailQr(trimmed)
            trimmed.startsWith("WIFI:") -> analyzeWifiQr(trimmed)
            else -> analyzeTextQr(trimmed)
        }
    }

    private fun analyzeUpiQr(content: String): QrAnalysisResult {
        val params = parseUpiParams(content)
        val payeeAddress = params["pa"] ?: "Unknown"
        val payeeName = params["pn"] ?: "Unknown"
        val amount = params["am"]
        val transactionType = params["tr"]
        val mode = params["mode"]
        val collect = params["cu"]

        // Check if it's a collect request (money DEDUCTED from you)
        val isCollect = content.contains("mode=01") ||
            content.contains("type=collect", ignoreCase = true) ||
            (amount != null && amount.toDoubleOrNull()?.let { it > 0 } == true)

        var riskScore = 10  // Base score for any UPI QR
        val riskIndicators = mutableListOf<String>()

        // High amount check
        val amountValue = amount?.toDoubleOrNull() ?: 0.0
        if (amountValue > 5000) {
            riskScore += 20
            riskIndicators.add("High amount: ₹$amount")
        }
        if (amountValue > 20000) {
            riskScore += 15
        }

        // Unknown payee check
        if (payeeName == "Unknown" || payeeName.length < 3) {
            riskScore += 15
            riskIndicators.add("Unverified payee name")
        }

        // Suspicious UPI ID patterns
        if (payeeAddress.contains("@ybl") || payeeAddress.contains("@ibl") ||
            payeeAddress.contains("@axl")) {
            // Common but less verified UPI handles
            riskScore += 5
        }

        if (isCollect) {
            riskScore += 25
            riskIndicators.add("This is a COLLECT REQUEST — money will be DEDUCTED from you!")
        }

        val clampedScore = riskScore.coerceIn(0, 100)
        val level = when {
            clampedScore >= 60 -> RiskLevel.DANGER
            clampedScore >= 40 -> RiskLevel.HIGH
            clampedScore >= 25 -> RiskLevel.MEDIUM
            clampedScore >= 15 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }

        val title = if (isCollect) "⚠\uFE0F Collect Request Detected!" else "💳 UPI Payment QR"
        val description = if (isCollect) {
            "This QR code is a COLLECT REQUEST. Scanning and approving will DEDUCT ₹${amount ?: "unknown"} from YOUR account to $payeeName ($payeeAddress). Be very careful!"
        } else {
            "Payment to $payeeName ($payeeAddress)${if (amount != null) " for ₹$amount" else ""}."
        }

        val advice = if (isCollect) {
            "🚫 STOP! You should never scan a QR to RECEIVE money. A QR collect request will take money FROM you. This is a common scam tactic."
        } else if (clampedScore > 30) {
            "⚠\uFE0F Verify the recipient before proceeding. Ensure you know $payeeName and the amount is correct."
        } else {
            "✅ Verify the payee details before completing the transaction."
        }

        return QrAnalysisResult(
            decodedContent = content,
            type = if (isCollect) QrType.UPI_COLLECT else QrType.UPI_PAYMENT,
            riskScore = clampedScore,
            riskLevel = level,
            title = title,
            description = description,
            actionAdvice = advice,
            isCollectRequest = isCollect,
            amount = amount,
            payeeName = payeeName,
            upiId = payeeAddress
        )
    }

    private fun analyzeUrlQr(content: String): QrAnalysisResult {
        val urlResult = UrlAnalyzer.analyzeUrl(content)
        val intel = if (com.example.minorproject.engine.NeuroHawkFlags.URL_INTELLIGENCE_ENABLED) {
            try {
                com.example.minorproject.engine.UrlIntelligenceEngine.analyzeText(content, listOf(content))
            } catch (_: Exception) { null }
        } else null

        val finalScore = if (intel != null) {
            maxOf(urlResult.riskScore, (intel.riskScore * 100).toInt())
        } else {
            urlResult.riskScore
        }

        val finalLevel = when {
            finalScore >= 60 -> RiskLevel.DANGER
            finalScore >= 40 -> RiskLevel.HIGH
            finalScore >= 25 -> RiskLevel.MEDIUM
            finalScore >= 15 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }

        val signals = (intel?.inferred ?: emptyList()) + (intel?.observed ?: emptyList())
        val advice = if (signals.isNotEmpty()) {
            signals.joinToString("; ")
        } else if (finalScore > 40) {
            "This link appears suspicious. Do not open it."
        } else {
            "Verify the URL before opening."
        }

        return QrAnalysisResult(
            decodedContent = content,
            type = QrType.URL,
            riskScore = finalScore,
            riskLevel = finalLevel,
            title = if (intel?.impersonationSuspected == true) "Fake Brand URL QR" else "URL QR Code",
            description = "This QR opens: ${urlResult.domain}\n$advice",
            actionAdvice = advice
        )
    }

    private fun analyzePhoneQr(content: String): QrAnalysisResult {
        val phone = content.removePrefix("tel:")
        return QrAnalysisResult(
            decodedContent = content,
            type = QrType.PHONE,
            riskScore = 15,
            riskLevel = RiskLevel.LOW,
            title = "📞 Phone Number QR",
            description = "This QR will dial: $phone",
            actionAdvice = "Verify the phone number before calling. Be cautious of unknown numbers."
        )
    }

    private fun analyzeEmailQr(content: String): QrAnalysisResult {
        val email = content.removePrefix("mailto:")
        return QrAnalysisResult(
            decodedContent = content,
            type = QrType.EMAIL,
            riskScore = 10,
            riskLevel = RiskLevel.LOW,
            title = "✉\uFE0F Email QR Code",
            description = "This QR opens email to: $email",
            actionAdvice = "Verify the email address before sending any information."
        )
    }

    private fun analyzeWifiQr(content: String): QrAnalysisResult {
        return QrAnalysisResult(
            decodedContent = content,
            type = QrType.WIFI,
            riskScore = 20,
            riskLevel = RiskLevel.LOW,
            title = "📶 WiFi QR Code",
            description = "This QR contains WiFi connection details.",
            actionAdvice = "Only connect to WiFi networks you trust. Public WiFi can be used for attacks."
        )
    }

    private fun analyzeTextQr(content: String): QrAnalysisResult {
        // Run scam detection on text content
        val scamResult = ScamDetectionEngine.analyze(content)
        return QrAnalysisResult(
            decodedContent = content,
            type = QrType.TEXT,
            riskScore = scamResult.riskScore,
            riskLevel = scamResult.riskLevel,
            title = "📝 Text QR Code",
            description = "QR contains text: ${content.take(100)}${if (content.length > 100) "..." else ""}",
            actionAdvice = scamResult.actionAdvice
        )
    }

    private fun parseUpiParams(upiString: String): Map<String, String> {
        val params = mutableMapOf<String, String>()
        try {
            val queryPart = upiString.substringAfter("?", "")
            queryPart.split("&").forEach { param ->
                val parts = param.split("=", limit = 2)
                if (parts.size == 2) {
                    params[parts[0].lowercase()] = java.net.URLDecoder.decode(parts[1], "UTF-8")
                }
            }
        } catch (_: Exception) {}
        return params
    }
}
