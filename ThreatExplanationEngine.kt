package com.example.minorproject.threat

object ThreatExplanationEngine {

    fun explain(mlProb: Float, urlRisk: Float, otpRisk: Float, behaviorRisk: Float, finalScore: Float): List<String> {
        val reasons = mutableListOf<Pair<Float, String>>()
        when {
            mlProb >= 0.85f -> reasons += mlProb to "AI model highly confident scam (" + pct(mlProb) + "%)"
            mlProb >= 0.60f -> reasons += mlProb to "AI model flagged suspicious patterns (" + pct(mlProb) + "%)"
            mlProb >= 0.35f -> reasons += mlProb to "AI model detected mild scam indicators"
        }
        when {
            urlRisk >= 0.80f -> reasons += urlRisk to "Dangerous link: IP address or known phishing domain"
            urlRisk >= 0.55f -> reasons += urlRisk to "Suspicious shortened or obfuscated link found"
            urlRisk >= 0.20f -> reasons += urlRisk to "Potentially unsafe link in message"
        }
        when {
            otpRisk >= 1.0f  -> reasons += otpRisk to "OTP requested in phishing context - never share with anyone"
            otpRisk >= 0.50f -> reasons += otpRisk to "One-time password detected - verify sender carefully"
        }
        when {
            behaviorRisk >= 0.60f -> reasons += behaviorRisk to "Multiple pressure tactics: urgency, caps, exclamations"
            behaviorRisk >= 0.30f -> reasons += behaviorRisk to "Urgency or pressure language detected"
            behaviorRisk >= 0.20f -> reasons += behaviorRisk to "Unusual formatting or emphasis detected"
        }
        if (finalScore >= 0.90f && reasons.size >= 2) {
            reasons += 0.95f to "Multiple signals converge - very high scam confidence"
        }
        return reasons.sortedByDescending { it.first }.take(5).map { it.second }
    }

    fun top3(mlProb: Float, urlRisk: Float, otpRisk: Float, behaviorRisk: Float, finalScore: Float): List<String> =
        explain(mlProb, urlRisk, otpRisk, behaviorRisk, finalScore).take(3)

    private fun pct(v: Float) = (v * 100).toInt()
}
