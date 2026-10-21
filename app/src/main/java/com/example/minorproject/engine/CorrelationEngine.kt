package com.example.minorproject.engine

import android.util.Log
import com.example.minorproject.ml.ThreatLevel

// ─────────────────────────────────────────────────────────────────────────────
//  NeuroHawk Event Correlation Engine — Phase 4
//  =============================================
//  Groups ThreatResult events into Incidents when the same attack pattern
//  appears across multiple apps or messages within a time window.
//
//  This addresses the "cross-app attack" vector:
//    1. Attacker sends SMS with phone number
//    2. Then sends WhatsApp message referencing same amount
//    3. Both from different source apps — individual scans miss the correlation
//
//  Rules:
//    - Same fingerprint (hash of amount + keyword combo) within 15min → RELATED
//    - Same phone number or UPI ID across apps within 30min → CROSS_APP
//    - Same URL or domain across 2+ messages → URL_CAMPAIGN
//
//  Flag: NeuroHawkFlags.CORRELATION_ENGINE_ENABLED
//  When OFF: events stored independently (existing behavior)
//  When ON:  each analyze() result is checked for correlation
//
//  NOT persisted to Room — in-memory only (clears on restart).
//  Room persistence is Phase 4B (out of scope for this PR).
// ─────────────────────────────────────────────────────────────────────────────

private const val COR_TAG = "SentinelX.Correlation"

// ─── Data Types ─────────────────────────────────────────────────────────────

enum class IncidentType {
    STANDALONE,      // Single event, no correlation found
    RELATED,         // Same fingerprint seen recently
    CROSS_APP,       // Same attack vectors across different source apps
    URL_CAMPAIGN,    // Same URL/domain across multiple messages
    ESCALATION,      // Score increasing over time — attacker adjusting
}

data class ThreatEvent(
    val id: Long = System.currentTimeMillis(),
    val threatResult: ThreatResult,
    val sourceApp: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val fingerprint: String,   // hash of extracted entities (amounts, UPI IDs, phone numbers)
    val extractedDomain: String = "",
    val extractedPhone: String = "",
    val extractedUpiId: String = "",
    val extractedAmount: String = "",
)

data class IncidentReport(
    val type: IncidentType,
    val eventCount: Int,
    val sourceApps: List<String>,
    val timespanMs: Long,
    val correlationRationale: String,
    val escalationDetected: Boolean,
    val combinedRiskScore: Float,   // max of correlated scores
    val relatedEvents: List<ThreatEvent>,
)

// ─── Engine ──────────────────────────────────────────────────────────────────

object CorrelationEngine {

    private const val RELATED_WINDOW_MS     = 15 * 60 * 1000L  // 15 minutes
    private const val CROSS_APP_WINDOW_MS   = 30 * 60 * 1000L  // 30 minutes
    private const val MAX_EVENTS_IN_MEMORY  = 200               // rolling window

    // Rolling in-memory event store (not persisted)
    private val events = ArrayDeque<ThreatEvent>(MAX_EVENTS_IN_MEMORY)
    private val lock   = Any()

    // Patterns for entity extraction
    private val PHONE_PATTERN  = Regex("""(?:^|\D)(\d{10})(?:\D|$)""")
    private val UPI_PATTERN    = Regex("""[\w.\-+]+@(?:upi|ybl|okaxis|okicici|okhdfcbank|oksbi|paytm|ibl|axisb|barodampay|cnrb|federal|idbi|indus|kvb|rbl|sib|tmb|uco|union|vijaya)""", RegexOption.IGNORE_CASE)
    private val AMOUNT_PATTERN = Regex("""(?:₹|Rs\.?|INR)\s*([0-9,]+)""")
    private val URL_PATTERN    = Regex("""https?://([^\s/]+)""")

    /**
     * Process a new analysis result. Returns an IncidentReport describing
     * whether this event is standalone or correlated with recent events.
     * Safe to call from any thread.
     */
    fun process(
        result: ThreatResult,
        sourceApp: String,
        text: String,
        preComputedDomain: String = "",
    ): IncidentReport {
        if (!NeuroHawkFlags.CORRELATION_ENGINE_ENABLED) {
            return IncidentReport(
                type                  = IncidentType.STANDALONE,
                eventCount            = 1,
                sourceApps            = listOf(sourceApp),
                timespanMs            = 0L,
                correlationRationale  = "Correlation engine disabled (NeuroHawkFlags.CORRELATION_ENGINE_ENABLED=false)",
                escalationDetected    = false,
                combinedRiskScore     = result.finalScore,
                relatedEvents         = emptyList(),
            )
        }

        val entities = extractEntities(text)
        val fingerprint = buildFingerprint(entities)
        val domain = preComputedDomain.ifEmpty { extractDomain(text) }

        val event = ThreatEvent(
            threatResult  = result,
            sourceApp     = sourceApp,
            text          = text.take(120),
            fingerprint   = fingerprint,
            extractedDomain = domain,
            extractedPhone  = entities.phone,
            extractedUpiId  = entities.upiId,
            extractedAmount = entities.amount,
        )

        val report: IncidentReport
        synchronized(lock) {
            // Trim old events
            val now = System.currentTimeMillis()
            while (events.isNotEmpty() && now - events.first().timestamp > CROSS_APP_WINDOW_MS * 2) {
                events.removeFirst()
            }
            while (events.size >= MAX_EVENTS_IN_MEMORY) {
                events.removeFirst()
            }

            report = correlate(event, events.toList())
            events.addLast(event)
        }

        Log.d(COR_TAG, "Event [${sourceApp}] fp=${fingerprint.take(8)} → ${report.type} (${report.correlationRationale})")
        return report
    }

