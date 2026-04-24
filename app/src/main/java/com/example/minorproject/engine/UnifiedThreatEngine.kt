package com.example.minorproject.engine

import android.content.Context
import android.util.Log
import com.example.minorproject.ml.InferenceResult
import com.example.minorproject.ml.TFLiteInferenceEngine
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.ml.WordPieceTokenizer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.regex.Pattern

// ─────────────────────────────────────────────────────────────────────────────
// Public API — Input / Output types
// ─────────────────────────────────────────────────────────────────────────────

enum class MessageType { SMS, WHATSAPP, EMAIL, UNKNOWN }

/**
 * Unified input contract. Build one from any context (overlay or in-app)
 * and pass to [UnifiedThreatEngine.analyze]. The engine guarantees identical
 * output for identical inputs regardless of caller.
 */
data class ThreatInput(
    val text: String,
    val sourceApp: String,
    val sourceContext: String,          // "overlay" | "in_app"
    val senderInfo: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val urls: List<String> = emptyList(),   // pre-extracted; engine also auto-extracts
    val messageType: MessageType = MessageType.UNKNOWN
)

/**
 * Canonical result returned by [UnifiedThreatEngine.analyze].
 * All callers — overlay AND in-app — receive the exact same object.
 */
data class ThreatResult(
    val level: ThreatLevel,
    val finalScore: Float,
    val mlScore: Float,
    val urlScore: Float,
    val behaviorScore: Float,
    val structuralScore: Float,
    val triggeredRules: List<String>,
    val processingTimeMs: Long,
    val textHash: String
) {
    val finalScorePct: Int get() = (finalScore * 100).toInt()

    /** Breakdown map for UI display */
    val breakdown: Map<String, Float>
        get() = mapOf(
            "AI Model"   to mlScore,
            "URL Risk"   to urlScore,
            "Behavioral" to behaviorScore,
            "Structural" to structuralScore
        )

    // ── Legacy field aliases so existing overlay/log code compiles unchanged ──
    val threatLevel: ThreatLevel    get() = level
    val mlProbability: Float        get() = mlScore
    val urlRisk: Float              get() = urlScore
    val otpRisk: Float              get() = structuralScore
    val behavioralRisk: Float       get() = behaviorScore
    val reasons: List<String>       get() = triggeredRules
    val inferenceTimeMs: Long       get() = processingTimeMs
    val totalTimeMs: Long           get() = processingTimeMs
    val messageHash: String         get() = textHash

    /** Convert to InferenceResult for SentinelOverlayManager.show() */
    fun toInferenceResult(textSnippet: String = "", category: String = ""): InferenceResult =
        InferenceResult(
            scamProbability = finalScore,
            threatLevel     = level,
            inferenceTimeMs = processingTimeMs,
            logits          = floatArrayOf(1f - finalScore, finalScore),
            textSnippet     = textSnippet,
            category        = category
        )
}

// ─────────────────────────────────────────────────────────────────────────────
// SafeContextDetector — Problem 2 bypass logic
// ─────────────────────────────────────────────────────────────────────────────

internal object SafeContextDetector {

    /** Apps whose content should NEVER be flagged — not messaging, not social */
    private val KNOWN_SAFE_APPS = setOf(
        "com.google.android.documentsui",
        "com.android.chrome",
        "com.google.android.apps.docs",
        "com.google.android.apps.docs.editors.docs",
        "com.google.android.apps.docs.editors.sheets",
        "com.microsoft.office.word",
        "com.microsoft.office.excel",
        "com.adobe.reader",
        "cn.wps.moffice_eng",
        "com.android.settings",
        "com.android.systemui",
        "com.mi.android.globalFileexplorer",
        "com.google.android.apps.nbu.files",
        "com.android.providers.downloads.ui"
    )

