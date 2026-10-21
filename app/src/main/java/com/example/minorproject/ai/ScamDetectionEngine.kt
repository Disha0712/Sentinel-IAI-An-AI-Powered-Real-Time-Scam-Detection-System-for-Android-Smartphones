package com.example.minorproject.ai

import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.ScamAnalysis

object ScamDetectionEngine {

    private val otpPatterns = listOf(
        "send.*otp", "share.*otp", "otp.*share", "otp.*send",
        "share.*code", "send.*code", "verification.*code.*send",
        "tell.*otp", "give.*otp", "otp.*tell", "otp.*give",
        "send.*pin", "share.*pin", "mpin.*share", "share.*mpin",
        "send.*password", "share.*password",
        "enter.*otp", "provide.*otp", "forward.*otp"
    )

    private val phishingPatterns = listOf(
        "click.*link.*verify", "update.*kyc", "kyc.*expire",
        "account.*block", "account.*suspend", "account.*deactivat",
        "verify.*account.*immediately", "urgent.*action.*required",
        "click.*here.*now", "your.*account.*has.*been",
        "re-verify", "reactivate.*account", "confirm.*identity",
        "security.*alert.*click", "unusual.*activity.*detected",
        "verify.*within.*24", "bank.*block", "pan.*link",
        "aadhar.*link.*expired", "sim.*block", "debit.*card.*block"
    )

    private val socialEngineeringPatterns = listOf(
        "you.*won", "lottery", "prize.*money", "congratulat.*winner",
        "lucky.*draw", "claim.*reward", "gift.*card.*free",
        "government.*scheme.*money", "refund.*process",
        "cashback.*credit", "bonus.*credited", "free.*money",
        "offer.*expire.*today", "last.*chance", "act.*now.*or",
        "limited.*time.*offer", "selected.*for.*reward"
    )

    private val upiPatterns = listOf(
        "send.*money.*to.*receive", "collect.*request", "pay.*to.*get",
        "scan.*qr.*to.*receive", "payment.*collect", "upi.*request",
        "pay.*first.*then", "registration.*fee", "processing.*fee",
        "advance.*payment", "deposit.*required", "transfer.*fee"
    )

    private val fakeBankPatterns = listOf(
        "dear.*customer.*bank", "rbi.*guideline", "reserve.*bank",
        "credit.*card.*annual.*fee", "emi.*bounce", "loan.*approved",
        "interest.*rate.*low", "pre.*approved.*loan",
        "insurance.*claim", "investment.*guarantee.*return",
        "double.*your.*money", "fixed.*deposit.*highest",
        "mutual.*fund.*guarantee"
    )

    private val jobFraudPatterns = listOf(
        "work.*from.*home.*earn", "data.*entry.*job", "easy.*money",
        "earn.*daily", "part.*time.*job.*lakhs", "typing.*job",
        "online.*earning", "no.*investment.*earn",
        "registration.*fee.*job", "join.*whatsapp.*earn",
        "telegram.*earning", "crypto.*invest.*profit"
    )

