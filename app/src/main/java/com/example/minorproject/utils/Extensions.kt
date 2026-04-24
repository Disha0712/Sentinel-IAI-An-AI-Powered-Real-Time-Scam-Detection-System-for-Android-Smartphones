package com.example.minorproject.utils

/**
 * SentinelX Extension functions and utilities.
 */

/**
 * Truncate a string to a given length and add ellipsis.
 */
fun String.truncate(maxLength: Int): String {
    return if (this.length > maxLength) this.take(maxLength) + "..." else this
}

/**
 * Format a risk score (0-1) to a percentage string.
 */
fun Float.toPercentageString(): String {
    return "${(this * 100).toInt()}%"
}

/**
 * Format a risk score (0-100) to a label.
 */
fun Int.toRiskLabel(): String {
    return when {
        this >= 70 -> "HIGH RISK"
        this >= 40 -> "CAUTION"
        this >= 15 -> "LOW RISK"
        else -> "SAFE"
    }
}

/**
 * Format a timestamp to a relative time string.
 */
fun Long.toRelativeTime(): String {
    val diff = System.currentTimeMillis() - this
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        diff < 86_400_000 -> "${diff / 3_600_000}h ago"
        diff < 604_800_000 -> "${diff / 86_400_000}d ago"
        else -> "${diff / 604_800_000}w ago"
    }
}

/**
 * Mask a phone number for privacy (e.g. "9876543210" -> "98***43210").
 */
fun String.maskPhoneNumber(): String {
    return if (this.length >= 10) {
        this.take(2) + "***" + this.takeLast(5)
    } else this
}

/**
 * Check if a string looks like a URL.
 */
fun String.isLikelyUrl(): Boolean {
    return this.startsWith("http://") ||
            this.startsWith("https://") ||
            this.startsWith("www.") ||
            Regex("\\.[a-z]{2,4}/").containsMatchIn(this.lowercase())
}

/**
 * Check if a string looks like a UPI ID.
 */
fun String.isLikelyUpiId(): Boolean {
    return Regex("[a-zA-Z0-9.]+@[a-zA-Z]+").matches(this)
}
