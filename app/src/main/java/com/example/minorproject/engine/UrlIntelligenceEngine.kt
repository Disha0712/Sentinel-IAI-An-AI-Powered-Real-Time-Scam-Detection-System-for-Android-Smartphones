package com.example.minorproject.engine

import android.util.Log
import java.util.regex.Pattern

// ─────────────────────────────────────────────────────────────────────────────
//  NeuroHawk URL Intelligence Engine v1
//  Single canonical URL analyzer. Replaces all of:
//    - UrlStructureAnalyzer (inline in UnifiedThreatEngine.kt)
//    - ai/UrlAnalyzer.kt
//    - intelligence/processors/LinkAnalyzer.kt
//    - intelligence/models/RiskAnalyzer.analyzeLinks()
//
//  Feature flags:
//    - All new paths are behind NeuroHawkFlags.URL_INTELLIGENCE_ENABLED
//    - If flag is OFF, falls back to the inline UrlStructureAnalyzer unchanged
//
//  Every assessment is OBSERVED or INFERRED — never fabricated.
//  All domain entries in OFFICIAL_DOMAINS have source annotations.
// ─────────────────────────────────────────────────────────────────────────────

private const val TAG = "SentinelX.UrlIntel"

// ─────────────────────────────────────────────────────────────────────────────
// Output type
// ─────────────────────────────────────────────────────────────────────────────

enum class DomainVerificationState {
    /** Registered domain matches the official-domain registry for this brand */
    OFFICIAL_VERIFIED,

    /** Registered domain does NOT match — could be typosquatting/impersonation */
    OFFICIAL_MISMATCH,

    /** Domain is not in any known registry — can't confirm or deny legitimacy */
    UNKNOWN,

    /** URL is malformed — cannot parse */
    UNPARSEABLE,
}

data class UrlIntelResult(
    /** Risk score in [0, 1] */
    val riskScore: Float,

    /** Observed signals — things the engine actually measured */
    val observed: List<String>,

    /** Inferred signals — interpretations of observations */
    val inferred: List<String>,

    /** Official domain verification state */
    val domainVerification: DomainVerificationState,

    /** The extracted registered domain (e.g. "sbi.co.in" from "sub.sbi.co.in") */
    val registeredDomain: String,

    /** True if a brand name was detected in the domain without being official */
    val impersonationSuspected: Boolean,

    /** True if homoglyph/typosquatting patterns detected */
    val typosquattingDetected: Boolean,

    /** The raw URL this was computed from */
    val rawUrl: String,
)

// ─────────────────────────────────────────────────────────────────────────────
// Public Suffix List (PSL) — key entries for India + common TLDs
// Source: https://publicsuffix.org/list/public_suffix_list.dat (subset)
// Full PSL integration would require the publicsuffix2 Java library.
// This covers the entries most relevant for Indian financial/govt scam patterns.
// ─────────────────────────────────────────────────────────────────────────────

internal object PublicSuffixMini {

    // Two-level TLDs that require the 3rd label to be the registered domain
    // Source: publicsuffix.org — Indian and common two-level public suffixes
    private val TWO_LEVEL_PUBLIC_SUFFIXES = setOf(
        "co.in", "net.in", "org.in", "gen.in", "firm.in", "ind.in",
        "ac.in", "edu.in", "res.in", "gov.in", "mil.in", "nic.in",
        "co.uk", "org.uk", "me.uk", "ltd.uk", "plc.uk",
        "com.au", "net.au", "org.au",
        "co.nz", "net.nz",
    )

