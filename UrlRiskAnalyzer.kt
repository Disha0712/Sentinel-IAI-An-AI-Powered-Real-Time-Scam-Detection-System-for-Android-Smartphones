package com.example.minorproject.threat

import java.util.regex.Pattern

object UrlRiskAnalyzer {

    private val URL_PATTERN: Pattern = Pattern.compile(
        """(https?://[^\s<>"']+|www\.[^\s<>"']+)""",
        Pattern.CASE_INSENSITIVE
    )

    private val SHORTENED_DOMAINS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "shorturl.at",
        "ow.ly", "buff.ly", "is.gd", "rebrand.ly", "tiny.cc"
    )

    private val SUSPICIOUS_TLDS = setOf(
        ".xyz", ".top", ".ru", ".click", ".work", ".zip",
        ".tk", ".ml", ".ga", ".cf", ".gq", ".pw"
    )

    // Matches bare IPv4 addresses in the host portion
    private val IP_PATTERN: Pattern = Pattern.compile(
        """https?://(\d{1,3}\.){3}\d{1,3}""",
        Pattern.CASE_INSENSITIVE
    )

    private val DIGIT_PATTERN: Pattern = Pattern.compile("""\d""")

    /**
     * Returns a risk score in [0.0, 1.0] based purely on structural URL signals.
     * No network calls. Deterministic.
     */
    fun compute(text: String): Float {
        val urls = extractUrls(text)
        if (urls.isEmpty()) return 0.0f

        // Score the highest-risk URL found in the text
        return urls.maxOf { scoreUrl(it) }
    }

    private fun extractUrls(text: String): List<String> {
        val matcher = URL_PATTERN.matcher(text)
        val results = mutableListOf<String>()
        while (matcher.find()) {
            results.add(matcher.group())
        }
        return results
    }

    private fun scoreUrl(url: String): Float {
        var score = 0.0f
        val lower = url.lowercase()

        // Has http/https scheme
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            score += 0.1f
        }

        // IP-based URL
        if (IP_PATTERN.matcher(url).find()) {
            score += 0.5f
        }

        // Extract host for domain-level checks
        val host = extractHost(lower)

        // Shortened domain
        if (SHORTENED_DOMAINS.any { host == it || host.endsWith(".$it") }) {
            score += 0.4f
        }

        // Suspicious TLD
        if (SUSPICIOUS_TLDS.any { lower.contains(it) }) {
            score += 0.3f
        }

        // Domain contains more than 4 digits
        val digitCount = DIGIT_PATTERN.matcher(host).results().count().toInt()
        if (digitCount > 4) {
            score += 0.2f
        }

        // Long path (potential obfuscation)
        val path = extractPath(lower)
        if (path.length > 30) {
            score += 0.2f
        }

        return score.coerceAtMost(1.0f)
    }

    private fun extractHost(url: String): String {
        return try {
            val withoutScheme = url.removePrefix("https://").removePrefix("http://")
            withoutScheme.split("/").firstOrNull()?.split("?")?.firstOrNull() ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun extractPath(url: String): String {
        return try {
            val withoutScheme = url.removePrefix("https://").removePrefix("http://")
            val slashIndex = withoutScheme.indexOf('/')
            if (slashIndex >= 0) withoutScheme.substring(slashIndex) else ""
        } catch (e: Exception) {
            ""
        }
    }
}
