package com.example.minorproject

import com.example.minorproject.engine.*
import com.example.minorproject.ml.ThreatLevel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CorrelationAndEvidenceTest {

    @Before
    fun setUp() {
        NeuroHawkFlags.CORRELATION_ENGINE_ENABLED = true
        NeuroHawkFlags.EVIDENCE_REASONING_ENABLED = true
    }

    private fun mockThreatResult(
        score: Float,
        level: ThreatLevel,
        rules: List<String> = emptyList(),
        urlScore: Float = 0f,
        mlScore: Float = score
    ): ThreatResult {
        return ThreatResult(
            level = level,
            finalScore = score,
            mlScore = mlScore,
            urlScore = urlScore,
            behaviorScore = 0f,
            structuralScore = if (rules.isNotEmpty()) score else 0f,
            triggeredRules = rules,
            processingTimeMs = 10L,
            textHash = "abc123hash",
            urlIntelResult = null
        )
    }

    @Test
    fun testCorrelationStandaloneEvent() {
        val result = mockThreatResult(0.35f, ThreatLevel.WARNING)
        val report = CorrelationEngine.process(
            result = result,
            sourceApp = "com.whatsapp",
            text = "Hello, your order 98721 is on the way."
        )
        assertEquals(IncidentType.STANDALONE, report.type)
        assertEquals(1, report.eventCount)
    }

    @Test
    fun testCorrelationCrossAppAttack() {
        val res1 = mockThreatResult(0.85f, ThreatLevel.DANGER, listOf("UPI_FRAUD"))
        val res2 = mockThreatResult(0.88f, ThreatLevel.DANGER, listOf("UPI_FRAUD"))

        val sharedUpiText = "Please pay Rs 5,000 to fraudster@ybl immediately to unblock your account."

        // Message 1 via SMS
        val report1 = CorrelationEngine.process(
            result = res1,
            sourceApp = "com.google.android.apps.messaging",
            text = sharedUpiText
        )

        // Message 2 via WhatsApp with same UPI ID
        val report2 = CorrelationEngine.process(
            result = res2,
            sourceApp = "com.whatsapp",
            text = sharedUpiText
        )

        assertEquals(IncidentType.CROSS_APP, report2.type)
        assertTrue("Source apps should contain both SMS and WhatsApp",
            report2.sourceApps.contains("com.google.android.apps.messaging") &&
            report2.sourceApps.contains("com.whatsapp"))
    }

    @Test
    fun testCorrelationUrlCampaign() {
        val res1 = mockThreatResult(0.75f, ThreatLevel.DANGER, listOf("PHISHING_LINK"))
        val res2 = mockThreatResult(0.80f, ThreatLevel.DANGER, listOf("PHISHING_LINK"))

        val domain = "phishingsite.xyz"
        val text1 = "Update your KYC at https://$domain/login"
        val text2 = "Urgent: login at https://$domain/verify to avoid block"

        CorrelationEngine.process(result = res1, sourceApp = "com.whatsapp", text = text1, preComputedDomain = domain)
        val report2 = CorrelationEngine.process(result = res2, sourceApp = "com.whatsapp", text = text2, preComputedDomain = domain)

        assertEquals(IncidentType.URL_CAMPAIGN, report2.type)
        assertTrue(report2.correlationRationale.contains(domain))
    }

    @Test
    fun testEvidenceReasoningHighConfidenceAgreement() {
        // Both ML (0.90) and Structural rule agree on danger
        val result = mockThreatResult(
            score = 0.92f,
            level = ThreatLevel.DANGER,
            rules = listOf("OTP_THEFT"),
            mlScore = 0.90f
        )
        val report = EvidenceReasoningEngine.reason(
            result = result,
            inputText = "Send your OTP to keep your bank account active."
        )

        assertEquals(ThreatLevel.DANGER, report.riskLevel)
        assertEquals(ConfidenceLevel.HIGH, report.confidence)
        assertTrue("Report must contain observed facts", report.observed.isNotEmpty())
        assertTrue("Report must contain inferred findings", report.inferred.isNotEmpty())
    }

    @Test
    fun testEvidenceReasoningLowConfidenceSingleSignal() {
        // Only ML score, no structural rules, no URL
        val result = mockThreatResult(
            score = 0.55f,
            level = ThreatLevel.WARNING,
            rules = emptyList(),
            mlScore = 0.55f
        )
        val report = EvidenceReasoningEngine.reason(
            result = result,
            inputText = "Some slightly unusual message."
        )

        assertEquals(ThreatLevel.WARNING, report.riskLevel)
        // Single signal should not produce HIGH confidence
        assertNotEquals(ConfidenceLevel.HIGH, report.confidence)
    }

    @Test
    fun testEvidenceReasoningSafeMessage() {
        val result = mockThreatResult(
            score = 0.05f,
            level = ThreatLevel.SAFE,
            rules = emptyList(),
            mlScore = 0.05f
        )
        val report = EvidenceReasoningEngine.reason(
            result = result,
            inputText = "Dinner tonight at 8pm?"
        )

        assertEquals(ThreatLevel.SAFE, report.riskLevel)
        assertTrue(report.riskScore < 0.30f)
    }
}
