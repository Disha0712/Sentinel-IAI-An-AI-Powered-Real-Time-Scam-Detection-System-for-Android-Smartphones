package com.example.minorproject.data

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.example.minorproject.ai.ScamDetectionEngine
import com.example.minorproject.data.model.Alert
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.ScamAnalysis
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ThreatManager — Central singleton for all real detection data.
 *
 * All UI screens observe this instead of using hardcoded dummy data.
 * Fed by: ScamAccessibilityService, LinkScannerViewModel, ChatViewModel, AppScanner.
 * Persists alerts to SharedPreferences for survival across app restarts.
 */
object ThreatManager {

    private const val PREFS_NAME = "sentinelx_threats"
    private const val KEY_ALERTS = "saved_alerts"
    private const val MAX_ALERTS = 500

    private val gson = Gson()
    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    // ── Live alert list ──
    private val _alerts = MutableStateFlow<List<Alert>>(emptyList())
    val alerts: StateFlow<List<Alert>> = _alerts.asStateFlow()

    // ── Live stats ──
    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    // ── Monitored apps set (persisted) ──
    private val _monitoredApps = MutableStateFlow<Set<String>>(emptySet())
    val monitoredApps: StateFlow<Set<String>> = _monitoredApps.asStateFlow()

    data class Stats(
        val scansToday: Int = 0,
        val threatsFoundToday: Int = 0,
        val totalThreatsBlocked: Int = 0,
        val appsMonitored: Int = 0,
        val lastScanTime: Long = 0L
    )

    /**
     * Initialize from SharedPreferences. Call once from MainActivity/Application.
     */
    fun initialize(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadPersistedAlerts()
        loadMonitoredApps()
        recalculateStats()
    }

    /**
     * Add a real threat alert from any detection source.
     */
    fun addThreat(
        title: String,
        description: String,
        riskScore: Int,
        riskLevel: RiskLevel,
        source: String,
        category: AlertCategory = AlertCategory.GENERAL
    ) {
        val alert = Alert(
            id = System.currentTimeMillis().toString(),
            title = title,
            description = description,
            riskScore = riskScore,
            riskLevel = riskLevel,
            source = source,
            category = category,
            timestamp = System.currentTimeMillis()
        )
        addAlert(alert)
    }

    /**
     * Add a threat from ScamDetectionEngine analysis result.
     */
    fun addFromAnalysis(analysis: ScamAnalysis, source: String) {
        val alert = Alert(
            id = System.currentTimeMillis().toString(),
            title = analysis.title,
            description = analysis.explanation,
            riskScore = analysis.riskScore,
            riskLevel = analysis.riskLevel,
            source = source,
            category = analysis.category,
            timestamp = System.currentTimeMillis()
        )
        addAlert(alert)
    }

    /**
     * Record a scan (even if safe, increments scan count).
     */
    fun recordScan() {
        _stats.value = _stats.value.copy(
            scansToday = _stats.value.scansToday + 1,
            lastScanTime = System.currentTimeMillis()
        )
        persistStats()
    }

    /**
     * Get recent alerts, optionally filtered.
     */
    fun getRecentAlerts(count: Int = 20): List<Alert> {
        return _alerts.value.takeLast(count).reversed()
    }

    /**
     * Update monitored apps set.
     */
    fun setAppMonitored(packageName: String, monitored: Boolean) {
        val current = _monitoredApps.value.toMutableSet()
        if (monitored) current.add(packageName) else current.remove(packageName)
        _monitoredApps.value = current
        persistMonitoredApps()
        _stats.value = _stats.value.copy(appsMonitored = current.size)
    }

    fun isAppMonitored(packageName: String): Boolean {
        return _monitoredApps.value.contains(packageName)
    }

    fun clearAll() {
        _alerts.value = emptyList()
        _stats.value = Stats()
        prefs?.edit()?.clear()?.apply()
    }

    // ── Internal ──

    private fun addAlert(alert: Alert) {
        val updated = (_alerts.value + alert).takeLast(MAX_ALERTS)
        _alerts.value = updated
        recalculateStats()
        persistAlerts()
    }

    private fun recalculateStats() {
        val now = System.currentTimeMillis()
        val oneDayAgo = now - 86_400_000L
        val todayAlerts = _alerts.value.filter { it.timestamp > oneDayAgo }
        val todayThreats = todayAlerts.filter { it.riskLevel != RiskLevel.SAFE }

        val saved = prefs?.getInt("scans_today", 0) ?: 0
        val savedDate = prefs?.getLong("scans_date", 0L) ?: 0L
        val scansToday = if (System.currentTimeMillis() - savedDate < 86_400_000L) saved else 0

        _stats.value = _stats.value.copy(
            scansToday = maxOf(scansToday, todayAlerts.size),
            threatsFoundToday = todayThreats.size,
            totalThreatsBlocked = _alerts.value.count { it.riskLevel != RiskLevel.SAFE },
            appsMonitored = getInstalledMonitoredCount()
        )
    }

    /**
     * Count only monitored apps that are still actually installed on the device.
     */
    private fun getInstalledMonitoredCount(): Int {
        val pm = appContext?.packageManager ?: return _monitoredApps.value.size
        return _monitoredApps.value.count { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun persistAlerts() {
        try {
            val json = gson.toJson(_alerts.value.takeLast(100)) // persist last 100
            prefs?.edit()?.putString(KEY_ALERTS, json)?.apply()
        } catch (_: Exception) { }
    }

    private fun persistStats() {
        prefs?.edit()
            ?.putInt("scans_today", _stats.value.scansToday)
            ?.putLong("scans_date", System.currentTimeMillis())
            ?.apply()
    }

    private fun persistMonitoredApps() {
        prefs?.edit()?.putStringSet("monitored_apps", _monitoredApps.value)?.apply()
    }

    private fun loadPersistedAlerts() {
        try {
            val json = prefs?.getString(KEY_ALERTS, null) ?: return
            val type = object : TypeToken<List<Alert>>() {}.type
            val loaded: List<Alert> = gson.fromJson(json, type)
            _alerts.value = loaded
        } catch (_: Exception) { }
    }

    private fun loadMonitoredApps() {
        val saved = prefs?.getStringSet("monitored_apps", null)
        if (saved != null) {
            _monitoredApps.value = saved
        } else {
            // Auto-detect which well-known apps are actually installed
            initializeMonitoredApps()
        }
    }

    /**
     * Check which well-known apps are actually installed on the device
     * and only monitor those. NO hardcoded fake list.
     */
    private fun initializeMonitoredApps() {
        val pm = appContext?.packageManager ?: return
        val candidateApps = listOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.google.android.apps.messaging",
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "com.android.chrome",
            "com.instagram.android",
            "com.facebook.katana"
        )

        val installed = candidateApps.filter { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }.toSet()

        android.util.Log.d("ThreatManager", "Auto-detected ${installed.size} installed monitored apps: $installed")
        _monitoredApps.value = installed
        persistMonitoredApps()
    }
}
