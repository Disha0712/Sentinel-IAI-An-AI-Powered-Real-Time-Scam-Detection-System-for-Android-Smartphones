package com.example.minorproject.ai

import com.example.minorproject.data.model.RiskIndicator
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.UrlScanResult
import java.net.URI

object UrlAnalyzer {

    private val suspiciousTlds = listOf(
        ".xyz", ".top", ".click", ".buzz", ".loan", ".win",
        ".gq", ".ml", ".tk", ".cf", ".ga", ".work", ".date",
        ".racing", ".review", ".stream", ".download", ".bid",
        ".trade", ".party", ".science", ".cricket"
    )

    private val bankNames = listOf(
        "sbi", "hdfc", "icici", "axis", "kotak", "pnb", "boi",
        "canara", "idbi", "rbi", "paytm", "phonepe", "gpay",
        "bharatpe", "mobikwik", "freecharge", "amazon", "flipkart"
    )

    private val homoglyphs = mapOf(
        'o' to listOf('0', 'ο', 'о'),
        'l' to listOf('1', 'I', 'ǀ'),
        'i' to listOf('1', 'l', 'ı'),
        'a' to listOf('α', 'а', '@'),
        'e' to listOf('е', 'ε', 'ë'),
        's' to listOf('5', 'ѕ'),
        'n' to listOf('п', 'ñ'),
        'g' to listOf('q', 'ɡ')
    )