    // ── Correlation logic ────────────────────────────────────────────────────

    private fun correlate(event: ThreatEvent, history: List<ThreatEvent>): IncidentReport {
        val now = event.timestamp

        // Look for cross-app attacks: same phone/UPI/amount in different app within 30min
        if (event.extractedPhone.isNotEmpty() || event.extractedUpiId.isNotEmpty()) {
            val crossApp = history.filter { h ->
                now - h.timestamp <= CROSS_APP_WINDOW_MS &&
                h.sourceApp != event.sourceApp &&
                (
                    (event.extractedPhone.isNotEmpty() && event.extractedPhone == h.extractedPhone) ||
                    (event.extractedUpiId.isNotEmpty() && event.extractedUpiId == h.extractedUpiId)
                ) &&
                h.threatResult.finalScore >= 0.25f
            }
            if (crossApp.isNotEmpty()) {
                val all = crossApp + event
                return buildReport(event, all, IncidentType.CROSS_APP,
                    "Same ${if (event.extractedUpiId.isNotEmpty()) "UPI ID" else "phone number"} " +
                    "appeared in ${crossApp.first().sourceApp} and ${event.sourceApp} within 30min")
            }
        }

        // URL campaign: same domain in 2+ messages within 30min
        if (event.extractedDomain.isNotEmpty()) {
            val urlMatches = history.filter { h ->
                now - h.timestamp <= CROSS_APP_WINDOW_MS &&
                h.extractedDomain == event.extractedDomain &&
                h.extractedDomain.isNotEmpty() &&
                h.threatResult.finalScore >= 0.20f
            }
            if (urlMatches.isNotEmpty()) {
                val all = urlMatches + event
                return buildReport(event, all, IncidentType.URL_CAMPAIGN,
                    "Domain '${event.extractedDomain}' appeared in ${all.size} messages")
            }
        }

        // Related: same fingerprint within 15min
        if (event.fingerprint.isNotEmpty()) {
            val related = history.filter { h ->
                now - h.timestamp <= RELATED_WINDOW_MS &&
                h.fingerprint == event.fingerprint &&
                h.fingerprint.isNotEmpty()
            }
            if (related.isNotEmpty()) {
                val all = related + event
                // Check for escalation: is this score higher than previous?
                val escalation = all.zipWithNext().any { (a, b) -> b.threatResult.finalScore > a.threatResult.finalScore + 0.10f }
                return buildReport(event, all,
                    if (escalation) IncidentType.ESCALATION else IncidentType.RELATED,
                    "Same pattern fingerprint seen ${all.size} times in 15min" +
                    if (escalation) " with increasing risk score" else "")
            }
        }

        return IncidentReport(
            type                 = IncidentType.STANDALONE,
            eventCount           = 1,
            sourceApps           = listOf(event.sourceApp),
            timespanMs           = 0L,
            correlationRationale = "No correlation found in recent history",
            escalationDetected   = false,
            combinedRiskScore    = event.threatResult.finalScore,
            relatedEvents        = emptyList(),
        )
    }

    private fun buildReport(
        event: ThreatEvent,
        all: List<ThreatEvent>,
        type: IncidentType,
        rationale: String,
    ): IncidentReport {
        val sorted = all.sortedBy { it.timestamp }
        val timespan = if (sorted.size >= 2) sorted.last().timestamp - sorted.first().timestamp else 0L
        val escalation = sorted.zipWithNext().any { (a, b) ->
            b.threatResult.finalScore > a.threatResult.finalScore + 0.10f
        }
        return IncidentReport(
            type                 = type,
            eventCount           = all.size,
            sourceApps           = all.map { it.sourceApp }.distinct(),
            timespanMs           = timespan,
            correlationRationale = rationale,
            escalationDetected   = escalation,
            combinedRiskScore    = all.maxOf { it.threatResult.finalScore },
            relatedEvents        = sorted,
        )
    }

    // ── Entity extraction ────────────────────────────────────────────────────

    data class Entities(val phone: String, val upiId: String, val amount: String)

    private fun extractEntities(text: String): Entities {
        val phone  = PHONE_PATTERN.find(text)?.groupValues?.getOrNull(1) ?: ""
        val upiId  = UPI_PATTERN.find(text)?.value?.lowercase() ?: ""
        val amount = AMOUNT_PATTERN.find(text)?.groupValues?.getOrNull(1)?.replace(",", "") ?: ""
        return Entities(phone, upiId, amount)
    }

    private fun buildFingerprint(e: Entities): String {
        val parts = listOfNotNull(
            e.amount.ifEmpty { null },
            e.phone.ifEmpty { null },
            e.upiId.ifEmpty { null },
        )
        return if (parts.isEmpty()) "" else parts.sorted().joinToString("|")
    }

    private fun extractDomain(text: String): String =
        URL_PATTERN.find(text)?.groupValues?.getOrNull(1)?.lowercase()?.trim() ?: ""

    /** Clear event history — for use in tests or when user logs out */
    fun clearHistory() {
        synchronized(lock) { events.clear() }
        Log.d(COR_TAG, "Event history cleared")
    }
}
