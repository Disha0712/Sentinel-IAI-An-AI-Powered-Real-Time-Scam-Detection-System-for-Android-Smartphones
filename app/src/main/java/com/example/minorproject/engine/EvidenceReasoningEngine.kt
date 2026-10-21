package com.example.minorproject.engine

import android.util.Log
import com.example.minorproject.ml.ThreatLevel

// ─────────────────────────────────────────────────────────────────────────────
//  NeuroHawk Evidence Reasoning Engine — Phase 5
//  ==============================================
//  Wraps a ThreatResult and URL intel result into a structured three-layer
//  evidence report: OBSERVED → INFERRED → ASSESSMENT.
//
//  Rules:
//   - OBSERVED:  what the system actually measured (scores, URLs, rules fired)
//   - INFERRED:  what those observations suggest (not fabricated — derived only)
//   - ASSESSMENT: risk level + confidence, with confidence tied to actual signals
//
//  Confidence computation:
//   - High confidence requires >= 2 independent signals agreeing
//   - A single ML score does NOT produce high confidence (model FPR 88%)
//   - Structural rule match + ML agreement → high confidence
//   - URL impersonation + structural rule → high confidence
//   - Confidence is DISTINCT from risk score (low risk can be high-confidence)
//
//  Flag: NeuroHawkFlags.EVIDENCE_REASONING_ENABLED
//  When OFF: callers use ThreatResult directly (unchanged behavior)
//  When ON:  EvidenceReport wraps ThreatResult for richer UI display
// ─────────────────────────────────────────────────────────────────────────────

private const val EVIDENCE_TAG = "SentinelX.Evidence"

// ─── Evidence Layer Types ──────────────────────────────────────────────────

enum class ConfidenceLevel {
    /** Multiple independent signals agree — high trust in the assessment */
    HIGH,
    /** One or two signals, some agreement */
    MODERATE,
    /** Single signal or low-score detection */
    LOW,
    /** No meaningful signals — assessment is uncertain */
    UNCERTAIN
}

data class ObservedFact(
    val signal: String,          // which signal produced this (ML / URL / BEHAVIORAL / STRUCTURAL)
    val measurement: String,     // what was measured, human-readable
    val value: Float,            // numeric value (0–1)
    val isAvailable: Boolean = true, // false if signal couldn't run
)

data class InferredFinding(
    val finding: String,         // what the observation suggests
    val strength: Float,         // 0–1 how strongly this is inferred
    val basedOn: List<String>,   // which ObservedFact.signal(s) this comes from
)

data class EvidenceReport(
    /** Layer 1: what the system actually measured */
    val observed: List<ObservedFact>,

    /** Layer 2: what those measurements suggest */
    val inferred: List<InferredFinding>,

    /** Layer 3: final assessment */
    val riskLevel: ThreatLevel,
    val riskScore: Float,
    val confidence: ConfidenceLevel,
    val confidenceRationale: String,

    /** Summary for overlay/notification (1-2 sentences max) */
    val headline: String,

    /** Structured sub-bullets for expanded UI */
    val bullets: List<String>,

    /** Source: the underlying ThreatResult */
    val sourceResult: ThreatResult,

    /** URL intel if available */
    val urlIntel: UrlIntelResult? = null,
)

// ─── Engine ───────────────────────────────────────────────────────────────

object EvidenceReasoningEngine {

    /**
     * Produce a three-layer EvidenceReport from a ThreatResult + optional URL intel.
     * Safe to call from any thread. Never throws — returns a degraded report on error.
     */
    fun reason(
        result: ThreatResult,
        urlIntel: UrlIntelResult? = null,
        inputText: String = "",
    ): EvidenceReport {
        return try {
            buildReport(result, urlIntel, inputText)
        } catch (e: Exception) {
            Log.e(EVIDENCE_TAG, "EvidenceReasoningEngine failed: ${e.message}", e)
            degradedReport(result)
        }
    }

    // ── Internal builder ────────────────────────────────────────────────────