    fun analyzeUrl(urlString: String): UrlScanResult {
        val cleanUrl = urlString.trim().let {
            if (!it.startsWith("http://") && !it.startsWith("https://")) "https://$it" else it
        }

        val indicators = mutableListOf<RiskIndicator>()
        var totalScore = 0

        val uri = try {
            URI(cleanUrl)
        } catch (e: Exception) {
            return UrlScanResult(
                url = urlString,
                domain = "Invalid URL",
                riskScore = 85,
                riskLevel = RiskLevel.HIGH,
                sslStatus = "Unknown",
                indicators = listOf(
                    RiskIndicator("Invalid URL", "Cannot parse this URL — likely malformed or malicious", RiskLevel.HIGH, 85)
                ),
                recommendation = "This URL is malformed and cannot be safely opened. Do not click."
            )
        }

        val domain = uri.host ?: "unknown"
        val path = uri.path ?: ""
        val sslStatus = if (cleanUrl.startsWith("https://")) "SSL Active ✓" else "No SSL ✗"

        // Check 1: SSL
        if (!cleanUrl.startsWith("https://")) {
            totalScore += 20
            indicators.add(RiskIndicator("No SSL/HTTPS", "Connection is not encrypted. Data can be intercepted.", RiskLevel.MEDIUM, 20))
        }

        // Check 2: Suspicious TLD
        val hasSuspiciousTld = suspiciousTlds.any { domain.endsWith(it) }
        if (hasSuspiciousTld) {
            totalScore += 25
            indicators.add(RiskIndicator("Suspicious Domain Extension", "Uses a high-risk TLD commonly associated with scam sites.", RiskLevel.HIGH, 25))
        }

        // Check 3: IP-based URL
        val isIpAddress = Regex("^\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$").matches(domain)
        if (isIpAddress) {
            totalScore += 30
            indicators.add(RiskIndicator("IP Address URL", "Uses IP address instead of domain name — common phishing technique.", RiskLevel.HIGH, 30))
        }

        // Check 4: Bank name mimicry
        val mimickedBank = bankNames.find { bankName ->
            domain.contains(bankName) && !isOfficialDomain(domain, bankName)
        }
        if (mimickedBank != null) {
            totalScore += 35
            indicators.add(RiskIndicator("Bank Name Mimicry", "Contains '$mimickedBank' in URL but is NOT the official domain. Likely phishing.", RiskLevel.DANGER, 35))
        }

        // Check 5: Excessive subdomains
        val subdomainCount = domain.count { it == '.' }
        if (subdomainCount > 3) {
            totalScore += 15
            indicators.add(RiskIndicator("Excessive Subdomains", "Has $subdomainCount levels of subdomains — a common obfuscation technique.", RiskLevel.MEDIUM, 15))
        }

        // Check 6: URL length
        if (cleanUrl.length > 100) {
            totalScore += 10
            indicators.add(RiskIndicator("Long URL", "Unusually long URL (${cleanUrl.length} characters) — may hide actual destination.", RiskLevel.LOW, 10))
        }

        // Check 7: Suspicious path keywords
        val suspiciousPathWords = listOf("login", "verify", "update", "secure", "account", "confirm", "bank", "signin")
        val pathMatches = suspiciousPathWords.filter { path.lowercase().contains(it) }
        if (pathMatches.isNotEmpty()) {
            totalScore += 15
            indicators.add(RiskIndicator("Suspicious Path", "URL path contains sensitive keywords: ${pathMatches.joinToString(", ")}", RiskLevel.MEDIUM, 15))
        }

        // Check 8: URL shortener
        val shorteners = listOf("bit.ly", "tinyurl.com", "goo.gl", "t.co", "ow.ly", "is.gd", "buff.ly", "short.link")
        if (shorteners.any { domain.contains(it) }) {
            totalScore += 20
            indicators.add(RiskIndicator("URL Shortener", "Uses a URL shortener — the actual destination is hidden.", RiskLevel.MEDIUM, 20))
        }

        // Check 9: Homograph attack detection
        val hasHomograph = checkHomographAttack(domain)
        if (hasHomograph) {
            totalScore += 30
            indicators.add(RiskIndicator("Homograph Attack", "Domain uses lookalike characters to mimic legitimate sites.", RiskLevel.DANGER, 30))
        }

        // If no indicators, it's safe
        if (indicators.isEmpty()) {
            indicators.add(RiskIndicator("No Issues Found", "URL appears legitimate with no suspicious indicators.", RiskLevel.SAFE, 0))
        }

        val clampedScore = totalScore.coerceIn(0, 100)
        val riskLevel = when {
            clampedScore >= 70 -> RiskLevel.DANGER
            clampedScore >= 50 -> RiskLevel.HIGH
            clampedScore >= 30 -> RiskLevel.MEDIUM
            clampedScore >= 15 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }

        val recommendation = when (riskLevel) {
            RiskLevel.DANGER -> "⛔ HIGH DANGER: Do NOT open this link. It shows strong indicators of phishing or fraud."
            RiskLevel.HIGH -> "🚫 HIGH RISK: This URL has multiple suspicious characteristics. Avoid clicking."
            RiskLevel.MEDIUM -> "⚠\uFE0F CAUTION: Some suspicious indicators found. Proceed with extreme care."
            RiskLevel.LOW -> "ℹ\uFE0F LOW RISK: Minor concerns detected. Verify the source before clicking."
            RiskLevel.SAFE -> "✅ SAFE: This URL appears legitimate. No suspicious indicators found."
        }

        return UrlScanResult(
            url = cleanUrl,
            domain = domain,
            riskScore = clampedScore,
            riskLevel = riskLevel,
            sslStatus = sslStatus,
            indicators = indicators,
            recommendation = recommendation
        )
    }

    private fun isOfficialDomain(domain: String, bankName: String): Boolean {
        val officialDomains = mapOf(
            "sbi" to listOf("sbi.co.in", "onlinesbi.com", "onlinesbi.sbi"),
            "hdfc" to listOf("hdfcbank.com", "hdfcergo.com"),
            "icici" to listOf("icicibank.com", "icicidirect.com"),
            "axis" to listOf("axisbank.com", "axisdirect.in"),
            "kotak" to listOf("kotak.com", "kotakbank.com"),
            "paytm" to listOf("paytm.com", "paytmbank.com"),
            "phonepe" to listOf("phonepe.com"),
            "gpay" to listOf("pay.google.com"),
            "amazon" to listOf("amazon.in", "amazon.com"),
            "flipkart" to listOf("flipkart.com")
        )
        return officialDomains[bankName]?.any { domain.endsWith(it) } == true
    }

    private fun checkHomographAttack(domain: String): Boolean {
        for ((original, lookalikes) in homoglyphs) {
            for (lookalike in lookalikes) {
                if (domain.contains(lookalike)) return true
            }
        }
        return false
    }
}