    /**
     * Extract the registered domain (eTLD+1) from a hostname.
     *
     * Examples:
     *   "sub.sbi.co.in"          → "sbi.co.in"
     *   "sub.hdfcbank.com"       → "hdfcbank.com"
     *   "sbi.co.in.phish.xyz"    → "phish.xyz"   ← correctly NOT sbi.co.in
     *   "login.sbi.co.in"        → "sbi.co.in"
     */
    fun registeredDomain(host: String): String {
        val parts = host.lowercase().split(".")
        if (parts.size < 2) return host

        // Check if last two parts form a known 2-level public suffix
        val lastTwo = parts.takeLast(2).joinToString(".")
        return if (lastTwo in TWO_LEVEL_PUBLIC_SUFFIXES) {
            if (parts.size >= 3) parts.takeLast(3).joinToString(".")
            else host
        } else {
            // Standard: registered domain = last two labels
            parts.takeLast(2).joinToString(".")
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Official Domain Registry
// Source for each entry is annotated inline.
// ─────────────────────────────────────────────────────────────────────────────

internal object OfficialDomainRegistry {

    data class OfficialEntry(
        val registeredDomain: String,
        val brand: String,
        val category: String,
        val source: String,      // how this was verified
    )

    val REGISTRY: List<OfficialEntry> = listOf(
        // ── Indian Banks (source: RBI list of scheduled banks + official websites) ──
        OfficialEntry("sbi.co.in",         "SBI",         "bank",   "onlinesbi.sbi official domain"),
        OfficialEntry("onlinesbi.sbi",      "SBI",         "bank",   "SBI official URL"),
        OfficialEntry("hdfcbank.com",        "HDFC Bank",   "bank",   "HDFC Bank official website"),
        OfficialEntry("netbanking.hdfc.com", "HDFC Bank",   "bank",   "HDFC netbanking subdomain"),
        OfficialEntry("icicibank.com",       "ICICI Bank",  "bank",   "ICICI Bank official website"),
        OfficialEntry("icici.com",           "ICICI Bank",  "bank",   "ICICI alternate domain"),
        OfficialEntry("axisbank.com",        "Axis Bank",   "bank",   "Axis Bank official website"),
        OfficialEntry("axisbank.in",         "Axis Bank",   "bank",   "Axis Bank India domain"),
        OfficialEntry("kotakbank.com",       "Kotak Bank",  "bank",   "Kotak Mahindra Bank official"),
        OfficialEntry("pnbindia.in",         "PNB",         "bank",   "Punjab National Bank official"),
        OfficialEntry("bankofindia.co.in",   "BOI",         "bank",   "Bank of India official"),
        OfficialEntry("canarabank.in",       "Canara Bank", "bank",   "Canara Bank official"),
        OfficialEntry("yesbank.in",          "Yes Bank",    "bank",   "Yes Bank official"),
        OfficialEntry("rbi.org.in",          "RBI",         "regulator", "Reserve Bank of India official"),

        // ── UPI / Payments ──
        OfficialEntry("paytm.com",           "Paytm",       "payment","Paytm official website"),
        OfficialEntry("phonepe.com",          "PhonePe",     "payment","PhonePe official website"),
        OfficialEntry("npci.org.in",          "NPCI/BHIM",   "payment","NPCI official domain"),
        OfficialEntry("bhimupi.org.in",       "BHIM",        "payment","BHIM UPI official"),

        // ── E-commerce ──
        OfficialEntry("amazon.in",            "Amazon",      "ecommerce","Amazon India official"),
        OfficialEntry("amazon.com",           "Amazon",      "ecommerce","Amazon US official"),
        OfficialEntry("flipkart.com",         "Flipkart",    "ecommerce","Flipkart official"),
        OfficialEntry("myntra.com",           "Myntra",      "ecommerce","Myntra official"),

        // ── Government / India ──
        OfficialEntry("uidai.gov.in",         "UIDAI/Aadhaar","govt",  "UIDAI official website"),
        OfficialEntry("incometax.gov.in",      "Income Tax",  "govt",   "IT Dept official"),
        OfficialEntry("irctc.co.in",          "IRCTC",       "govt",   "IRCTC official domain"),
        OfficialEntry("india.gov.in",          "India.gov",   "govt",   "National portal of India"),
        OfficialEntry("pmkisan.gov.in",        "PM Kisan",    "govt",   "PM Kisan Samman Nidhi official"),
        OfficialEntry("trai.gov.in",           "TRAI",        "govt",   "TRAI official"),

        // ── Telecom ──
        OfficialEntry("airtel.in",            "Airtel",      "telecom","Airtel official India"),
        OfficialEntry("jio.com",              "Jio",         "telecom","Jio official"),
        OfficialEntry("bsnl.co.in",           "BSNL",        "telecom","BSNL official"),

        // ── Big tech (for phishing context) ──
        OfficialEntry("google.com",            "Google",      "tech",   "Google official"),
        OfficialEntry("gmail.com",             "Gmail",       "tech",   "Gmail official"),
        OfficialEntry("microsoft.com",         "Microsoft",   "tech",   "Microsoft official"),
        OfficialEntry("apple.com",             "Apple",       "tech",   "Apple official"),
        OfficialEntry("whatsapp.com",          "WhatsApp",    "messaging","WhatsApp official"),
        OfficialEntry("facebook.com",          "Facebook",    "social", "Facebook official"),

        // ── Job portals ──
        OfficialEntry("naukri.com",           "Naukri",      "jobs",   "Naukri official"),
        OfficialEntry("linkedin.com",          "LinkedIn",    "jobs",   "LinkedIn official"),
        OfficialEntry("infosys.com",           "Infosys",     "company","Infosys official"),
        OfficialEntry("tcs.com",               "TCS",         "company","TCS official"),
    )

    private val domainIndex: Map<String, OfficialEntry> = REGISTRY.associateBy { it.registeredDomain }

    /** Brands that scammers commonly impersonate — used for brand name detection */
    val KNOWN_BRANDS: List<Pair<String, String>> = REGISTRY.map { entry ->
        // keyword → registeredDomain
        entry.brand.lowercase().replace(" ", "") to entry.registeredDomain
    } + listOf(
        "sbi" to "sbi.co.in",
        "statebank" to "sbi.co.in",
        "hdfc" to "hdfcbank.com",
        "icici" to "icicibank.com",
        "axis" to "axisbank.com",
        "kotak" to "kotakbank.com",
        "aadhaar" to "uidai.gov.in",
        "aadhar" to "uidai.gov.in",
        "uidai" to "uidai.gov.in",
        "irctc" to "irctc.co.in",
        "paytm" to "paytm.com",
        "phonepe" to "phonepe.com",
        "gpay" to "google.com",
        "googlepay" to "google.com",
        "amazon" to "amazon.in",
        "flipkart" to "flipkart.com",
    )

    fun lookup(registeredDomain: String): OfficialEntry? = domainIndex[registeredDomain]

    fun isOfficial(registeredDomain: String): Boolean = domainIndex.containsKey(registeredDomain)
}

// ─────────────────────────────────────────────────────────────────────────────
// Homoglyph + Typosquatting Detection
// ─────────────────────────────────────────────────────────────────────────────

internal object HomoglyphDetector {

    // Unicode → ASCII lookalike mapping
    // Source: https://unicode.org/cldr/utility/confusables.jsp + known phishing patterns
    private val CONFUSABLES = mapOf(
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c',
        'у' to 'y', 'ο' to 'o', 'ι' to 'i', 'α' to 'a', 'ε' to 'e',
        'η' to 'n', '0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a',
        '5' to 's', '6' to 'g', '7' to 't', '8' to 'b', 'ı' to 'i',
    )

    fun normalize(domain: String): String =
        domain.map { CONFUSABLES.getOrDefault(it, it) }.joinToString("")

    /**
     * Returns true if the domain contains characters that look like ASCII
     * letters but are different Unicode codepoints.
     */
    fun hasHomoglyphs(domain: String): Boolean =
        domain.any { CONFUSABLES.containsKey(it) }

    /**
     * Returns the minimum edit distance between two strings (Levenshtein).
     * Used for typosquatting detection.
     */
    fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) { 0 } }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                dp[i][j] = if (a[i-1] == b[j-1]) dp[i-1][j-1]
                else 1 + minOf(dp[i-1][j], dp[i][j-1], dp[i-1][j-1])
            }
        }
        return dp[a.length][b.length]
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Main Engine
// ─────────────────────────────────────────────────────────────────────────────

