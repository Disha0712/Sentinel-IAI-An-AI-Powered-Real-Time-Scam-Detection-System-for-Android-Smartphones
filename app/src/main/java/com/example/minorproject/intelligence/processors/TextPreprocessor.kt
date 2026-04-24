package com.example.minorproject.intelligence.processors

/**
 * Text Preprocessor
 * Tokenizes, normalizes, and prepares text for AI analysis.
 * Extracts semantic features for the fraud detection pipeline.
 */
class TextPreprocessor {

    /**
     * Preprocess text for analysis — normalize and extract features.
     */
    fun preprocess(text: String): ProcessedText {
        val normalized = normalize(text)
        val tokens = tokenize(normalized)
        val features = extractFeatures(normalized, tokens)
        return ProcessedText(
            original = text,
            normalized = normalized,
            tokens = tokens,
            features = features
        )
    }

    private fun normalize(text: String): String {
        return text
            .lowercase()
            .replace(Regex("[\\s]+"), " ")
            .replace(Regex("[^a-z0-9₹@./:\\-_ ]"), "")
            .trim()
    }

    private fun tokenize(text: String): List<String> {
        return text.split(Regex("[\\s,;.!?]+"))
            .filter { it.isNotBlank() && it.length > 1 }
    }

    fun extractFeatures(text: String, tokens: List<String>): TextFeatures {
        val lowerText = text.lowercase()
        return TextFeatures(
            wordCount = tokens.size,
            hasUrl = containsUrl(lowerText),
            hasPhoneNumber = containsPhoneNumber(lowerText),
            hasUpiId = containsUpiId(lowerText),
            hasAmount = containsAmount(lowerText),
            urgencyScore = calculateUrgencyScore(lowerText),
            hasOtpMention = lowerText.contains("otp") || lowerText.contains("pin") || lowerText.contains("cvv"),
            hasVerifyRequest = lowerText.contains("verify") || lowerText.contains("confirm") || lowerText.contains("update"),
            hasBankMention = containsBankMention(lowerText),
            hasPaymentMention = lowerText.contains("pay") || lowerText.contains("₹") || lowerText.contains("rupee"),
            hasRewardClaim = lowerText.contains("won") || lowerText.contains("prize") || lowerText.contains("reward") || lowerText.contains("lottery")
        )
    }

    private fun containsUrl(text: String): Boolean {
        return Regex("(https?://|www\\.|bit\\.ly|tinyurl|goo\\.gl|\\.[a-z]{2,4}/[a-z])").containsMatchIn(text)
    }

    private fun containsPhoneNumber(text: String): Boolean {
        return Regex("(\\+91|0)?[6-9]\\d{9}").containsMatchIn(text)
    }

    private fun containsUpiId(text: String): Boolean {
        return Regex("[a-zA-Z0-9.]+@[a-zA-Z]+").containsMatchIn(text)
    }

    private fun containsAmount(text: String): Boolean {
        return Regex("₹\\s?[\\d,]+|rs\\.?\\s?[\\d,]+|inr\\s?[\\d,]+").containsMatchIn(text)
    }

    private fun calculateUrgencyScore(text: String): Float {
        val urgencyWords = listOf(
            "urgent", "immediately", "now", "hurry", "quick",
            "fast", "asap", "right away", "don't delay", "last chance",
            "time running out", "expire", "deadline", "within 24 hours",
            "act now", "limited time", "today only"
        )
        val matches = urgencyWords.count { text.contains(it) }
        return (matches.toFloat() / urgencyWords.size).coerceAtMost(1f)
    }

    private fun containsBankMention(text: String): Boolean {
        val banks = listOf("sbi", "hdfc", "icici", "axis", "pnb", "kotak", "idbi", "rbi", "bank of", "canara", "bob")
        return banks.any { text.contains(it) }
    }

    data class ProcessedText(
        val original: String,
        val normalized: String,
        val tokens: List<String>,
        val features: TextFeatures
    )

    data class TextFeatures(
        val wordCount: Int,
        val hasUrl: Boolean,
        val hasPhoneNumber: Boolean,
        val hasUpiId: Boolean,
        val hasAmount: Boolean,
        val urgencyScore: Float,
        val hasOtpMention: Boolean,
        val hasVerifyRequest: Boolean,
        val hasBankMention: Boolean,
        val hasPaymentMention: Boolean,
        val hasRewardClaim: Boolean
    )
}
