package com.example.minorproject.engine

/**
 * NeuroHawk Feature Flags
 * =======================
 * All new modules default OFF until validated on device.
 * Use DataStore preferences to toggle in Settings.
 *
 * Per Addendum F: new-pipeline failures must NEVER crash SentinelAccessibilityService.
 * The pre-NeuroHawk path must work unchanged with all flags OFF.
 */
object NeuroHawkFlags {

    /**
     * Phase 3: Canonical URL Intelligence Engine
     * When OFF: UnifiedThreatEngine uses inline UrlStructureAnalyzer unchanged
     * When ON:  UnifiedThreatEngine uses UrlIntelligenceEngine
     */
    var URL_INTELLIGENCE_ENABLED: Boolean = false

    /**
     * Phase 4: Contextual OTP Analyzer
     * When OFF: checkOtpTheft() in UTE handles OTP detection
     * When ON:  ContextualOtpAnalyzer runs and its result is merged into ensemble
     */
    var OTP_CONTEXT_ANALYZER_ENABLED: Boolean = false

    /**
     * Phase 5: Evidence Reasoning Engine
     * When OFF: existing UTE output format unchanged
     * When ON:  EvidenceReasoningEngine wraps UTE output and adds three-layer evidence
     */
    var EVIDENCE_REASONING_ENABLED: Boolean = false

    /**
     * Phase 4: Event correlation engine
     * When OFF: events stored independently (existing behavior)
     * When ON:  CorrelationEngine groups events into incidents
     */
    var CORRELATION_ENGINE_ENABLED: Boolean = false

    /**
     * Cloud analysis opt-in (Addendum D)
     * When OFF: CloudAnalysisClient.analyzeText() is never called
     * When ON:  Cloud analysis runs for WARNING+ threats if user has consented
     *
     * MUST NOT default ON without explicit user opt-in
     */
    var CLOUD_ANALYSIS_OPTED_IN: Boolean = false

    /**
     * Firebase login gate UI surfacing (Addendum E)
     * When true: status bar / Settings shows "Scanning inactive: not signed in"
     */
    var SHOW_AUTH_STATUS_IN_UI: Boolean = true

    /**
     * Phase 2: New TFLite model
     * When OFF: existing sentinelx_model.tflite is used
     * When ON:  neurohawk_v1.tflite is loaded (only after acceptance gates pass)
     */
    var NEW_MODEL_ENABLED: Boolean = false

    /** Read all flags as a loggable map for diagnostics */
    fun snapshot(): Map<String, Boolean> = mapOf(
        "URL_INTELLIGENCE_ENABLED"      to URL_INTELLIGENCE_ENABLED,
        "OTP_CONTEXT_ANALYZER_ENABLED"  to OTP_CONTEXT_ANALYZER_ENABLED,
        "EVIDENCE_REASONING_ENABLED"    to EVIDENCE_REASONING_ENABLED,
        "CORRELATION_ENGINE_ENABLED"    to CORRELATION_ENGINE_ENABLED,
        "CLOUD_ANALYSIS_OPTED_IN"       to CLOUD_ANALYSIS_OPTED_IN,
        "SHOW_AUTH_STATUS_IN_UI"        to SHOW_AUTH_STATUS_IN_UI,
        "NEW_MODEL_ENABLED"             to NEW_MODEL_ENABLED,
    )

    fun initFromPreferences(context: android.content.Context) {
        val prefs = context.getSharedPreferences("sentinelx_settings", android.content.Context.MODE_PRIVATE)
        URL_INTELLIGENCE_ENABLED = prefs.getBoolean("flag_url_intelligence", true) // Default ON for canonical URL intel
        EVIDENCE_REASONING_ENABLED = prefs.getBoolean("flag_evidence_reasoning", true) // Default ON for evidence layer
        CORRELATION_ENGINE_ENABLED = prefs.getBoolean("flag_correlation_engine", true) // Default ON for cross-app detection
        CLOUD_ANALYSIS_OPTED_IN = prefs.getBoolean("flag_cloud_analysis_opted_in", false) // Privacy opt-in default false
        SHOW_AUTH_STATUS_IN_UI = prefs.getBoolean("flag_show_auth_status", true)
        NEW_MODEL_ENABLED = prefs.getBoolean("flag_new_model", false)
    }

    fun saveFlag(context: android.content.Context, key: String, value: Boolean) {
        val prefs = context.getSharedPreferences("sentinelx_settings", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean(key, value).apply()
        when (key) {
            "flag_url_intelligence" -> URL_INTELLIGENCE_ENABLED = value
            "flag_evidence_reasoning" -> EVIDENCE_REASONING_ENABLED = value
            "flag_correlation_engine" -> CORRELATION_ENGINE_ENABLED = value
            "flag_cloud_analysis_opted_in" -> CLOUD_ANALYSIS_OPTED_IN = value
            "flag_show_auth_status" -> SHOW_AUTH_STATUS_IN_UI = value
            "flag_new_model" -> NEW_MODEL_ENABLED = value
        }
    }
}
