package com.example.minorproject.core

import android.content.Context
import android.util.Log
import com.example.minorproject.intelligence.AIRiskIntelligenceSystem
import com.example.minorproject.intelligence.VisionScreenIntelligenceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * System Coordinator
 * Orchestrates the full pipeline: AMK → CTM → VSIE → ARIS → Overlay.
 * This is the single entry point that connects all SentinelX modules.
 */
class SystemCoordinator(private val context: Context) {

    companion object {
        private const val TAG = "SystemCoordinator"
    }

    val accessMonitor = AccessMonitoringKernel(context)
    val triggerManager = ContextualTriggerManager(context)
    val energyOptimizer = EnergyLifecycleOptimizer(context)
    val screenIntelligence = VisionScreenIntelligenceEngine(context)
    val riskSystem = AIRiskIntelligenceSystem(context)

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _lastRiskAssessment = MutableStateFlow<AIRiskIntelligenceSystem.RiskAssessment?>(null)
    val lastRiskAssessment: StateFlow<AIRiskIntelligenceSystem.RiskAssessment?> = _lastRiskAssessment.asStateFlow()

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _stats = MutableStateFlow(SystemStats())
    val stats: StateFlow<SystemStats> = _stats.asStateFlow()

    fun initialize() {
        scope.launch {
            try {
                riskSystem.initialize()
                observeForegroundApps()
                _isActive.value = true
                Log.d(TAG, "System coordinator initialized")
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing system coordinator", e)
            }
        }
    }

    private fun observeForegroundApps() {
        scope.launch {
            accessMonitor.foregroundAppState.collectLatest { appContext ->
                appContext?.let { ctx ->
                    if (ctx.isSensitiveApp) {
                        triggerManager.onSensitiveAppForeground(ctx)
                    }
                }
            }
        }
    }

    /**
     * Analyze text content from the accessibility service.
     * This is the main entry point for real-time analysis.
     */
    suspend fun analyzeContent(text: String, sourceApp: String): AIRiskIntelligenceSystem.RiskAssessment {
        val powerProfile = energyOptimizer.getCurrentPowerProfile()

        val assessment = riskSystem.analyzeText(text, sourceApp)

        _lastRiskAssessment.value = assessment

        // Update stats
        _stats.value = _stats.value.copy(
            totalAnalyses = _stats.value.totalAnalyses + 1,
            threatsDetected = _stats.value.threatsDetected + if (assessment.score > 0.5f) 1 else 0,
            lastAnalysisTime = System.currentTimeMillis()
        )

        return assessment
    }

    fun start() {
        accessMonitor.startMonitoring()
        _isActive.value = true
        Log.d(TAG, "System started")
    }

    fun stop() {
        accessMonitor.stopMonitoring()
        triggerManager.onAppBackground()
        _isActive.value = false
        Log.d(TAG, "System stopped")
    }

    fun cleanup() {
        stop()
        riskSystem.cleanup()
    }

    data class SystemStats(
        val totalAnalyses: Long = 0,
        val threatsDetected: Long = 0,
        val lastAnalysisTime: Long = 0,
        val systemUptime: Long = System.currentTimeMillis()
    )
}
