package com.example.minorproject.detectors

import android.content.Context
import com.example.minorproject.ai.AIModelManager
import com.example.minorproject.ai.SelfLearningManager
import com.example.minorproject.security.BlockchainSecurityManager
import com.example.minorproject.security.CommunityThreatDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * LINK SAFETY DETECTOR WITH BLOCKCHAIN + AI VERIFICATION
 *
 * Detects:
 * - Phishing links (blockchain verified, community verified, AI predicted)
 * - Typosquatting (paypa1.com vs paypal.com)
 * - Suspicious domains (.tk, .ml, etc.)
 * - HTTP on sensitive pages
 */
class LinkSafetyDetector(
    private val context: Context,
    private val blockchain: BlockchainSecurityManager,
    private val aiManager: AIModelManager? = null,
    private val selfLearning: SelfLearningManager? = null
) {

    // Trusted domains (always safe)
    private val trustedDomains = setOf(
        "google.com", "amazon.com", "amazon.in", "microsoft.com", "apple.com",
        "facebook.com", "instagram.com", "twitter.com", "linkedin.com",
        "paytm.com", "phonepe.com", "bharatpe.com", "razorpay.com",
        "hdfc.com", "sbi.co.in", "icicibank.com", "axisbank.com",
        "flipkart.com", "myntra.com", "swiggy.com", "zomato.com",
        "netflix.com", "spotify.com", "youtube.com", "github.com",
        "stackoverflow.com", "wikipedia.org"
    )

    // Suspicious TLDs (high risk)
    private val suspiciousTLDs = setOf(
        ".tk", ".ml", ".ga", ".cf", ".gq",
        ".xyz", ".top", ".work", ".click", ".link",
        ".download", ".stream", ".racing", ".bid"
    )

    // Shortened URL services (often used to hide malicious destinations)
    private val shortenedUrlDomains = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly",
        "is.gd", "buff.ly", "cutt.ly", "rb.gy", "shorturl.at",
        "tiny.cc", "lnkd.in", "surl.li"
    )

    // Bank/financial keywords that scammers mimic in domains
    private val bankKeywords = listOf(
        "hdfc", "sbi", "icici", "axis", "kotak", "pnb", "bob",
        "paytm", "phonepe", "gpay", "bharatpe", "razorpay",
        "paypal", "stripe", "banking", "netbanking", "ibanking"
    )

    /** Analyze link for safety */
    suspend fun analyzeLink(url: String): LinkThreatAssessment = withContext(Dispatchers.Default) {
        val contentHash = blockchain.sha256(url)

        // LAYER 1: BLOCKCHAIN CHECK
        if (blockchain.isThreatKnown(contentHash)) {
            return@withContext LinkThreatAssessment(
                isThreat = true,
                confidence = 1.0f,
                threatLevel = ThreatLevel.CRITICAL,
                reason = "🔐 BLOCKCHAIN VERIFIED PHISHING\n\nThis link is confirmed dangerous!",
                url = url,
                domain = "",
                isBlockchainVerified = true
            )
        }

        // LAYER 2: COMMUNITY CHECK
        val community = CommunityThreatDatabase.checkThreat(contentHash)
        if (community != null && community.reportCount >= 3) {
            return@withContext LinkThreatAssessment(
                isThreat = true,
                confidence = 0.98f,
                threatLevel = ThreatLevel.CRITICAL,
                reason = "🚨 COMMUNITY VERIFIED PHISHING\n\n" +
                        "${community.reportCount} users flagged this link as dangerous!",
                url = url,
                domain = "",
                isBlockchainVerified = true,
                communityReports = community.reportCount
            )
        }

        // LAYER 3: AI MODEL PREDICTION
        val aiScore = aiManager?.predictURL(url) ?: -1f

        // LAYER 4: RULE-BASED ANALYSIS
        try {
            val parsedUrl = URL(url.trim())
            val domain = parsedUrl.host.lowercase()

            // Check if trusted
            if (isTrustedDomain(domain)) {
                return@withContext LinkThreatAssessment(
                    isThreat = false,
                    confidence = 0.99f,
                    threatLevel = ThreatLevel.SAFE,
                    reason = "✅ VERIFIED SAFE\n\nThis is a legitimate website from a trusted company.",
                    url = url,
                    domain = domain
                )
            }

            val hasSuspiciousTLD = suspiciousTLDs.any { domain.endsWith(it) }
            val isTyposquatting = checkTyposquatting(domain)
            val isHTTPS = url.startsWith("https://", ignoreCase = true)
            val isIPAddress = isIPBasedUrl(domain)
            val isShortenedUrl = isShortenedUrl(domain)
            val hasHomograph = hasHomographChars(domain)
            val isBankMimicry = isBankDomainMimicry(domain)

            // Calculate rule score
            val ruleScore = calculateRuleScore(
                hasSuspiciousTLD, isTyposquatting, isHTTPS,
                isIPAddress, isShortenedUrl, hasHomograph, isBankMimicry
            )

            // Combine AI + rule score
            val finalScore = selfLearning?.getCombinedScore(ruleScore, aiScore, "url")
                ?: if (aiScore >= 0) (ruleScore * 0.4f + aiScore * 0.6f) else ruleScore

            val assessment = when {
                isTyposquatting -> {
                    blockchain.logThreat("PHISHING_TYPOSQUATTING", contentHash, 0.99f)
                    LinkThreatAssessment(
                        true, maxOf(finalScore, 0.99f), ThreatLevel.CRITICAL,
                        "\uD83D\uDEA8 DANGER: FAKE WEBSITE\n\n" +
                                "This website is pretending to be a legitimate company!\n\n" +
                                "This is called 'typosquatting' - a common phishing tactic." +
                                aiConfidenceTag(aiScore),
                        url, domain,
                        redFlags = listOf("Domain mimics trusted website"),
                        recommendations = listOf(
                            "DO NOT click this link",
                            "DO NOT enter any information",
                            "Report as phishing"
                        )
                    )
                }

                hasHomograph -> {
                    blockchain.logThreat("PHISHING_HOMOGRAPH", contentHash, 0.97f)
                    LinkThreatAssessment(
                        true, maxOf(finalScore, 0.97f), ThreatLevel.CRITICAL,
                        "\uD83D\uDEA8 HOMOGRAPH ATTACK DETECTED\n\n" +
                                "This domain uses lookalike characters (e.g., Cyrillic 'а' instead of Latin 'a') " +
                                "to impersonate a legitimate website!" +
                                aiConfidenceTag(aiScore),
                        url, domain,
                        redFlags = listOf("Confusable/Cyrillic characters in domain"),
                        recommendations = listOf(
                            "DO NOT click — this is a known phishing tactic",
                            "Type the URL manually in your browser",
                            "Report as phishing"
                        )
                    )
                }

                isBankMimicry -> {
                    blockchain.logThreat("PHISHING_BANK_MIMICRY", contentHash, 0.95f)
                    LinkThreatAssessment(
                        true, maxOf(finalScore, 0.95f), ThreatLevel.CRITICAL,
                        "\uD83D\uDEA8 FAKE BANKING WEBSITE\n\n" +
                                "This domain mimics a bank/financial service but is NOT the official website!\n\n" +
                                "Scammers create fake banking pages to steal your credentials." +
                                aiConfidenceTag(aiScore),
                        url, domain,
                        redFlags = listOf("Mimics bank/financial domain"),
                        recommendations = listOf(
                            "DO NOT enter login credentials",
                            "Use official banking app instead",
                            "Report to your bank"
                        )
                    )
                }

                isIPAddress -> {
                    blockchain.logThreat("PHISHING_IP_URL", contentHash, 0.90f)
                    LinkThreatAssessment(
                        true, maxOf(finalScore, 0.90f), ThreatLevel.HIGH,
                        "\u26A0\uFE0F IP ADDRESS URL\n\n" +
                                "This link uses a raw IP address instead of a domain name.\n" +
                                "Legitimate websites almost never do this — this is a phishing red flag." +
                                aiConfidenceTag(aiScore),
                        url, domain,
                        redFlags = listOf("Uses IP address instead of domain"),
                        recommendations = listOf(
                            "Avoid clicking",
                            "Verify the source independently",
                            "Use the official website or app"
                        )
                    )
                }

                isShortenedUrl -> {
                    LinkThreatAssessment(
                        true, maxOf(finalScore, 0.70f), ThreatLevel.HIGH,
                        "\u26A0\uFE0F SHORTENED URL\n\n" +
                                "This link uses a URL shortener which hides the real destination.\n" +
                                "Scammers commonly use shortened URLs to disguise malicious links." +
                                aiConfidenceTag(aiScore),
                        url, domain,
                        redFlags = listOf("Shortened URL — real destination hidden"),
                        recommendations = listOf(
                            "Do not click without verifying",
                            "Ask the sender for the full URL",
                            "Use a URL expander service to check"
                        )
                    )
                }

                hasSuspiciousTLD && !isHTTPS -> {
                    blockchain.logThreat("PHISHING_SUSPICIOUS_TLD", contentHash, 0.90f)
                    LinkThreatAssessment(
                        true, maxOf(finalScore, 0.90f), ThreatLevel.HIGH,
                        "\u26A0\uFE0F HIGH RISK LINK\n\nSuspicious domain + No secure connection" +
                                aiConfidenceTag(aiScore),
                        url, domain,
                        redFlags = listOf("Suspicious domain (.tk, .ml, etc.)", "No HTTPS"),
                        recommendations = listOf("Avoid clicking", "Verify source", "Use official website")
                    )
                }

                // AI says phishing
                finalScore >= 0.7f -> {
                    blockchain.logThreat("PHISHING_AI_DETECTED", contentHash, finalScore)
                    LinkThreatAssessment(
                        true, finalScore, ThreatLevel.HIGH,
                        "\u26A0\uFE0F AI DETECTED PHISHING\n\nOur AI model flagged this URL as suspicious.\n" +
                                "Confidence: ${(finalScore * 100).toInt()}%",
                        url, domain,
                        redFlags = listOf("AI classification: phishing"),
                        recommendations = listOf("Avoid clicking", "Verify the source", "Check URL carefully")
                    )
                }

                !isHTTPS -> {
                    LinkThreatAssessment(
                        false, 0.60f, ThreatLevel.MEDIUM,
                        "\u26A0\uFE0F UNSECURE CONNECTION\n\nThis link uses HTTP (not secure).",
                        url, domain,
                        redFlags = listOf("No HTTPS security"),
                        recommendations = listOf("Avoid entering passwords or payment info")
                    )
                }

                else -> {
                    LinkThreatAssessment(
                        false, 0.70f, ThreatLevel.SAFE,
                        "✓ Link appears safe",
                        url, domain
                    )
                }
            }

            // Record scan for self-learning
            selfLearning?.recordScan()

            assessment

        } catch (e: Exception) {
            LinkThreatAssessment(
                true, 0.80f, ThreatLevel.HIGH,
                "⚠️ WARNING\n\nInvalid or malformed URL",
                url, "",
                redFlags = listOf("Invalid URL format"),
                recommendations = listOf("Do not click this link")
            )
        }
    }

    private fun isTrustedDomain(domain: String): Boolean {
        return trustedDomains.any { domain == it || domain.endsWith(".$it") }
    }

    private fun checkTyposquatting(domain: String): Boolean {
        return trustedDomains.any { trusted ->
            val distance = levenshteinDistance(domain.replace("www.", ""), trusted)
            distance in 1..3
        }
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j
        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[s1.length][s2.length]
    }

    /**
     * Check if URL uses a raw IP address instead of a domain name.
     */
    private fun isIPBasedUrl(domain: String): Boolean {
        return Regex("^\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$").matches(domain)
    }

    /**
     * Check if URL is from a known URL shortener service.
     */
    private fun isShortenedUrl(domain: String): Boolean {
        return shortenedUrlDomains.any { domain == it || domain.endsWith(".$it") }
    }

    /**
     * Detect homograph/confusable characters (Cyrillic lookalikes, etc.).
     */
    private fun hasHomographChars(domain: String): Boolean {
        // Check for non-ASCII chars that look like Latin letters
        val confusableRanges = listOf(
            '\u0430'..'\u044F',   // Cyrillic lowercase (а-я looks like a-z)
            '\u0410'..'\u042F',   // Cyrillic uppercase
            '\u03B1'..'\u03C9',   // Greek lowercase
        )
        return domain.any { ch ->
            confusableRanges.any { range -> ch in range }
        }
    }

    /**
     * Detect domains mimicking bank/financial service names.
     * E.g., "hdfc-bank-login.com", "sbi-secure-verify.xyz"
     */
    private fun isBankDomainMimicry(domain: String): Boolean {
        // Skip if it's actually a trusted domain
        if (isTrustedDomain(domain)) return false
        return bankKeywords.any { keyword ->
            domain.contains(keyword, ignoreCase = true)
        }
    }

    private fun calculateRuleScore(
        hasSuspiciousTLD: Boolean,
        isTyposquatting: Boolean,
        isHTTPS: Boolean,
        isIPAddress: Boolean = false,
        isShortenedUrl: Boolean = false,
        hasHomograph: Boolean = false,
        isBankMimicry: Boolean = false
    ): Float {
        var score = 0f
        if (isTyposquatting) score += 0.5f
        if (hasSuspiciousTLD) score += 0.3f
        if (!isHTTPS) score += 0.2f
        if (isIPAddress) score += 0.4f
        if (isShortenedUrl) score += 0.2f
        if (hasHomograph) score += 0.5f
        if (isBankMimicry) score += 0.4f
        return score.coerceIn(0f, 1f)
    }

    private fun aiConfidenceTag(aiScore: Float): String {
        return if (aiScore >= 0) "\n\n🤖 AI Confidence: ${(aiScore * 100).toInt()}%" else ""
    }

    data class LinkThreatAssessment(
        val isThreat: Boolean,
        val confidence: Float,
        val threatLevel: ThreatLevel,
        val reason: String,
        val url: String,
        val domain: String,
        val isBlockchainVerified: Boolean = false,
        val communityReports: Int = 0,
        val redFlags: List<String> = emptyList(),
        val recommendations: List<String> = emptyList()
    )

    enum class ThreatLevel {
        SAFE, MEDIUM, HIGH, CRITICAL
    }
}