    private fun buildReport(
        r: ThreatResult,
        url: UrlIntelResult?,
        text: String,
    ): EvidenceReport {

        // ── Layer 1: OBSERVED ───────────────────────────────────────────────
        val observed = mutableListOf<ObservedFact>()

        observed += ObservedFact(
            signal      = "ML",
            measurement = "AI model scam probability: ${pct(r.mlScore)}%",
            value       = r.mlScore,
            isAvailable = r.mlScore > 0f || r.processingTimeMs > 0,
        )

        observed += ObservedFact(
            signal      = "URL",
            measurement = if (url != null)
                "URL risk: ${pct(r.urlScore)}% — domain: ${url.registeredDomain.ifEmpty { "none" }}"
            else if (r.urlScore > 0f)
                "URL risk: ${pct(r.urlScore)}% (structural analysis)"
            else
                "No URLs found in message",
            value       = r.urlScore,
            isAvailable = true,
        )

        observed += ObservedFact(
            signal      = "BEHAVIORAL",
            measurement = if (r.behaviorScore >= 0.3f)
                "Behavioral pressure signals: ${pct(r.behaviorScore)}% (urgency, caps, exclamations)"
            else
                "No significant behavioral pressure signals",
            value       = r.behaviorScore,
            isAvailable = true,
        )

        observed += ObservedFact(
            signal      = "STRUCTURAL",
            measurement = if (r.triggeredRules.isNotEmpty() && r.structuralScore >= 0.5f)
                "Pattern rules matched: ${r.triggeredRules.filter { it.isNotEmpty() && !it.startsWith("AI") && !it.startsWith("Multiple") }.take(2).joinToString("; ")}"
            else
                "No high-confidence pattern rules matched",
            value       = r.structuralScore,
            isAvailable = true,
        )

        if (url != null) {
            url.observed.take(3).forEach { obs ->
                observed += ObservedFact(
                    signal      = "URL_INTEL",
                    measurement = obs,
                    value       = url.riskScore,
                    isAvailable = true,
                )
            }
        }

        // ── Layer 2: INFERRED ───────────────────────────────────────────────
        val inferred = mutableListOf<InferredFinding>()

        // ML inference
        when {
            r.mlScore >= 0.85f -> inferred += InferredFinding(
                finding  = "AI model is highly confident this message matches scam patterns it was trained on",
                strength = r.mlScore,
                basedOn  = listOf("ML"),
            )
            r.mlScore >= 0.5f -> inferred += InferredFinding(
                finding  = "AI model sees moderate scam indicators — corroboration from other signals needed",
                strength = r.mlScore,
                basedOn  = listOf("ML"),
            )
            r.mlScore >= 0.3f -> inferred += InferredFinding(
                finding  = "AI model sees weak scam indicators — low confidence on ML alone",
                strength = r.mlScore,
                basedOn  = listOf("ML"),
            )
        }

        // URL inference
        if (url != null) {
            if (url.impersonationSuspected) {
                inferred += InferredFinding(
                    finding  = "Domain impersonates a known brand — link is likely fraudulent",
                    strength = 0.90f,
                    basedOn  = listOf("URL", "URL_INTEL"),
                )
            }
            if (url.typosquattingDetected) {
                inferred += InferredFinding(
                    finding  = "Domain is visually similar to an official domain — possible typosquatting",
                    strength = 0.80f,
                    basedOn  = listOf("URL", "URL_INTEL"),
                )
            }
            if (url.domainVerification == DomainVerificationState.OFFICIAL_VERIFIED && !url.impersonationSuspected) {
                inferred += InferredFinding(
                    finding  = "Link domain is verified official — URL itself is not suspicious",
                    strength = 0.85f,
                    basedOn  = listOf("URL_INTEL"),
                )
            }
            url.inferred.take(2).forEach { inf ->
                inferred += InferredFinding(
                    finding  = inf,
                    strength = url.riskScore,
                    basedOn  = listOf("URL_INTEL"),
                )
            }
        }

        // Behavioral inference
        if (r.behaviorScore >= 0.6f) {
            inferred += InferredFinding(
                finding  = "Message uses multiple pressure tactics — designed to override careful thinking",
                strength = r.behaviorScore,
                basedOn  = listOf("BEHAVIORAL"),
            )
        } else if (r.behaviorScore >= 0.3f) {
            inferred += InferredFinding(
                finding  = "Urgency language present — verify before acting",
                strength = r.behaviorScore,
                basedOn  = listOf("BEHAVIORAL"),
            )
        }

        // Structural inference
        if (r.structuralScore >= 0.8f) {
            inferred += InferredFinding(
                finding  = "Message matches high-confidence scam pattern (OTP theft / KYC scam / UPI fraud)",
                strength = r.structuralScore,
                basedOn  = listOf("STRUCTURAL"),
            )
        }

        // Multi-signal convergence
        val activeSignals = listOf(
            r.mlScore >= 0.5f,
            r.urlScore >= 0.3f,
            r.behaviorScore >= 0.3f,
            r.structuralScore >= 0.5f,
            url?.impersonationSuspected == true,
        ).count { it }

        if (activeSignals >= 3) {
            inferred += InferredFinding(
                finding  = "$activeSignals independent signals agree — this is very likely a scam",
                strength = minOf(r.finalScore + 0.1f, 1.0f),
                basedOn  = listOf("ML", "URL", "BEHAVIORAL", "STRUCTURAL"),
            )
        }

        // ── Layer 3: ASSESSMENT ─────────────────────────────────────────────
        val confidence = computeConfidence(r, url, activeSignals)
        val confidenceRationale = buildConfidenceRationale(r, url, activeSignals, confidence)
        val headline   = buildHeadline(r, url, confidence)
        val bullets    = buildBullets(r, url, inferred)

        return EvidenceReport(
            observed             = observed,
            inferred             = inferred.sortedByDescending { it.strength },
            riskLevel            = r.level,
            riskScore            = r.finalScore,
            confidence           = confidence,
            confidenceRationale  = confidenceRationale,
            headline             = headline,
            bullets              = bullets,
            sourceResult         = r,
            urlIntel             = url,
        )
    }

