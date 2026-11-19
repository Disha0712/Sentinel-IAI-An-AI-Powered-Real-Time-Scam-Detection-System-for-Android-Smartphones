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
    val textHash: String,
    /** Non-null when NeuroHawkFlags.URL_INTELLIGENCE_ENABLED=true */
    val urlIntelResult: UrlIntelResult? = null,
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

    /** Apps whose content should NEVER be flagged — system tools & productivity (excluding browsers/messengers) */
    private val KNOWN_SAFE_APPS = setOf(
        "com.google.android.documentsui",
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
     * Messaging and browsing apps ALWAYS go through full detection — never bypassed.
     * Even if the text looks like a document, these apps can carry scams.
     */
    private val MESSAGING_AND_BROWSER_APPS = setOf(
        "com.whatsapp", "com.whatsapp.w4b",
        "org.telegram.messenger", "org.telegram.plus",
        "com.google.android.apps.messaging",
        "com.android.mms", "com.samsung.android.messaging",
        "com.instagram.android", "com.facebook.messenger",
        "com.twitter.android", "com.snapchat.android",
        "com.android.chrome", "org.mozilla.firefox"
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
    fun shouldBypass(input: ThreatInput): Boolean {
        // 0. Manual in-app / chat / debug scans are NEVER bypassed
        if (input.sourceContext != "overlay") return false

        // 1. If message contains URLs or APK download prompts, NEVER bypass
        if (input.urls.isNotEmpty() ||
            input.text.contains("http://", ignoreCase = true) ||
            input.text.contains("https://", ignoreCase = true) ||
            input.text.contains("www.", ignoreCase = true) ||
            input.text.contains(".apk", ignoreCase = true)
        ) return false

        // 2. Messaging & browser apps always get full detection
        if (input.sourceApp in MESSAGING_AND_BROWSER_APPS) return false

        // 3. Known safe non-messaging app
        if (input.sourceApp in KNOWN_SAFE_APPS) return true

        // 4. Source app looks like a document reader/viewer
        val pkg = input.sourceApp.lowercase()
        if (pkg.endsWith("reader") || pkg.endsWith("viewer") ||
            pkg.endsWith("docs") || pkg.contains("pdf") ||
            pkg.contains("office") || pkg.contains("document")
        ) return true

        // 5. Text too short to classify (unless security keywords present)
        if (input.text.length < 15) {
            val lower = input.text.lowercase()
            val hasSecurityTrigger = lower.contains("otp") || lower.contains("upi") ||
                                     lower.contains("pin") || lower.contains("kyc") ||
                                     lower.contains("sbi") || lower.contains("pan")
            if (!hasSecurityTrigger) return true
        }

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
// ThreatResultCache — 5-minute LRU result cache (0ms for repeat scans)
// ─────────────────────────────────────────────────────────────────────────────

internal class ThreatResultCache(private val ttlMs: Long = 5 * 60 * 1000L) {

    private val entries = LinkedHashMap<String, Pair<Long, ThreatResult>>(256, 0.75f, true)
    private val maxSize = 1000

    @Synchronized
    fun get(hash: String): ThreatResult? {
        val entry = entries[hash] ?: return null
        if (System.currentTimeMillis() - entry.first < ttlMs) {
            return entry.second
        }
        entries.remove(hash)
        return null
    }

    @Synchronized
    fun put(hash: String, result: ThreatResult) {
        entries[hash] = Pair(System.currentTimeMillis(), result)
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
     * Runs all 13 structural rules. Returns a list of matched rules and
     * a normalized score in [0, 1] (the max score of any matching rule).
     */
    fun evaluate(text: String, preExtractedUrls: List<String> = emptyList()): Pair<Float, List<RuleMatch>> {
        val lower = text.lowercase()
        val matched = mutableListOf<RuleMatch>()

        checkOtpTheft(lower)?.let { matched += it }
        checkUpiFraud(lower)?.let { matched += it }
        checkKycScam(lower)?.let { matched += it }
        checkPrizeFraud(lower)?.let { matched += it }
        checkFakeJob(lower)?.let { matched += it }
        checkPhishingLink(lower, text, preExtractedUrls)?.let { matched += it }
        checkLoanScam(lower)?.let { matched += it }
        checkQrScam(lower)?.let { matched += it }
        checkUtilityScam(lower, text)?.let { matched += it }
        checkDigitalArrest(lower)?.let { matched += it }
        checkMaliciousApk(lower)?.let { matched += it }
        checkTrafficChallan(lower)?.let { matched += it }
        checkSimScam(lower)?.let { matched += it }

        val score = matched.maxOfOrNull { it.score } ?: 0f
        return Pair(score, matched)
    }

    // ── Rule 1: OTP_THEFT (0.72–0.95) ────────────────────────────────────────
    //
    // KEY DISTINCTION:
    //   LEGITIMATE OTP: "Your OTP is 483921. Never share this with anyone."
    //   THEFT ATTEMPT:  "Send your OTP to our agent to keep account active."
    //
    // "Never share" / "do not share" are LEGITIMACY signals issued by real
    // services — they should REDUCE threat score, not increase it.
    // They belong to a negation list, NOT the urgency list.
    //
    private fun checkOtpTheft(lower: String): RuleMatch? {
        val hasOtp = lower.contains("otp") || lower.contains("passcode") ||
                     lower.contains("verification code") || lower.contains("one time password") ||
                     lower.contains("one-time password") || lower.contains("mpin") ||
                     (Regex("""\b\d{4,6}\b""").containsMatchIn(lower) && anyOf(lower, "code", "pin", "verify"))

        if (!hasOtp) return null

        // LEGITIMACY signals — presence means this is likely a genuine OTP delivery
        // These NEGATE the threat unless a counter-signal also exists
        val hasLegitimacyPhrase = anyOf(lower,
            "never share", "do not share", "don't share", "do not disclose",
            "don't disclose", "bank never asks", "never ask for otp",
            "not share", "valid for", "generated for", "one-time",
            "this otp is", "your otp is", "otp is valid",
            "kisi ke sath share na", "kisi ko na bataye", "kisi ko mat bataye",
            "share na kare", "mat share", "kisi se share na")

        // EXTERNAL REQUEST signals — someone else asking YOU to give them the OTP
        val hasExternalRequest = anyOf(lower,
            "share your otp", "share the otp", "send your otp", "send the otp",
            "provide your otp", "provide the otp", "give your otp", "give the otp",
            "tell your otp", "tell the otp", "forward your otp", "enter your otp on",
            "enter otp on", "submit your otp", "submit otp", "customer care",
            "agent", "executive", "our team", "helpline", "support team",
            "otp bhejiye", "otp bhej", "otp bataiye", "otp send kare",
            "otp share kare", "turant bhejiye")

        // URGENCY signals (genuine time-sensitive language WITHOUT requesting to share)
        val hasUrgency = anyOf(lower, "expire", "expir", "urgent", "turant",
            "jaldi", "abhi", "quickly", "hurry", "immediately")

        // GENERIC action words that could mean "enter on the legitimate site" OR "share with attacker"
        val hasAmbiguousAction = anyOf(lower, "enter", "submit", "confirm", "verify", "type", "input")

        return when {
            // HIGHEST RISK: externally requested with urgency
            hasExternalRequest && hasUrgency ->
                RuleMatch("OTP_THEFT", 0.95f,
                    "OTP requested by external party with urgency — classic OTP theft pattern")

            // HIGH RISK: externally requested (no urgency but someone is asking for the OTP)
            hasExternalRequest ->
                RuleMatch("OTP_THEFT", 0.93f,
                    "Someone asking you to share/send your OTP — never share OTP with anyone")

            // LEGITIMACY OVERRIDE: "never share" / "do not share" present AND no external request
            // → This looks like a real OTP delivery message
            hasLegitimacyPhrase && !hasExternalRequest ->
                null  // NOT a theft attempt — legitimate OTP delivery

            // MEDIUM RISK: OTP + urgency, no external request, no legitimacy phrase
            hasUrgency && !hasLegitimacyPhrase ->
                RuleMatch("OTP_THEFT", 0.72f,
                    "OTP mentioned with urgency — verify source before entering code")

            // LOW-MEDIUM RISK: OTP + ambiguous action only (e.g., "enter OTP to login")
            hasAmbiguousAction && !hasLegitimacyPhrase ->
                RuleMatch("OTP_THEFT", 0.55f,
                    "OTP entry requested — ensure you are on the official site/app")

            // OTP alone with no context — score low, could be legitimate
            else ->
                null  // OTP alone with no threat context is not flagged
        }
    }

    // ── Rule 2: UPI_FRAUD (0.88–0.92) ─────────────────────────────────────────
    private fun checkUpiFraud(lower: String): RuleMatch? {
        val hasUpi     = anyOf(lower, "upi", "bhim", "phonepe", "gpay", "google pay",
                                      "paytm", "phonepay", "upi id", "upi pin", "@ybl",
                                      "@oksbi", "@okaxis", "@okicici", "@paytm", "@apl")
        val hasAccount = anyOf(lower, "account", "wallet", "transaction", "transfer", "balance",
                                      "payment", "money", "amount", "refund", "cashback")
        val hasProblem = anyOf(lower, "blocked", "suspended", "failed", "hold", "freeze",
                                      "deactivated", "issue", "pending", "reversed", "declined",
                                      "unauthorized", "limit exceeded")
        val hasResolve = anyOf(lower, "verify", "update", "click", "link", "tap", "resolve",
                                      "reactivate", "confirm", "call", "contact", "customer care")
        val hasCollect = anyOf(lower, "collect request", "request money", "pay now", "accept")
        val isLegitNotification = anyOf(lower,
            "credited", "debited", "received", "sent to", "sent from",
            "recharge", "recharged", "renewed", "done", "successful",
            "completed", "paid", "plan activated", "kyc is verified")
        if (isLegitNotification && !hasProblem) return null

        return when {
            hasUpi && hasAccount && hasProblem && hasResolve -> RuleMatch("UPI_FRAUD", 0.92f,
                "UPI fraud: account problem + resolution action — classic UPI scam pattern")
            hasUpi && (hasProblem || hasResolve) -> RuleMatch("UPI_FRAUD", 0.90f,
                "UPI mentioned with account issue or resolution — potential UPI fraud")
            hasUpi && hasCollect -> RuleMatch("UPI_FRAUD", 0.88f,
                "UPI collect request detected — verify before accepting any payment requests")
            else -> null
        }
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

    // ── Rule 4: PRIZE_FRAUD (0.82–0.88) ──────────────────────────────────────
    private fun checkPrizeFraud(lower: String): RuleMatch? {
        val hasWon    = anyOf(lower, "won", "selected", "chosen", "congratulations",
                                     "winner", "lucky draw", "selected for prize",
                                     "you have been selected", "aapko mila", "jeet", "jeeta")
        val hasAmount = lower.contains("₹") || lower.contains("rs ") || lower.contains("rs.") ||
                        anyOf(lower, "lakh", "crore", "thousand rupee", "prize money", "reward",
                                     "gift", "voucher", "coupon", "free", "bonus")
        val hasClaim  = anyOf(lower, "click", "call", "contact", "visit", "claim", "collect",
                                     "redeem", "tap", "link", "register", "apply")
        return when {
            hasWon && hasAmount && hasClaim -> RuleMatch("PRIZE_FRAUD", 0.88f,
                "Prize/lottery win + amount + claim action — classic prize fraud")
            hasWon && (hasAmount || hasClaim) -> RuleMatch("PRIZE_FRAUD", 0.82f,
                "Prize/lottery win notification — likely fraudulent")
            else -> null
        }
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

    // ── Rule 8: QR_SCAM (0.90) ───────────────────────────────────────────────
    private fun checkQrScam(lower: String): RuleMatch? {
        val hasQr = anyOf(lower, "qr code", "qr scan", "scan qr", "scan this code",
                                 "scan kare", "scan karo", "barcode", "scan and pay")
        val hasPayment = anyOf(lower, "pay", "payment", "receive", "money", "refund",
                                      "cashback", "amount", "transfer", "collect")
        val hasDeception = anyOf(lower, "receive money", "refund", "cashback",
                                        "scan to receive", "scan to get", "credited",
                                        "will be sent", "will receive", "send you")
        return when {
            hasQr && hasDeception -> RuleMatch("QR_SCAM", 0.92f,
                "QR code + receive money claim — QR codes can ONLY debit money, never credit")
            hasQr && hasPayment -> RuleMatch("QR_SCAM", 0.90f,
                "QR code payment request — verify the source before scanning any QR code")
            else -> null
        }
    }

    // ── Rule 9: UTILITY_SCAM (0.88–0.92) ───────────────────────────────────
    private fun checkUtilityScam(lower: String, original: String): RuleMatch? {
        val hasUtility = anyOf(lower,
            "electricity", "power", "bijli", "electric", "discom", "power supply",
            "bescom", "tneb", "mseb", "jvnl", "uppcl", "dhbvn", "cesc", "wbsetcl",
            "bill amount", "electricity bill", "water bill", "gas bill")
        val hasDisconnection = anyOf(lower,
            "disconnect", "disconnected", "cutoff", "cut off", "kat di jayegi",
            "kat diya jayega", "band ho jayega", "light cut", "suspend", "tonight at")
        val isLegitBill = anyOf(lower,
            "bill generated", "paid successfully", "payment received", "receipt no",
            "transaction successful", "thank you for payment")
        if (isLegitBill && !hasDisconnection) return null

        val hasContactPrompt = anyOf(lower, "officer", "helpline", "contact", "call", "immediately") ||
                Regex("""\b[6-9]\d{9}\b""").containsMatchIn(original)

        return if (hasUtility && hasDisconnection && hasContactPrompt) {
            RuleMatch("UTILITY_SCAM", 0.92f,
                "Electricity/utility bill disconnection threat with contact prompt — classic utility fraud")
        } else null
    }

    // ── Rule 10: DIGITAL_ARREST (0.92–0.95) ─────────────────────────────────
    private fun checkDigitalArrest(lower: String): RuleMatch? {
        val hasAuthority = anyOf(lower,
            "cbi", "police", "cyber crime", "cyber cell", "crime branch", "ed",
            "enforcement directorate", "narcotics", "customs", "supreme court",
            "high court", "rbi investigation", "interpol", "customs officer")
        val hasThreat = anyOf(lower,
            "arrest", "warrant", "fir", "case registered", "illegal", "drugs",
            "passport seized", "contraband", "money laundering", "digital arrest",
            "frozen", "court summons", "penal code", "non-bailable")
        val hasAction = anyOf(lower,
            "call", "contact", "whatsapp", "skype", "appear", "immediate", "officer",
            "verify", "clearance")
        return if (hasAuthority && hasThreat && hasAction) {
            RuleMatch("DIGITAL_ARREST", 0.95f,
                "Fake law enforcement/arrest warrant or illegal parcel claim — digital arrest extortion")
        } else null
    }

    // ── Rule 11: MALICIOUS_APK (0.90–0.94) ──────────────────────────────────
    private fun checkMaliciousApk(lower: String): RuleMatch? {
        val hasApk = lower.contains(".apk") || lower.contains("download apk") ||
                lower.contains("install apk") || lower.contains("apk file")
        val hasContext = anyOf(lower,
            "update", "kyc", "reward", "challan", "yono", "bank", "refund", "card",
            "pm kisan", "bill", "urgent", "install", "download", "link")
        return if (hasApk && hasContext) {
            RuleMatch("MALICIOUS_APK", 0.93f,
                "Prompts to download/install an APK file from message — high-risk Android malware vector")
        } else null
    }

    // ── Rule 12: TRAFFIC_CHALLAN (0.85–0.90) ────────────────────────────────
    private fun checkTrafficChallan(lower: String): RuleMatch? {
        val hasChallan = anyOf(lower,
            "challan", "traffic violation", "e-challan", "echallan", "traffic police",
            "vehicle fine", "traffic fine")
        val hasDemand = anyOf(lower,
            "pending", "pay now", "court", "summons", "disposal", "immediate",
            "click to pay", "view challan", "within 24")
        val isOfficialParivahan = lower.contains("echallan.parivahan.gov.in")
        return if (hasChallan && hasDemand && !isOfficialParivahan) {
            RuleMatch("TRAFFIC_CHALLAN", 0.88f,
                "Traffic e-challan payment notice from untrusted source — verify on official Parivahan portal")
        } else null
    }

    // ── Rule 13: SIM_SCAM (0.86–0.90) ───────────────────────────────────────
    private fun checkSimScam(lower: String): RuleMatch? {
        val hasSim = anyOf(lower,
            "sim card", "esim", "e-sim", "5g upgrade", "sim block", "sim deactivate",
            "sim verification", "jio sim", "airtel sim", "vi sim")
        val hasThreat = anyOf(lower,
            "block", "deactivate", "suspend", "expire", "24 hour", "immediately",
            "call", "send sms", "update")
        return if (hasSim && hasThreat) {
            RuleMatch("SIM_SCAM", 0.88f,
                "SIM card deactivation or 5G upgrade threat — telcos never ask to call unknown numbers")
        } else null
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
        "within 48 hours", "turant", "abhi", "jaldi", "fauran",
        "time running out", "action required", "mandatory", "compulsory",
        "your account will be", "will be closed", "will be blocked",
        "will be suspended", "will be deactivated", "legal action",
        "tonight at", "cutoff time", "power cut", "kat di jayegi", "immediately contact"
    )
    private val IMPERSONATION_PHRASES = listOf(
        "dear customer", "dear user", "dear sir", "dear member",
        "this is from", "we are from", "reserve bank", "rbi",
        "income tax", "government of india", "police", "cyber cell",
        "customer care", "helpdesk", "support team", "security team",
        "your bank", "state bank", "hdfc", "icici", "axis bank",
        "electricity office", "electricity board", "traffic police",
        "customs department", "cbi officer", "sbi yono", "yono sbi"
    )
    private val FEAR_PHRASES = listOf(
        "legal action", "police complaint", "fir", "arrest",
        "court notice", "penalty", "fine", "warrant",
        "complaint filed", "case registered", "digital arrest",
        "drugs seized", "customs seized", "court summons",
        "power disconnection", "sim blocked", "non-bailable"
    )

    fun compute(text: String): Float {
        var score = 0f
        val lower = text.lowercase()

        // ALL CAPS words (URGENT, WARNING, IMPORTANT)
        val capsCount = CAPS_PATTERN.matcher(text).let { m ->
            var c = 0; while (m.find()) c++; c
        }
        if (capsCount >= 3) score += 0.3f
        else if (capsCount >= 1) score += 0.15f

        // Excessive exclamation marks
        val exclamCount = text.count { it == '!' }
        if (exclamCount > 5) score += 0.25f
        else if (exclamCount > 2) score += 0.15f

        // Urgency phrases (count how many match)
        val urgencyHits = URGENCY_PHRASES.count { lower.contains(it) }
        when {
            urgencyHits >= 3 -> score += 0.4f
            urgencyHits >= 2 -> score += 0.3f
            urgencyHits >= 1 -> score += 0.2f
        }

        // Impersonation (pretending to be authority/bank)
        val impersonationHits = IMPERSONATION_PHRASES.count { lower.contains(it) }
        if (impersonationHits >= 2) score += 0.3f
        else if (impersonationHits >= 1) score += 0.15f

        // Fear/threat tactics
        if (FEAR_PHRASES.any { lower.contains(it) }) score += 0.25f

        // Excessive URLs (scam messages often have 2+ links)
        val urlCount = text.split("http").size - 1
        if (urlCount >= 2) score += 0.15f

        // Phone number patterns (10-digit Indian numbers)
        if (Regex("""\b[6-9]\d{9}\b""").containsMatchIn(text)) score += 0.1f

        // Money symbols + amounts
        if (Regex("""[₹$]\s*[\d,]+""").containsMatchIn(text)) score += 0.1f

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
 * Ensemble weights (accuracy-tuned):
 *   0.45 × mlScore  +  0.20 × urlScore  +  0.15 × behaviorScore  +  0.20 × structuralScore
 *   + structural override (floor=0.55 when rule score ≥ 0.80)
 *   + multi-signal convergence bonus (+0.05–0.10 when 2–3+ signals agree)
 */
object UnifiedThreatEngine {

    private const val TAG = "SentinelX.UTE"

    // ── Ensemble weights (rebalanced for accuracy) ───────────────────────────
    // Structural rules are hand-crafted with high precision for Indian scam
    // patterns, so they deserve higher weight than before (was 5%, now 20%).
    // ML model carries 45% (reduced from 70%) since on-device DistilBERT
    // can miss regional scam patterns. URL risk stays important at 20%.
    // Behavioral signals raised to 15% for better urgency/pressure detection.
    private const val WEIGHT_ML         = 0.45f
    private const val WEIGHT_URL        = 0.20f
    private const val WEIGHT_BEHAVIOR   = 0.15f
    private const val WEIGHT_STRUCTURAL = 0.20f

    // ── Decision thresholds ───────────────────────────────────────────────
    private const val THRESHOLD_DANGER  = 0.65f
    private const val THRESHOLD_WARNING = 0.30f

    // ── Structural override: if a high-confidence rule fires, guarantee ─────
    // at minimum WARNING/DANGER level. This prevents the ML model from drowning
    // out reliable hand-crafted rules (e.g., OTP_THEFT at 0.95, DIGITAL_ARREST at 0.95).
    private const val STRUCTURAL_OVERRIDE_THRESHOLD = 0.75f  // Rule score to trigger override
    private const val STRUCTURAL_OVERRIDE_FLOOR     = 0.60f  // Minimum final score when override active

    @Volatile private var tokenizer: WordPieceTokenizer? = null
    private val lock = Any()
    private val resultCache = ThreatResultCache(ttlMs = 5 * 60 * 1000L)

    /**
     * Initialize the engine. Safe to call multiple times — idempotent.
     * Must be called once before [analyze], typically in Application.onCreate
     * or in the Service's onServiceConnected.
     */
    fun init(context: Context) {
        synchronized(lock) {
            if (tokenizer != null) return
            tokenizer = WordPieceTokenizer(context.applicationContext)
            try {
                TFLiteInferenceEngine.init(context.applicationContext)
            } catch (e: Exception) {
                Log.e(TAG, "⚠️ TFLite init failed in UnifiedThreatEngine — rule-only mode: ${e.message}")
            }
            Log.i(TAG, "✅ UnifiedThreatEngine initialised (mlAvailable=${TFLiteInferenceEngine.modelAvailable})")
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

        // ── Fast path: Cache hit for repeat scans (0ms O(1) latency) ─────────
        if (input.sourceContext == "overlay") {
            resultCache.get(textHash)?.let { cached ->
                Log.d(TAG, "⚡ Cache HIT [${input.sourceApp}] hash=${textHash.take(8)} level=${cached.level}")
                return cached
            }
        }

        // ── Fast path: safe context bypass (no ML needed) ────────────────────
        if (SafeContextDetector.shouldBypass(input)) {
            Log.d(TAG, "⚡ BYPASS [${input.sourceApp}] len=${input.text.length} hash=${textHash.take(8)}")
            val safeResult = ThreatResult(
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
            resultCache.put(textHash, safeResult)
            return safeResult
        }

        // ── Signal 1: ML model ────────────────────────────────────────────────
        val tokenized = tok.tokenize(input.text)
        val mlResult  = TFLiteInferenceEngine.runInference(tokenized.inputIds, tokenized.attentionMask)
        val mlScore   = mlResult?.scamProbability ?: 0f

        // ── Signal 2: URL analysis — canonical engine when flag ON ────────────
        val urlIntelResult: UrlIntelResult?
        val urlScore: Float
        if (NeuroHawkFlags.URL_INTELLIGENCE_ENABLED) {
            urlIntelResult = UrlIntelligenceEngine.analyzeText(input.text, input.urls)
            urlScore       = urlIntelResult.riskScore
            Log.d(TAG, "URL Intel: domain=${urlIntelResult.registeredDomain} " +
                "imp=${urlIntelResult.impersonationSuspected} typo=${urlIntelResult.typosquattingDetected} " +
                "score=%.3f".format(urlScore))
        } else {
            urlIntelResult = null
            urlScore       = UrlStructureAnalyzer.compute(input.text, input.urls)
        }

        // ── Signal 3: Behavioral signals ──────────────────────────────────────
        val behaviorScore = BehavioralSignalAnalyzer.compute(input.text)

        // ── Signal 4: Structural co-occurrence rules ───────────────────────────
        val (structuralScore, matchedRules) = StructuralRuleEngine.evaluate(input.text, input.urls)

        // ── Dynamic weighted ensemble fusion ─────────────────────────────────
        val hasUrl = input.urls.isNotEmpty() || urlScore > 0f
        val mlAvailable = TFLiteInferenceEngine.modelAvailable && mlResult != null

        // Dynamically compute ensemble weights based on available modalities
        // Guarantees sum of weights is 1.00 so absent signals never drag score to zero
        val (wMl, wUrl, wBeh, wStr) = when {
            mlAvailable && hasUrl  -> listOf(0.45f, 0.20f, 0.15f, 0.20f)
            mlAvailable && !hasUrl -> listOf(0.55f, 0.00f, 0.20f, 0.25f)
            !mlAvailable && hasUrl -> listOf(0.00f, 0.35f, 0.25f, 0.40f)
            else                   -> listOf(0.00f, 0.00f, 0.30f, 0.70f)
        }

        var rawScore = (
            wMl  * mlScore         +
            wUrl * urlScore        +
            wBeh * behaviorScore   +
            wStr * structuralScore
        ).coerceIn(0f, 1f)

        // ── Structural override: high-confidence rules guarantee min score ───
        // If a structural rule scored >= 0.75 (e.g., OTP_THEFT at 0.95, UTILITY_SCAM at 0.92,
        // DIGITAL_ARREST at 0.95), ensure the final score is at least STRUCTURAL_OVERRIDE_FLOOR.
        if (structuralScore >= STRUCTURAL_OVERRIDE_THRESHOLD && rawScore < STRUCTURAL_OVERRIDE_FLOOR) {
            Log.d(TAG, "⚡ Structural override: str=${structuralScore} -> floor=$STRUCTURAL_OVERRIDE_FLOOR")
            rawScore = maxOf(rawScore, STRUCTURAL_OVERRIDE_FLOOR + (structuralScore - STRUCTURAL_OVERRIDE_THRESHOLD) * 0.4f)
                .coerceAtMost(1f)
        }

        // ── Multi-signal convergence bonus ───────────────────────────────────
        // When multiple independent signals agree, confidence should be higher
        val activeSignals = listOf(
            (mlAvailable && mlScore >= 0.3f),
            (hasUrl && urlScore >= 0.3f),
            behaviorScore >= 0.3f,
            structuralScore >= 0.5f
        ).count { it }
        if (activeSignals >= 3) {
            rawScore = (rawScore + 0.10f).coerceAtMost(1f)
        } else if (activeSignals >= 2 && rawScore >= 0.25f) {
            rawScore = (rawScore + 0.05f).coerceAtMost(1f)
        }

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

        val threatResult = ThreatResult(
            level            = level,
            finalScore       = rawScore,
            mlScore          = mlScore,
            urlScore         = urlScore,
            behaviorScore    = behaviorScore,
            structuralScore  = structuralScore,
            triggeredRules   = triggeredRules,
            processingTimeMs = elapsed,
            textHash         = textHash,
            urlIntelResult   = urlIntelResult,
        )
        resultCache.put(textHash, threatResult)
        return threatResult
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