    fun analyze(text: String): ScamAnalysis {
        val lowerText = text.lowercase().trim()

        // Check legitimacy phrases vs external requests (OTP Negation logic)
        val hasLegitimacyPhrase = listOf(
            "never share", "do not share", "don't share", "not to be shared",
            "bank never asks", "will never ask", "keep it confidential",
            "valid for", "valid 5 min", "valid 10 min"
        ).any { lowerText.contains(it) }

        val hasExternalRequest = listOf(
            "send to", "forward to", "share with", "our executive", "our team",
            "customer care", "support team", "agent", "call us", "reply with"
        ).any { lowerText.contains(it) }

        val rawOtpScore = calculatePatternScore(lowerText, otpPatterns, weight = 1.5f)
        val otpScore = if (hasLegitimacyPhrase && !hasExternalRequest) 0 else rawOtpScore
        val phishingScore = calculatePatternScore(lowerText, phishingPatterns, weight = 1.3f)
        val socialScore = calculatePatternScore(lowerText, socialEngineeringPatterns, weight = 1.2f)
        val upiScore = calculatePatternScore(lowerText, upiPatterns, weight = 1.4f)
        val bankScore = calculatePatternScore(lowerText, fakeBankPatterns, weight = 1.2f)
        val jobScore = calculatePatternScore(lowerText, jobFraudPatterns, weight = 1.1f)

        // Check for URLs
        val hasUrl = containsUrl(lowerText)
        val urlBonus = if (hasUrl) 15 else 0

        // Urgency bonus
        val urgencyBonus = calculateUrgencyScore(lowerText)

        // Find highest scoring category
        val scores = mapOf(
            AlertCategory.OTP_SCAM to otpScore,
            AlertCategory.PHISHING_LINK to phishingScore + urlBonus,
            AlertCategory.SOCIAL_ENGINEERING to socialScore,
            AlertCategory.UPI_FRAUD to upiScore,
            AlertCategory.FAKE_BANK_ALERT to bankScore,
            AlertCategory.GENERAL to jobScore
        )

        val topCategory = scores.maxByOrNull { it.value }!!
        val rawScore = (topCategory.value + urgencyBonus).coerceIn(0, 100)

        if (rawScore < 15) {
            return ScamAnalysis(
                riskScore = rawScore.coerceIn(2, 12),
                riskLevel = RiskLevel.SAFE,
                category = AlertCategory.GENERAL,
                title = "Safe Content",
                explanation = "No suspicious patterns detected in this message. It appears to be a normal conversation.",
                actionAdvice = "No action needed. This message looks safe.",
                indicators = listOf("No scam patterns found", "Normal conversation detected")
            )
        }

        return when (topCategory.key) {
            AlertCategory.OTP_SCAM -> buildOtpAnalysis(rawScore)
            AlertCategory.PHISHING_LINK -> buildPhishingAnalysis(rawScore, hasUrl)
            AlertCategory.SOCIAL_ENGINEERING -> buildSocialEngineeringAnalysis(rawScore)
            AlertCategory.UPI_FRAUD -> buildUpiAnalysis(rawScore)
            AlertCategory.FAKE_BANK_ALERT -> buildBankAlertAnalysis(rawScore)
            else -> buildGeneralAnalysis(rawScore)
        }
    }

    private fun calculatePatternScore(text: String, patterns: List<String>, weight: Float): Int {
        var matchCount = 0
        val matchedPatterns = mutableListOf<String>()
        for (pattern in patterns) {
            if (Regex(pattern).containsMatchIn(text)) {
                matchCount++
                matchedPatterns.add(pattern)
            }
        }
        return (matchCount * 25 * weight).toInt().coerceAtMost(95)
    }

    private fun calculateUrgencyScore(text: String): Int {
        val urgencyWords = listOf(
            "urgent", "immediately", "now", "hurry", "quick",
            "fast", "asap", "right away", "don't delay", "last chance",
            "time running out", "expire", "deadline", "within 24 hours"
        )
        val matches = urgencyWords.count { text.contains(it) }
        return (matches * 8).coerceAtMost(20)
    }

    private fun containsUrl(text: String): Boolean {
        return Regex("(https?://|www\\.|bit\\.ly|tinyurl|goo\\.gl|\\.[a-z]{2,4}/[a-z])").containsMatchIn(text)
    }

    private fun buildOtpAnalysis(score: Int): ScamAnalysis {
        val level = when {
            score >= 70 -> RiskLevel.DANGER
            score >= 45 -> RiskLevel.HIGH
            else -> RiskLevel.MEDIUM
        }
        return ScamAnalysis(
            riskScore = score,
            riskLevel = level,
            category = AlertCategory.OTP_SCAM,
            title = "⚠\uFE0F OTP Scam Detected",
            explanation = "This message is asking you to share your OTP, PIN, or verification code. Legitimate services NEVER ask for OTP via chat, call, or SMS. This is a classic OTP fraud technique used to take over your bank account or payment apps.",
            actionAdvice = "🚫 Do NOT share OTP. Block and report this contact immediately. If you've already shared, contact your bank's fraud helpline NOW.",
            indicators = listOf(
                "Requests OTP/PIN/verification code sharing",
                "Likely impersonating bank or service",
                "Social engineering tactic detected",
                "Urgency language used to pressure you"
            )
        )
    }

