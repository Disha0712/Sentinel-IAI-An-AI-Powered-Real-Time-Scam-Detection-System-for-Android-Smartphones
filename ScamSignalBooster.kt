package com.example.minorproject.threat

object ScamSignalBooster {

    fun boost(rawFused: Float, mlProb: Float, urlRisk: Float, otpRisk: Float, behaviorRisk: Float): Float {
        val strongSignals = countStrongSignals(mlProb, urlRisk, otpRisk, behaviorRisk)
        if (strongSignals >= 3) return softClip(maxOf(rawFused * 1.45f, 0.91f))
        if (mlProb > 0.50f && otpRisk >= 1.0f && behaviorRisk >= 0.20f) return softClip(maxOf(rawFused * 1.38f, 0.88f))
        if (mlProb > 0.50f && urlRisk >= 0.70f) return softClip(maxOf(rawFused * 1.35f, 0.86f))
        if (strongSignals >= 2 && mlProb > 0.45f) return softClip(rawFused * 1.28f)
        if (mlProb > 0.55f && otpRisk >= 0.50f) return softClip(rawFused * 1.20f)
        if (mlProb > 0.60f && behaviorRisk >= 0.30f) return softClip(rawFused * 1.15f)
        if (urlRisk >= 0.80f) return softClip(maxOf(rawFused * 1.10f, 0.72f))
        if (mlProb >= 0.68f && rawFused >= 0.62f) return softClip(rawFused * 1.10f)
        if (mlProb < 0.15f && otpRisk == 0.0f && urlRisk < 0.10f && behaviorRisk < 0.10f) return rawFused * 0.70f
        return rawFused
    }

    private fun countStrongSignals(ml: Float, url: Float, otp: Float, beh: Float): Int {
        var count = 0
        if (ml  > 0.55f) count++
        if (url > 0.50f) count++
        if (otp > 0.50f) count++
        if (beh > 0.50f) count++
        return count
    }

    private fun softClip(score: Float): Float = when {
        score >= 1.0f  -> 0.97f
        score >= 0.95f -> 0.95f + (score - 0.95f) * 0.4f
        else           -> score
    }.coerceIn(0f, 0.97f)
}
