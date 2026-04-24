package com.example.minorproject.threat

import java.util.regex.Pattern

object BehavioralRiskEngine {

    private val CAPS_WORD_PATTERN: Pattern = Pattern.compile("""\b[A-Z]{5,}\b""")

    private val URGENCY_PHRASES = listOf(
        "urgent",
        "immediately",
        "act now",
        "act fast",
        "limited time",
        "final warning",
        "last chance",
        "account suspended",
        "account blocked",
        "verify now",
        "expires today",
        "expiring soon",
        "do not ignore",
        "respond immediately",
        "failure to respond",
        "within 24 hours",
        "within 48 hours"
    )

    // Unicode emoji range (basic + extended)
    private val EMOJI_PATTERN: Pattern = Pattern.compile(
        "[\uD83C-\uDBFF\uDC00-\uDFFF" +
        "\u2600-\u26FF\u2700-\u27BF" +
        "\u231A-\u231B\u23E9-\u23F3\u23F8-\u23FA" +
        "\u25AA-\u25AB\u25B6\u25C0\u25FB-\u25FE" +
        "\u2614-\u2615\u2648-\u2653\u267F\u2693" +
        "\u26A1\u26AA-\u26AB\u26BD-\u26BE\u26C4-\u26C5" +
        "\u26CE\u26D4\u26EA\u26F2-\u26F3\u26F5" +
        "\u26FA\u26FD\u2702\u2705\u2708-\u270D\u270F" +
        "\u2712\u2714\u2716\u271D\u2721\u2728\u2733-\u2734" +
        "\u2744\u2747\u274C\u274E\u2753-\u2755\u2757" +
        "\u2763-\u2764\u2795-\u2797\u27A1\u27B0\u27BF" +
        "\u2934-\u2935\u2B05-\u2B07\u2B1B-\u2B1C\u2B50\u2B55" +
        "\u3030\u303D\u3297\u3299]"
    )

    /**
     * Returns a behavioral risk score in [0.0, 1.0].
     * Pure text analysis — no network calls, deterministic.
     */
    fun compute(text: String): Float {
        var score = 0.0f
        val lower = text.lowercase()

        // ALL CAPS words longer than 5 characters
        val capsWords = CAPS_WORD_PATTERN.matcher(text).results().count().toInt()
        if (capsWords > 0) {
            score += 0.2f
        }

        // More than 3 exclamation marks
        val exclamationCount = text.count { it == '!' }
        if (exclamationCount > 3) {
            score += 0.2f
        }

        // Urgency keywords
        val hasUrgency = URGENCY_PHRASES.any { lower.contains(it) }
        if (hasUrgency) {
            score += 0.3f
        }

        // Excessive emoji usage (>5)
        val emojiCount = countEmojis(text)
        if (emojiCount > 5) {
            score += 0.2f
        }

        return score.coerceAtMost(1.0f)
    }

    private fun countEmojis(text: String): Int {
        var count = 0
        val matcher = EMOJI_PATTERN.matcher(text)
        while (matcher.find()) count++
        return count
    }
}