    private fun buildPhishingAnalysis(score: Int, hasUrl: Boolean): ScamAnalysis {
        val level = when {
            score >= 65 -> RiskLevel.DANGER
            score >= 40 -> RiskLevel.HIGH
            else -> RiskLevel.MEDIUM
        }
        return ScamAnalysis(
            riskScore = score,
            riskLevel = level,
            category = AlertCategory.PHISHING_LINK,
            title = "🔗 Phishing Link Detected",
            explanation = "This message contains a suspicious link that mimics a legitimate website. ${if (hasUrl) "The URL pattern suggests it's designed to steal your credentials or personal information." else "The message uses phishing techniques to trick you into clicking malicious links."}",
            actionAdvice = "🚫 Do NOT click the link. Do NOT enter any credentials. Report this message and block the sender.",
            indicators = buildList {
                add("Phishing language patterns detected")
                if (hasUrl) add("Contains suspicious URL")
                add("Designed to steal personal information")
                add("Mimics official communication")
            }
        )
    }

    private fun buildSocialEngineeringAnalysis(score: Int): ScamAnalysis {
        val level = when {
            score >= 60 -> RiskLevel.HIGH
            score >= 35 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
        return ScamAnalysis(
            riskScore = score,
            riskLevel = level,
            category = AlertCategory.SOCIAL_ENGINEERING,
            title = "🎭 Social Engineering Alert",
            explanation = "This message uses social engineering tactics like fake prizes, lotteries, or rewards to manipulate you. These scams typically ask for personal details or money to 'claim' a non-existent prize.",
            actionAdvice = "🚫 Ignore this message. No legitimate organization contacts people about winning prizes they never entered. Never pay money to receive a prize.",
            indicators = listOf(
                "Fake prize/lottery notification",
                "Social manipulation techniques",
                "Designed to extract personal info or money",
                "Too-good-to-be-true offer"
            )
        )
    }

    private fun buildUpiAnalysis(score: Int): ScamAnalysis {
        val level = when {
            score >= 65 -> RiskLevel.DANGER
            score >= 40 -> RiskLevel.HIGH
            else -> RiskLevel.MEDIUM
        }
        return ScamAnalysis(
            riskScore = score,
            riskLevel = level,
            category = AlertCategory.UPI_FRAUD,
            title = "💳 UPI Fraud Alert",
            explanation = "This message contains patterns associated with UPI payment fraud. Scammers often trick victims into making payments by disguising collect requests as payments, or asking for 'processing fees' to receive money.",
            actionAdvice = "🚫 Never pay money to receive money. Check your UPI app carefully — a collect request DEDUCTS money. Verify the recipient before any transaction.",
            indicators = listOf(
                "Request to pay to receive money",
                "Suspicious UPI transaction pattern",
                "Possible collect request disguised as payment",
                "Financial manipulation detected"
            )
        )
    }

    private fun buildBankAlertAnalysis(score: Int): ScamAnalysis {
        val level = when {
            score >= 60 -> RiskLevel.HIGH
            score >= 35 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
        return ScamAnalysis(
            riskScore = score,
            riskLevel = level,
            category = AlertCategory.FAKE_BANK_ALERT,
            title = "🏦 Fake Bank Alert",
            explanation = "This message impersonates a bank or financial institution. Real banks never send messages asking for personal details, PINs, or passwords via SMS, WhatsApp, or email.",
            actionAdvice = "🚫 Do not respond. Contact your bank directly through the official app or helpline number. Never click links in such messages.",
            indicators = listOf(
                "Impersonates bank/financial institution",
                "Fake official tone and language",
                "Designed to create panic",
                "Requests sensitive financial information"
            )
        )
    }

    private fun buildGeneralAnalysis(score: Int): ScamAnalysis {
        val level = when {
            score >= 50 -> RiskLevel.MEDIUM
            score >= 25 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }
        return ScamAnalysis(
            riskScore = score,
            riskLevel = level,
            category = AlertCategory.GENERAL,
            title = if (score >= 30) "⚠\uFE0F Suspicious Content" else "ℹ\uFE0F Low Risk",
            explanation = if (score >= 30) "Some suspicious patterns were detected in this message. While not definitively a scam, exercise caution." else "Minor risk indicators found. The content is likely safe but remain vigilant.",
            actionAdvice = if (score >= 30) "Verify the sender's identity. Do not share personal or financial information." else "No immediate action needed, but stay alert.",
            indicators = listOf(
                "Minor risk patterns detected",
                "Could be legitimate but exercise caution"
            )
        )
    }
}
