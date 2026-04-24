package com.example.minorproject.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Contextual Trigger Manager (CTM)
 * Lifecycle management & power control with Adaptive Sleep Switch.
 */
class ContextualTriggerManager(private val context: Context) {

    companion object {
        private const val TAG = "CTM"
    }

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val _systemState = MutableStateFlow(SystemState.IDLE)
    val systemState: StateFlow<SystemState> = _systemState.asStateFlow()

    private val _activeModules = MutableStateFlow<Set<ModuleType>>(emptySet())
    val activeModules: StateFlow<Set<ModuleType>> = _activeModules.asStateFlow()

    // Adaptive Sleep Switch parameters
    private var batteryLowThreshold = 15

    fun onSensitiveAppForeground(appContext: AccessMonitoringKernel.ForegroundAppContext) {
        scope.launch {
            try {
                if (shouldActivateSystem()) {
                    activateFullSystem()
                    _systemState.value = SystemState.ACTIVE
                    Log.d(TAG, "Full system activated for ${appContext.packageName}")
                } else {
                    // Reduced power mode
                    enableModule(ModuleType.SCREEN_INTELLIGENCE)
                    _systemState.value = SystemState.REDUCED_POWER
                    Log.d(TAG, "Reduced power mode for ${appContext.packageName}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error activating system", e)
            }
        }
    }

    fun onScreenOff() {
        scope.launch {
            try {
                sleepAllModules()
                _systemState.value = SystemState.SLEEPING
                Log.d(TAG, "System sleeping — screen off")
            } catch (e: Exception) {
                Log.e(TAG, "Error on screen off", e)
            }
        }
    }

    fun onAppBackground() {
        scope.launch {
            try {
                sleepAllModules()
                _systemState.value = SystemState.IDLE
                Log.d(TAG, "System idle — app in background")
            } catch (e: Exception) {
                Log.e(TAG, "Error on app background", e)
            }
        }
    }

    private fun shouldActivateSystem(): Boolean {
        val batteryLevel = getBatteryLevel()
        val isPowerSaveMode = powerManager?.isPowerSaveMode == true
        return batteryLevel > batteryLowThreshold && !isPowerSaveMode
    }

    private fun activateFullSystem() {
        enableModule(ModuleType.SCREEN_INTELLIGENCE)
        enableModule(ModuleType.AI_ANALYZER)
        enableModule(ModuleType.OVERLAY)
    }

    private fun enableModule(module: ModuleType) {
        _activeModules.value = _activeModules.value + module
    }

    private fun disableModule(module: ModuleType) {
        _activeModules.value = _activeModules.value - module
    }

    private fun sleepAllModules() {
        _activeModules.value = emptySet()
    }

    fun isModuleActive(module: ModuleType): Boolean = _activeModules.value.contains(module)

    fun getBatteryLevel(): Int {
        return try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level != -1 && scale != -1) {
                (level.toFloat() / scale.toFloat() * 100).toInt()
            } else 100
        } catch (e: Exception) {
            100 // Assume full if can't determine
        }
    }

    enum class SystemState {
        IDLE, ACTIVE, REDUCED_POWER, SLEEPING
    }

    enum class ModuleType {
        SCREEN_INTELLIGENCE, AI_ANALYZER, OVERLAY, NEURO_CHAT, ANALYTICS
    }
}
