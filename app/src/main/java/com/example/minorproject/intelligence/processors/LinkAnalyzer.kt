package com.example.minorproject.intelligence.processors

import android.util.Log
import java.net.URI
import kotlin.math.ln

/**
 * Link Analyzer
 * Extracts features from URLs and scores them for malicious intent.
 * Uses heuristic analysis including entropy, TLD, IP detection, etc.
 */
class LinkAnalyzer {

    companion object {
        private const val TAG = "LinkAnalyzer"

        private val SUSPICIOUS_TLDS = setOf(
            ".tk", ".ml", ".ga", ".cf", ".gq", ".xyz", ".top",
            ".buzz", ".club", ".work", ".info", ".biz", ".click"
        )

        private val TRUSTED_DOMAINS = setOf(
            "google.com", "facebook.com", "whatsapp.com", "instagram.com",
            "twitter.com", "microsoft.com", "apple.com", "amazon.com",
            "flipkart.com", "paytm.com", "phonepe.com", "razorpay.com",
            "npci.org.in", "sbi.co.in", "hdfcbank.com", "icicibank.com",
            "axisbank.com", "rbi.org.in", "gov.in"
        )

        // Known phishing patterns mimicking Indian banks/services
        private val PHISHING_PATTERNS = listOf(
            "sbi-update", "hdfc-verify", "kyc-update", "pan-link",
            "aadhar-link", "account-verify", "secure-banking",
            "payment-confirm", "refund-process", "claim-reward",
            "upi-verify", "gpay-update", "phonepe-kyc"
        )
    }

    fun analyzeUrl(url: String): LinkAnalysisResult {
        return try {
            val features = extractUrlFeatures(url)
            val score = calculateMaliciousScore(features)
            val threats = identifyThreats(features, url)

            LinkAnalysisResult(
                url = url,
                score = score,
                threats = threats,
                features = features,
                isSafe = score < 0.3f
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error analyzing URL: $url", e)
            LinkAnalysisResult(
                url = url,
                score = 0.5f,
                threats = listOf("Unable to fully analyze URL"),
                features = UrlFeatures(),
                isSafe = false
            )
        }
    }

    fun analyzeLinks(links: List<String>): LinkAnalysisResult {
        if (links.isEmpty()) {
            return LinkAnalysisResult(url = "", score = 0f, threats = emptyList(), features = UrlFeatures(), isSafe = true)
        }
        // Analyze all links and return the highest risk one
        return links.map { analyzeUrl(it) }.maxByOrNull { it.score }
            ?: LinkAnalysisResult(url = "", score = 0f, threats = emptyList(), features = UrlFeatures(), isSafe = true)
    }

    fun extractUrlFeatures(url: String): UrlFeatures {
        return try {
            val uri = URI(url)
            val host = uri.host ?: url

            UrlFeatures(
                length = url.length,
                numDots = url.count { it == '.' },
                numHyphens = url.count { it == '-' },
                numUnderscores = url.count { it == '_' },
                numSlashes = url.count { it == '/' },
                numDigits = url.count { it.isDigit() },
                hasIpAddress = Regex("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}").containsMatchIn(url),
                hasSuspiciousTld = SUSPICIOUS_TLDS.any { host.endsWith(it) },
                isTrustedDomain = TRUSTED_DOMAINS.any { host.endsWith(it) },
                hasPhishingPattern = PHISHING_PATTERNS.any { url.lowercase().contains(it) },
                entropy = calculateEntropy(host),
                subdomainCount = host.split(".").size - 2,
                hasHttps = url.startsWith("https://"),
                pathDepth = uri.path?.split("/")?.filter { it.isNotBlank() }?.size ?: 0,
                hasAtSymbol = url.contains("@"),
                hasShortenedUrl = isShortenedUrl(url)
            )
        } catch (e: Exception) {
            UrlFeatures()
        }
    }

    private fun calculateMaliciousScore(features: UrlFeatures): Float {
        var score = 0f

        if (features.isTrustedDomain) return 0.05f

        if (features.hasIpAddress) score += 0.25f
        if (features.hasSuspiciousTld) score += 0.2f
        if (features.hasPhishingPattern) score += 0.3f
        if (!features.hasHttps) score += 0.1f
        if (features.hasAtSymbol) score += 0.15f
        if (features.hasShortenedUrl) score += 0.1f
        if (features.length > 75) score += 0.1f
        if (features.numDots > 4) score += 0.1f
        if (features.numHyphens > 3) score += 0.1f
        if (features.entropy > 4.0f) score += 0.1f
        if (features.subdomainCount > 3) score += 0.15f
        if (features.numDigits > 10) score += 0.1f

        return score.coerceIn(0f, 1f)
    }

    private fun identifyThreats(features: UrlFeatures, url: String): List<String> {
        val threats = mutableListOf<String>()
        if (features.hasIpAddress) threats.add("URL uses IP address instead of domain name")
        if (features.hasSuspiciousTld) threats.add("Suspicious top-level domain")
        if (features.hasPhishingPattern) threats.add("URL contains known phishing patterns")
        if (!features.hasHttps) threats.add("Unsecured HTTP connection")
        if (features.hasAtSymbol) threats.add("URL contains @ symbol (potential redirect)")
        if (features.hasShortenedUrl) threats.add("Shortened URL hiding actual destination")
        if (features.subdomainCount > 3) threats.add("Excessive subdomains (obfuscation)")
        if (features.entropy > 4.0f) threats.add("High entropy domain (possibly random/generated)")
        return threats
    }

    private fun calculateEntropy(s: String): Float {
        if (s.isEmpty()) return 0f
        val freq = s.groupBy { it }.mapValues { it.value.size.toFloat() / s.length }
        return -freq.values.sumOf { p -> (p * ln(p.toDouble()) / ln(2.0)) }.toFloat()
    }

    private fun isShortenedUrl(url: String): Boolean {
        val shorteners = listOf("bit.ly", "tinyurl", "goo.gl", "t.co", "is.gd", "buff.ly", "ow.ly", "v.gd")
        return shorteners.any { url.lowercase().contains(it) }
    }

    data class UrlFeatures(
        val length: Int = 0,
        val numDots: Int = 0,
        val numHyphens: Int = 0,
        val numUnderscores: Int = 0,
        val numSlashes: Int = 0,
        val numDigits: Int = 0,
        val hasIpAddress: Boolean = false,
        val hasSuspiciousTld: Boolean = false,
        val isTrustedDomain: Boolean = false,
        val hasPhishingPattern: Boolean = false,
        val entropy: Float = 0f,
        val subdomainCount: Int = 0,
        val hasHttps: Boolean = true,
        val pathDepth: Int = 0,
        val hasAtSymbol: Boolean = false,
        val hasShortenedUrl: Boolean = false
    )

    data class LinkAnalysisResult(
        val url: String,
        val score: Float,
        val threats: List<String>,
        val features: UrlFeatures,
        val isSafe: Boolean
    )
}