    // ── Confidence computation ──────────────────────────────────────────────

    private fun computeConfidence(
        r: ThreatResult,
        url: UrlIntelResult?,
        activeSignals: Int,
    ): ConfidenceLevel {
        // Safe: either genuinely scored low, or safe-context bypassed
        if (r.level == ThreatLevel.SAFE && r.finalScore < 0.20f) {
            return if (activeSignals == 0) ConfidenceLevel.HIGH else ConfidenceLevel.MODERATE
        }

        // High-confidence structural rule: OTP_THEFT / KYC_SCAM / UPI_FRAUD at 0.80+
        if (r.structuralScore >= 0.80f && r.finalScore >= 0.55f) return ConfidenceLevel.HIGH

        // URL impersonation confirmed
        if (url?.impersonationSuspected == true && r.finalScore >= 0.50f) return ConfidenceLevel.HIGH

        // Multiple signals agree
        if (activeSignals >= 3) return ConfidenceLevel.HIGH
        if (activeSignals >= 2 && r.finalScore >= 0.45f) return ConfidenceLevel.MODERATE

        // ML-only — inherently uncertain (88% FPR on current model)
        if (activeSignals <= 1 && r.structuralScore < 0.5f && (url?.impersonationSuspected != true)) {
            return ConfidenceLevel.LOW
        }

        return ConfidenceLevel.MODERATE
    }

    private fun buildConfidenceRationale(
        r: ThreatResult,
        url: UrlIntelResult?,
        activeSignals: Int,
        confidence: ConfidenceLevel,
    ): String = when (confidence) {
        ConfidenceLevel.HIGH -> when {
            r.structuralScore >= 0.80f ->
                "High: structural pattern rule matched with score ${pct(r.structuralScore)}%"
            url?.impersonationSuspected == true ->
                "High: domain impersonation confirmed by URL intelligence"
            else ->
                "High: $activeSignals independent signals agree"
        }
        ConfidenceLevel.MODERATE ->
            "Moderate: $activeSignals signals active — some uncertainty remains"
        ConfidenceLevel.LOW ->
            "Low: ML model is primary signal (88% false positive rate at current calibration)"
        ConfidenceLevel.UNCERTAIN ->
            "Uncertain: insufficient signal evidence"
    }

    // ── Text builders ───────────────────────────────────────────────────────

    private fun buildHeadline(
        r: ThreatResult,
        url: UrlIntelResult?,
        confidence: ConfidenceLevel,
    ): String = when (r.level) {
        ThreatLevel.DANGER -> when {
            url?.impersonationSuspected == true ->
                "⚠️ Phishing link detected — domain impersonates ${url.registeredDomain}"
            r.structuralScore >= 0.80f ->
                "⚠️ Scam pattern detected with high confidence"
            else ->
                "⚠️ High-risk message — ${pct(r.finalScore)}% scam probability"
        }
        ThreatLevel.WARNING -> when (confidence) {
            ConfidenceLevel.LOW ->
                "⚡ Potential risk detected — low confidence, verify independently"
            else ->
                "⚡ Suspicious message — ${pct(r.finalScore)}% risk score"
        }
        ThreatLevel.SAFE ->
            "✅ Message appears safe — no significant threat signals"
    }

    private fun buildBullets(
        r: ThreatResult,
        url: UrlIntelResult?,
        inferred: List<InferredFinding>,
    ): List<String> {
        val bullets = mutableListOf<String>()
        inferred.filter { it.strength >= 0.3f }.take(4).forEach { bullets += "• ${it.finding}" }
        if (r.level == ThreatLevel.SAFE) {
            if (r.mlScore < 0.3f) bullets += "• AI model sees no scam patterns"
            if (r.urlScore < 0.1f) bullets += "• No suspicious links found"
        }
        return bullets.take(5)
    }

    // ── Fallback for errors ─────────────────────────────────────────────────

    private fun degradedReport(r: ThreatResult) = EvidenceReport(
        observed            = listOf(ObservedFact("ENGINE", "Evidence reasoning failed — raw score: ${pct(r.finalScore)}%", r.finalScore)),
        inferred            = emptyList(),
        riskLevel           = r.level,
        riskScore           = r.finalScore,
        confidence          = ConfidenceLevel.UNCERTAIN,
        confidenceRationale = "Evidence reasoning engine encountered an error",
        headline            = "${r.level.name}: ${pct(r.finalScore)}% risk",
        bullets             = r.triggeredRules.take(3).map { "• $it" },
        sourceResult        = r,
        urlIntel            = null,
    )

    private fun pct(v: Float) = (v * 100).toInt()
}
