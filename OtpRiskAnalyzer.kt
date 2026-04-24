package com.example.minorproject.threat

import java.util.regex.Pattern

object OtpRiskAnalyzer {

    // Matches 4–8 consecutive digits (standalone OTP codes)
    private val OTP_CODE_PATTERN: Pattern = Pattern.compile("""\b\d{4,8}\b""")

    private val LEGITIMATE_KEYWORDS = listOf(
        "do not share",
        "never share",
        "do not disclose",
        "never disclose",
        "hdfc",
        "sbi",
        "icici",
        "axis bank",
        "axis",
        "kotak",
        "paytm",
        "gpay",
        "google pay",
        "phonepe",
        "neft",
        "imps",
        "upi",
        "your otp is",
        "otp for",
        "one time password"
    )

    private val SUSPICIOUS_KEYWORDS = listOf(
        "share otp",
        "share your otp",
        "send otp",
        "provide otp",
        "enter otp",
        "verify",
        "verify your",
        "update kyc",
        "complete kyc",
        "kyc verification",
        "login urgently",
        "login immediately",
        "account will be blocked",
        "account suspended",
        "re-verify",
        "click here",
        "visit link"
    )

    private val URL_PATTERN: Pattern = Pattern.compile(
        """https?://[^\s]+|www\.[^\s]+""",
        Pattern.CASE_INSENSITIVE
    )

    /**
     * Returns:
     * - 0.0 if no OTP pattern detected
     * - 0.0 if OTP is in a legitimate bank context
     * - 1.0 if OTP is in a suspicious / phishing context
     * - 0.5 if ambiguous (OTP present but no strong context either way)
     */
    fun compute(text: String): Float {
        val lower = text.lowercase()

        val hasOtpWord = lower.contains("otp") || lower.contains("one time password")
        val hasOtpCode = OTP_CODE_PATTERN.matcher(text).find()

        if (!hasOtpWord && !hasOtpCode) return 0.0f

        // Check for legitimate context first
        val isLegitimate = LEGITIMATE_KEYWORDS.any { lower.contains(it) }
        val isSuspicious = SUSPICIOUS_KEYWORDS.any { lower.contains(it) }
        val hasLink = URL_PATTERN.matcher(text).find()

        return when {
            // Strong phishing signals
            isSuspicious -> 1.0f
            hasLink && hasOtpWord -> 1.0f

            // Legitimate bank OTP
            isLegitimate && !isSuspicious && !hasLink -> 0.0f

            // OTP present but ambiguous — mild elevation
            hasOtpWord || hasOtpCode -> 0.5f

            else -> 0.0f
        }
    }
}