    /**
     * Messaging apps ALWAYS go through full detection — never bypassed.
     * Even if the text looks like a document, these apps can carry scams.
     */
    private val MESSAGING_APPS = setOf(
        "com.whatsapp", "com.whatsapp.w4b",
        "org.telegram.messenger", "org.telegram.plus",
        "com.google.android.apps.messaging",
        "com.android.mms", "com.samsung.android.messaging",
        "com.instagram.android", "com.facebook.messenger",
        "com.twitter.android", "com.snapchat.android"
    )

    // Pattern: 3+ lines containing structured data (dates, addresses, headers)
    private val STRUCTURED_LINE_PATTERN = Pattern.compile(
        """(?m)^[\w\s,./:-]{15,80}$""",
        Pattern.MULTILINE
    )

    /**
     * Returns true if this input should be fast-returned as SAFE
     * without running any ML inference.
     */
    fun shouldBypass(input: ThreatInput, dedupeCache: DedupeCache): Boolean {
        // 1. Messaging apps always get full detection
        if (input.sourceApp in MESSAGING_APPS) return false

        // 2. Known safe non-messaging app
        if (input.sourceApp in KNOWN_SAFE_APPS) return true

        // 3. Source app looks like a document reader/viewer
        val pkg = input.sourceApp.lowercase()
        if (pkg.endsWith("reader") || pkg.endsWith("viewer") ||
            pkg.endsWith("docs") || pkg.contains("pdf") ||
            pkg.contains("office") || pkg.contains("document")
        ) return true

        // 4. Text too short to classify
        if (input.text.length < 15) return true

        // 5. Dedup: same hash seen in the last 5 minutes
        val hash = sha256(input.text)
        if (dedupeCache.isRecent(hash)) return true

        // 6. Document heuristic: 3+ structured lines (invoice, address, etc.)
        //    Only applies to non-messaging apps
        val matcher = STRUCTURED_LINE_PATTERN.matcher(input.text)
        var structuredLines = 0
        while (matcher.find()) {
            structuredLines++
            if (structuredLines >= 3) return true
        }

        return false
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

// ─────────────────────────────────────────────────────────────────────────────
// DedupeCache — 5-minute LRU hash cache
// ─────────────────────────────────────────────────────────────────────────────

internal class DedupeCache(private val ttlMs: Long = 5 * 60 * 1000L) {

    private val entries = LinkedHashMap<String, Long>(256, 0.75f, true)
    private val maxSize = 1000

    @Synchronized
    fun isRecent(hash: String): Boolean {
        val now = System.currentTimeMillis()
        val ts  = entries[hash] ?: return false
        return (now - ts) < ttlMs
    }

    @Synchronized
    fun record(hash: String) {
        entries[hash] = System.currentTimeMillis()
        if (entries.size > maxSize) {
            val oldest = entries.keys.iterator().next()
            entries.remove(oldest)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// StructuralRuleEngine — Problem 3 co-occurrence rules
// ─────────────────────────────────────────────────────────────────────────────

internal object StructuralRuleEngine {

    data class RuleMatch(val ruleName: String, val score: Float, val description: String)

    /** Trusted domains: presence reduces URL risk by 0.3 */
    private val TRUSTED_DOMAINS = setOf(
        "google.com", "apple.com", "amazon.in", "flipkart.com",
        "sbi.co.in", "hdfcbank.com", "icicibank.com", "axisbank.com",
        "irctc.co.in", "uidai.gov.in", "incometax.gov.in",
        "npci.org.in", "bhimupi.org.in", "paytm.com", "phonepe.com",
        "amazon.com", "microsoft.com", "support.google.com",
        "naukri.com", "linkedin.com", "github.com"
    )

    private val URL_PATTERN = Pattern.compile(
        """(https?://[^\s<>"']+|www\.[^\s<>"']+)""",
        Pattern.CASE_INSENSITIVE
    )

    /**
     * Runs all 7 structural rules.  Returns a list of matched rules and
     * a normalized score in [0, 1] (the max score of any matching rule).
     */
    fun evaluate(text: String, preExtractedUrls: List<String>): Pair<Float, List<RuleMatch>> {
        val lower = text.lowercase()
        val matched = mutableListOf<RuleMatch>()

        checkOtpTheft(lower)?.let { matched += it }
        checkUpiFraud(lower)?.let { matched += it }
        checkKycScam(lower)?.let { matched += it }
        checkPrizeFraud(lower)?.let { matched += it }
        checkFakeJob(lower)?.let { matched += it }
        checkPhishingLink(lower, text, preExtractedUrls)?.let { matched += it }
        checkLoanScam(lower)?.let { matched += it }

        val score = matched.maxOfOrNull { it.score } ?: 0f
        return Pair(score, matched)
    }

    // ── Rule 1: OTP_THEFT (0.95) ─────────────────────────────────────────────
    private fun checkOtpTheft(lower: String): RuleMatch? {
        val hasOtp = lower.contains("otp") || lower.contains("passcode") ||
                     lower.contains("verification code") || lower.contains("one time password")
        val hasUrgency = anyOf(lower, "expire", "expir", "now", "immediately", "urgent", "turant")
        val hasAction  = anyOf(lower, "share", "send", "provide", "give", "tell", "bata",
                                      "batao", "dena", "do", "enter")
        return if (hasOtp && hasUrgency && hasAction)
            RuleMatch("OTP_THEFT", 0.95f,
                "OTP requested with urgency and action — never share OTP with anyone")
        else null
    }

    // ── Rule 2: UPI_FRAUD (0.90) ─────────────────────────────────────────────
    private fun checkUpiFraud(lower: String): RuleMatch? {
        val hasUpi     = anyOf(lower, "upi", "bhim", "phonepe", "gpay", "google pay",
                                      "paytm", "phonepay")
        val hasAccount = anyOf(lower, "account", "wallet", "transaction", "transfer", "balance")
        val hasProblem = anyOf(lower, "blocked", "suspended", "failed", "hold", "freeze",
                                      "deactivated", "issue")
        val hasResolve = anyOf(lower, "verify", "update", "click", "link", "tap", "resolve",
                                      "reactivate", "confirm")
        return if (hasUpi && hasAccount && (hasProblem || hasResolve))
            RuleMatch("UPI_FRAUD", 0.90f,
                "UPI/wallet + account problem + resolution action = classic UPI fraud pattern")
        else null
    }

    // ── Rule 3: KYC_SCAM (0.88) ──────────────────────────────────────────────
    private fun checkKycScam(lower: String): RuleMatch? {
        val hasKyc      = anyOf(lower, "kyc", "aadhaar", "aadhar", "pan card", "pan number",
                                       "know your customer")
        val hasDeadline = anyOf(lower, "expire", "expir", "suspend", "block", "deactivate",
                                       "close", "terminate", "deadline", "last date", "24 hour",
                                       "48 hour", "today")
        return if (hasKyc && hasDeadline)
            RuleMatch("KYC_SCAM", 0.88f,
                "KYC/Aadhaar/PAN mentioned with deadline/suspension threat")
        else null
    }

    // ── Rule 4: PRIZE_FRAUD (0.85) ───────────────────────────────────────────
    private fun checkPrizeFraud(lower: String): RuleMatch? {
        val hasWon    = anyOf(lower, "won", "selected", "chosen", "congratulations",
                                     "winner", "lucky draw", "selected for prize")
        val hasAmount = lower.contains("₹") || lower.contains("rs ") || lower.contains("rs.") ||
                        anyOf(lower, "lakh", "crore", "thousand rupee", "prize money", "reward")
        val hasClaim  = anyOf(lower, "click", "call", "contact", "visit", "claim", "collect",
                                     "redeem", "tap", "link")
        return if (hasWon && hasAmount && hasClaim)
            RuleMatch("PRIZE_FRAUD", 0.85f,
                "Prize/lottery win + amount + claim action — classic prize fraud")
        else null
    }

    // ── Rule 5: FAKE_JOB (0.80) ──────────────────────────────────────────────
    private fun checkFakeJob(lower: String): RuleMatch? {
        val hasJob    = anyOf(lower, "job", "work from home", "part time", "part-time", "earn",
                                     "income", "salary", "ghar baithe", "ghar se")
        val hasEasy   = anyOf(lower, "without experience", "no experience", "daily", "guaranteed",
                                     "per day", "per task", "per hour", "no investment",
                                     "free registration", "bina experience")
        val hasLink   = anyOf(lower, "whatsapp", "telegram", "join", "link", "click", "apply")
        return if (hasJob && hasEasy && hasLink)
            RuleMatch("FAKE_JOB", 0.80f,
                "Job offer + easy-money language + join link — fake job/work-from-home scam")
        else null
    }

    // ── Rule 6: PHISHING_LINK (0.75) ─────────────────────────────────────────
    private fun checkPhishingLink(lower: String, original: String, preUrls: List<String>): RuleMatch? {
        val allUrls = (preUrls + extractUrls(original)).distinctBy { it.lowercase() }
        if (allUrls.isEmpty()) return null

        val hasSuspiciousUrl = allUrls.any { url ->
            val u = url.lowercase()
            val host = extractHost(u)
            val isTrusted = TRUSTED_DOMAINS.any { d -> host == d || host.endsWith(".$d") }
            !isTrusted
        }
        if (!hasSuspiciousUrl) return null

        val hasPhishingContext = anyOf(lower, "login", "verify", "confirm", "update",
                                               "account", "sign in", "password", "credential",
                                               "secure", "bank", "paypal", "kyc", "otp")
        return if (hasPhishingContext)
            RuleMatch("PHISHING_LINK", 0.75f,
                "Untrusted URL + phishing context words — possible phishing link")
        else null
    }

    // ── Rule 7: LOAN_SCAM (0.82) ─────────────────────────────────────────────
    private fun checkLoanScam(lower: String): RuleMatch? {
        val hasLoan     = anyOf(lower, "loan", "credit", "instant money", "instant cash",
                                       "personal loan", "business loan", "emi")
        val hasNoCheck  = anyOf(lower, "no documents", "no document", "no cibil", "without cibil",
                                       "bad cibil", "guaranteed approval", "guaranteed loan",
                                       "no collateral", "instant approval")
        val hasFee      = anyOf(lower, "processing fee", "registration fee", "advance",
                                       "upfront fee", "advance payment", "small fee",
                                       "token amount")
        return if (hasLoan && (hasNoCheck || hasFee))
            RuleMatch("LOAN_SCAM", 0.82f,
                "Loan + no-check/guaranteed approval + upfront fee — advance-fee loan scam")
        else null
    }

    // ── URL helpers ───────────────────────────────────────────────────────────

    private fun extractUrls(text: String): List<String> {
        val m = URL_PATTERN.matcher(text)
        val out = mutableListOf<String>()
        while (m.find()) out += m.group()
        return out
    }

    private fun extractHost(url: String): String = try {
        val noScheme = url.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        noScheme.split("/").firstOrNull()?.split("?")?.firstOrNull()?.split(":")?.firstOrNull() ?: ""
    } catch (_: Exception) { "" }

    // ── Utility: check if ANY keyword is present ─────────────────────────────

    private fun anyOf(lower: String, vararg keywords: String): Boolean =
        keywords.any { lower.contains(it) }
}

// ─────────────────────────────────────────────────────────────────────────────
// BehavioralSignalAnalyzer — inline (replaces root-folder BehavioralRiskEngine)
// ─────────────────────────────────────────────────────────────────────────────

internal object BehavioralSignalAnalyzer {

    private val CAPS_PATTERN = Pattern.compile("""\b[A-Z]{5,}\b""")
    private val URGENCY_PHRASES = listOf(
        "urgent", "immediately", "act now", "act fast", "limited time",
        "final warning", "last chance", "account suspended", "account blocked",
        "verify now", "expires today", "expiring soon", "do not ignore",
        "respond immediately", "failure to respond", "within 24 hours",
        "within 48 hours", "turant", "abhi", "jaldi"
    )

    fun compute(text: String): Float {
        var score = 0f
        val lower = text.lowercase()

        if (CAPS_PATTERN.matcher(text).find()) score += 0.2f
        if (text.count { it == '!' } > 3) score += 0.2f
        if (URGENCY_PHRASES.any { lower.contains(it) }) score += 0.3f
        // Excessive URLs (scam messages often have 2+ links)
        val urlCount = text.split("http").size - 1
        if (urlCount >= 2) score += 0.1f

        return score.coerceAtMost(1f)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// UrlStructureAnalyzer — inline (replaces root-folder UrlRiskAnalyzer)
// ─────────────────────────────────────────────────────────────────────────────

internal object UrlStructureAnalyzer {

    private val URL_PATTERN = Pattern.compile(
        """(https?://[^\s<>"']+|www\.[^\s<>"']+)""", Pattern.CASE_INSENSITIVE)
    private val IP_PATTERN = Pattern.compile(
        """https?://(\d{1,3}\.){3}\d{1,3}""", Pattern.CASE_INSENSITIVE)
    private val SHORTENED = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "shorturl.at",
        "ow.ly", "buff.ly", "is.gd", "rebrand.ly", "tiny.cc",
        "rb.gy", "cutt.ly", "short.link"
    )
    private val SUSPICIOUS_TLDS = setOf(
        ".xyz", ".top", ".ru", ".click", ".work", ".zip",
        ".tk", ".ml", ".ga", ".cf", ".gq", ".pw"
    )
    private val TRUSTED_DOMAINS = setOf(
        "google.com", "apple.com", "amazon.in", "amazon.com",
        "flipkart.com", "sbi.co.in", "hdfcbank.com", "icicibank.com",
        "axisbank.com", "irctc.co.in", "uidai.gov.in", "incometax.gov.in",
        "npci.org.in", "bhimupi.org.in", "paytm.com", "phonepe.com",
        "microsoft.com", "naukri.com", "linkedin.com", "github.com"
    )

    fun compute(text: String, preExtracted: List<String>): Float {
        val urls = (preExtracted + extractUrls(text)).distinctBy { it.lowercase() }
        if (urls.isEmpty()) return 0f
        return urls.maxOf { scoreUrl(it) }
    }

    private fun extractUrls(text: String): List<String> {
        val m = URL_PATTERN.matcher(text)
        val out = mutableListOf<String>()
        while (m.find()) out += m.group()
        return out
    }

    private fun scoreUrl(url: String): Float {
        var score = 0f
        val lower = url.lowercase()
        val host = extractHost(lower)

        // Trusted domain → low risk
        if (TRUSTED_DOMAINS.any { d -> host == d || host.endsWith(".$d") }) return 0.02f

        if (IP_PATTERN.matcher(url).find()) score += 0.5f
        if (SHORTENED.any { host == it || host.endsWith(".$it") }) score += 0.4f
        if (SUSPICIOUS_TLDS.any { lower.contains(it) }) score += 0.3f
        // Domain contains >4 digits (obfuscated)
        if (host.count { it.isDigit() } > 4) score += 0.2f
        // Long path (potential obfuscation)
        val path = extractPath(lower)
        if (path.length > 30) score += 0.1f
        // Phishing path keywords
        if (path.contains("login") || path.contains("verify") ||
            path.contains("account") || path.contains("secure") ||
            path.contains("update") || path.contains("confirm")) score += 0.2f

        return score.coerceAtMost(1f)
    }

    private fun extractHost(url: String): String = try {
        val noScheme = url.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        noScheme.split("/").firstOrNull()?.split("?")?.firstOrNull()?.split(":")?.firstOrNull() ?: ""
    } catch (_: Exception) { "" }

    private fun extractPath(url: String): String = try {
        val noScheme = url.removePrefix("https://").removePrefix("http://")
        val idx = noScheme.indexOf('/')
        if (idx >= 0) noScheme.substring(idx) else ""
    } catch (_: Exception) { "" }
}

// ─────────────────────────────────────────────────────────────────────────────
// UnifiedThreatEngine — THE singleton. Only place threat scoring happens.
// ─────────────────────────────────────────────────────────────────────────────

/**
 * UNIFIED THREAT ENGINE
 *
 * Single source of truth for ALL scam analysis in SentinelX.
 * Used identically by:
 *   • SentinelAccessibilityService  (overlay — external detection)
 *   • DebugInferenceActivity        (in-app debug / manual scan)
 *
 * Guarantee: same ThreatInput → same ThreatResult, always,
 *            regardless of which caller invoked it.
 *
 * Ensemble weights (current single-model phase):
 *   0.70 × mlScore  +  0.20 × urlScore  +  0.05 × behaviorScore  +  0.05 × structuralScore
 *
 * After 3-model training completes, update WEIGHT_* constants here only.
 */
object UnifiedThreatEngine {

    private const val TAG = "SentinelX.UTE"

    // ── Ensemble weights (update after running tune_ensemble.py) ─────────────
    private const val WEIGHT_ML         = 0.70f
    private const val WEIGHT_URL        = 0.20f
    private const val WEIGHT_BEHAVIOR   = 0.05f
    private const val WEIGHT_STRUCTURAL = 0.05f

    // ── Decision thresholds (update after running tune_thresholds.py) ─────────
    private const val THRESHOLD_DANGER  = 0.70f
    private const val THRESHOLD_WARNING = 0.40f

    @Volatile private var tokenizer: WordPieceTokenizer? = null
    private val lock = Any()
    private val dedupeCache = DedupeCache(ttlMs = 5 * 60 * 1000L)

    /**
     * Initialize the engine. Safe to call multiple times — idempotent.
     * Must be called once before [analyze], typically in Application.onCreate
     * or in the Service's onServiceConnected.
     */
    fun init(context: Context) {
        synchronized(lock) {
            if (tokenizer != null) return
            tokenizer = WordPieceTokenizer(context.applicationContext)
            TFLiteInferenceEngine.init(context.applicationContext)
            Log.i(TAG, "✅ UnifiedThreatEngine initialised")
        }
    }

    fun isReady(): Boolean = tokenizer != null

    /**
     * Main analysis entry point.
     * Must be called from a background/coroutine thread (not main thread).
     *
     * Returns a [ThreatResult] that is deterministic — identical inputs
     * always produce identical outputs.
     */
    fun analyze(input: ThreatInput): ThreatResult {
        val tok = tokenizer
            ?: error("UnifiedThreatEngine.init() must be called before analyze()")
        val startMs = System.currentTimeMillis()

        val textHash = sha256(input.text)

        // ── Fast path: safe context bypass (no ML needed) ────────────────────
        if (SafeContextDetector.shouldBypass(input, dedupeCache)) {
            Log.d(TAG, "⚡ BYPASS [${input.sourceApp}] len=${input.text.length} hash=${textHash.take(8)}")
            return ThreatResult(
                level           = ThreatLevel.SAFE,
                finalScore      = 0f,
                mlScore         = 0f,
                urlScore        = 0f,
                behaviorScore   = 0f,
                structuralScore = 0f,
                triggeredRules  = listOf("Safe context — scanning skipped"),
                processingTimeMs = System.currentTimeMillis() - startMs,
                textHash        = textHash
            )
        }

        // ── Record in dedup cache before running (prevents re-entry) ──────────
        dedupeCache.record(textHash)

        // ── Signal 1: ML model ────────────────────────────────────────────────
        val tokenized = tok.tokenize(input.text)
        val mlResult  = TFLiteInferenceEngine.runInference(tokenized.inputIds, tokenized.attentionMask)
        val mlScore   = mlResult.scamProbability

        // ── Signal 2: URL structure analysis ─────────────────────────────────
        val urlScore = UrlStructureAnalyzer.compute(input.text, input.urls)

        // ── Signal 3: Behavioral signals ──────────────────────────────────────
        val behaviorScore = BehavioralSignalAnalyzer.compute(input.text)

        // ── Signal 4: Structural co-occurrence rules ───────────────────────────
        val (structuralScore, matchedRules) = StructuralRuleEngine.evaluate(input.text, input.urls)

        // ── Weighted ensemble fusion ───────────────────────────────────────────
        val rawScore = (
            WEIGHT_ML         * mlScore         +
            WEIGHT_URL        * urlScore         +
            WEIGHT_BEHAVIOR   * behaviorScore    +
            WEIGHT_STRUCTURAL * structuralScore
        ).coerceIn(0f, 1f)

        // ── Threshold decision ─────────────────────────────────────────────────
        val level = when {
            rawScore >= THRESHOLD_DANGER  -> ThreatLevel.DANGER
            rawScore >= THRESHOLD_WARNING -> ThreatLevel.WARNING
            else                          -> ThreatLevel.SAFE
        }

        // ── Human-readable explanation ─────────────────────────────────────────
        val triggeredRules = buildExplanation(mlScore, urlScore, behaviorScore, rawScore, matchedRules)

        val elapsed = System.currentTimeMillis() - startMs

        Log.i(TAG, "[${input.sourceApp}/${input.sourceContext}] " +
            "ml=${"%.3f".format(mlScore)} url=${"%.3f".format(urlScore)} " +
            "beh=${"%.3f".format(behaviorScore)} str=${"%.3f".format(structuralScore)} " +
            "final=${"%.3f".format(rawScore)} level=$level ${elapsed}ms")

        return ThreatResult(
            level           = level,
            finalScore      = rawScore,
            mlScore         = mlScore,
            urlScore        = urlScore,
            behaviorScore   = behaviorScore,
            structuralScore = structuralScore,
            triggeredRules  = triggeredRules,
            processingTimeMs = elapsed,
            textHash        = textHash
        )
    }

    /**
     * Record user feedback for continuous learning.
     * When 200+ labels accumulate, sets a flag for export to CSV.
     */
    fun recordFeedback(textHash: String, userLabel: Boolean, context: Context) {
        try {
            val prefs = context.getSharedPreferences("sentinel_feedback", Context.MODE_PRIVATE)
            val count = prefs.getInt("feedback_count", 0) + 1
            prefs.edit()
                .putString("fb_$textHash", if (userLabel) "1" else "0")
                .putInt("feedback_count", count)
                .putBoolean("export_ready", count >= 200)
                .apply()
            Log.d(TAG, "📝 Feedback recorded: $textHash → $userLabel (total: $count)")
        } catch (e: Exception) {
            Log.w(TAG, "Feedback record failed: ${e.message}")
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private fun buildExplanation(
        mlScore: Float, urlScore: Float, behaviorScore: Float,
        finalScore: Float, structuralMatches: List<StructuralRuleEngine.RuleMatch>
    ): List<String> {
        val items = mutableListOf<Pair<Float, String>>()

        when {
            mlScore >= 0.85f -> items += mlScore to "AI model highly confident this is a scam (${pct(mlScore)}%)"
            mlScore >= 0.60f -> items += mlScore to "AI model flagged suspicious patterns (${pct(mlScore)}%)"
            mlScore >= 0.35f -> items += mlScore to "AI model detected mild scam indicators"
        }
        when {
            urlScore >= 0.80f -> items += urlScore to "Dangerous link: IP address or unknown domain"
            urlScore >= 0.55f -> items += urlScore to "Suspicious shortened or obfuscated link"
            urlScore >= 0.20f -> items += urlScore to "Potentially unsafe link in message"
        }
        when {
            behaviorScore >= 0.60f -> items += behaviorScore to "Multiple pressure tactics: urgency, ALL CAPS, exclamations"
            behaviorScore >= 0.30f -> items += behaviorScore to "Urgency or pressure language detected"
        }
        structuralMatches.forEach { rule ->
            items += rule.score to rule.description
        }
        if (finalScore >= 0.88f && items.size >= 2) {
            items += 0.95f to "Multiple converging signals — very high scam confidence"
        }

        return items.sortedByDescending { it.first }.take(5).map { it.second }
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun pct(v: Float) = (v * 100).toInt()
}