object UrlIntelligenceEngine {

    private val URL_PATTERN = Pattern.compile(
        """(https?://[^\s<>"']+|www\.[^\s<>"']+)""",
        Pattern.CASE_INSENSITIVE
    )

    private val SHORTENED_DOMAINS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "shorturl.at",
        "ow.ly", "buff.ly", "is.gd", "rebrand.ly", "tiny.cc",
        "rb.gy", "cutt.ly", "short.link", "wa.me",
    )

    private val SUSPICIOUS_TLDS = setOf(
        ".xyz", ".top", ".ru", ".click", ".work", ".zip",
        ".tk", ".ml", ".ga", ".cf", ".gq", ".pw", ".loan",
        ".win", ".bid", ".trade", ".racing", ".buzz",
    )

    private val IP_PATTERN = Pattern.compile(
        """https?://(\d{1,3}\.){3}\d{1,3}""", Pattern.CASE_INSENSITIVE
    )

    /**
     * Extract URLs from text. Returns the analyzed URL(s).
     * If no URLs found returns empty list.
     */
    fun extractUrls(text: String): List<String> {
        val m = URL_PATTERN.matcher(text)
        val out = mutableListOf<String>()
        while (m.find()) out += m.group()
        return out
    }

    /**
     * Analyze a single URL. Returns a UrlIntelResult with full evidence.
     * NEVER returns a fabricated score — all signals are observable properties.
     */
    fun analyzeUrl(rawUrl: String): UrlIntelResult {
        val url = rawUrl.trim().let {
            if (!it.startsWith("http://") && !it.startsWith("https://") && !it.startsWith("www."))
                "https://$it" else it
        }

        val host = extractHost(url)

        if (host.isEmpty()) {
            return UrlIntelResult(
                riskScore = 0.80f,
                observed = listOf("URL cannot be parsed: '$rawUrl'"),
                inferred = listOf("Malformed URLs are associated with obfuscation attempts"),
                domainVerification = DomainVerificationState.UNPARSEABLE,
                registeredDomain = "",
                impersonationSuspected = false,
                typosquattingDetected = false,
                rawUrl = rawUrl,
            )
        }

        val regDomain = PublicSuffixMini.registeredDomain(host)
        val observed  = mutableListOf<String>()
        val inferred  = mutableListOf<String>()
        var score     = 0f

        // ── Signal 1: Official domain verification ──────────────────────────
        val officialEntry = OfficialDomainRegistry.lookup(regDomain)
        val verificationState = when {
            officialEntry != null -> DomainVerificationState.OFFICIAL_VERIFIED
            else                  -> DomainVerificationState.UNKNOWN
        }

        if (officialEntry != null) {
            observed += "Registered domain '$regDomain' matches official registry for ${officialEntry.brand}"
            // Slightly reduce score — but do NOT set to near-zero blindly.
            // A legitimate domain can still carry a scam URL path.
            score += 0.02f
        } else {
            observed += "Registered domain '$regDomain' not in official domain registry"
            score += 0.10f  // Unknown domain — low baseline bump, not automatic DANGER
        }

        // ── Signal 2: Brand impersonation ────────────────────────────────────
        var impersonation = false
        if (officialEntry == null) {
            val normHost = HomoglyphDetector.normalize(host.lowercase())
            for ((brandKeyword, officialRegistered) in OfficialDomainRegistry.KNOWN_BRANDS) {
                if (regDomain == officialRegistered) continue
                if (normHost.contains(brandKeyword)) {
                    impersonation = true
                    observed += "Brand name '$brandKeyword' appears in domain '$host' but registered domain '$regDomain' is NOT the official '$officialRegistered'"
                    inferred += "Brand name injection into domain — common impersonation technique"
                    score += 0.45f
                    break
                }
            }
        }

        // ── Signal 3: Homoglyph detection ────────────────────────────────────
        var typosquatting = false
        if (HomoglyphDetector.hasHomoglyphs(host)) {
            typosquatting = true
            observed += "Domain '$host' contains Unicode characters that look like ASCII letters"
            inferred += "Homoglyph substitution — designed to fool visual inspection"
            score += 0.40f
        }

        // ── Signal 4: Typosquatting (edit distance) ──────────────────────────
        if (!typosquatting && officialEntry == null) {
            for (entry in OfficialDomainRegistry.REGISTRY) {
                val dist = HomoglyphDetector.levenshtein(regDomain, entry.registeredDomain)
                val maxLen = maxOf(regDomain.length, entry.registeredDomain.length)
                if (dist in 1..2 && maxLen >= 6) {
                    typosquatting = true
                    observed += "Domain '$regDomain' is $dist character(s) from official '${entry.registeredDomain}' (${entry.brand})"
                    inferred += "Possible typosquatting — close to '${entry.registeredDomain}'"
                    score += 0.35f
                    break
                }
            }
        }

        // ── Signal 5: IP address URL ─────────────────────────────────────────
        if (IP_PATTERN.matcher(url).find()) {
            observed += "URL uses raw IP address instead of domain name"
            inferred += "Legitimate services use domain names — IP URLs indicate evasion"
            score += 0.45f
        }

        // ── Signal 6: URL shortener ──────────────────────────────────────────
        if (SHORTENED_DOMAINS.any { host == it || host.endsWith(".$it") }) {
            observed += "URL uses shortening service '$host' — destination hidden"
            inferred += "Shortened URLs hide the actual destination — higher risk"
            score += 0.30f
        }

        // ── Signal 7: Suspicious TLD ─────────────────────────────────────────
        val urlLower = url.lowercase()
        val matchedTld = SUSPICIOUS_TLDS.firstOrNull { urlLower.endsWith(it) || urlLower.contains("$it/") }
        if (matchedTld != null) {
            observed += "Domain uses high-risk TLD '$matchedTld'"
            inferred += "Free/abused TLDs commonly used for phishing infrastructure"
            score += 0.25f
        }

        // ── Signal 8: Phishing path keywords ─────────────────────────────────
        val path = extractPath(url).lowercase()
        val phishingKeywords = listOf("login", "verify", "account", "secure", "update", "confirm", "signin", "signin")
        val matchedPathKw = phishingKeywords.firstOrNull { path.contains(it) }
        if (matchedPathKw != null && officialEntry == null) {
            observed += "URL path contains keyword '$matchedPathKw' typical of phishing pages"
            score += 0.15f
        }

        // ── Signal 9: Many digits in domain ──────────────────────────────────
        val digitCount = host.count { it.isDigit() }
        if (digitCount > 4) {
            observed += "Domain contains $digitCount digit characters — may be obfuscated"
            score += 0.10f
        }

        // ── Official domain verified path: cap score ──────────────────────────
        // If domain is VERIFIED official, impersonation=false, typosquatting=false
        // → cap score at 0.25 (path-based risk only, brand is confirmed legitimate)
        if (verificationState == DomainVerificationState.OFFICIAL_VERIFIED && !impersonation && !typosquatting) {
            score = score.coerceAtMost(0.25f)
        }

        val finalScore = score.coerceIn(0f, 1f)

        Log.d(TAG, "URL [$rawUrl] → host=$host reg=$regDomain state=$verificationState imp=$impersonation typo=$typosquatting score=%.3f".format(finalScore))

        return UrlIntelResult(
            riskScore            = finalScore,
            observed             = observed,
            inferred             = inferred,
            domainVerification   = verificationState,
            registeredDomain     = regDomain,
            impersonationSuspected = impersonation,
            typosquattingDetected = typosquatting,
            rawUrl               = rawUrl,
        )
    }

    /**
     * Analyze all URLs in text. Returns the highest-risk result.
     * If no URLs found, returns a zero-score result.
     */
    fun analyzeText(text: String, preExtractedUrls: List<String> = emptyList()): UrlIntelResult {
        val urls = (preExtractedUrls + extractUrls(text)).distinctBy { it.lowercase() }
        if (urls.isEmpty()) {
            return UrlIntelResult(
                riskScore = 0f,
                observed = listOf("No URLs found in text"),
                inferred = emptyList(),
                domainVerification = DomainVerificationState.UNKNOWN,
                registeredDomain = "",
                impersonationSuspected = false,
                typosquattingDetected = false,
                rawUrl = "",
            )
        }
        return urls.map { analyzeUrl(it) }.maxByOrNull { it.riskScore }!!
    }

    // ─── URL parsing helpers ──────────────────────────────────────────────────

    private fun extractHost(url: String): String = try {
        val noScheme = url
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        noScheme.split("/").firstOrNull()
            ?.split("?")?.firstOrNull()
            ?.split(":")?.firstOrNull()
            ?.lowercase()
            ?.trim() ?: ""
    } catch (_: Exception) { "" }

    private fun extractPath(url: String): String = try {
        val noScheme = url.removePrefix("https://").removePrefix("http://")
        val idx = noScheme.indexOf('/')
        if (idx >= 0) noScheme.substring(idx) else ""
    } catch (_: Exception) { "" }
}
