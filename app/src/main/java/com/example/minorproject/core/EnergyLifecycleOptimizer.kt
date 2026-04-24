package com.example.minorproject.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log

/**
 * Energy Lifecycle Optimizer
 * Manages battery-aware optimization for the AI monitoring pipeline.
 * Adjusts polling intervals and module activity based on power state.
 */
class EnergyLifecycleOptimizer(private val context: Context) {

    companion object {
        private const val TAG = "EnergyOptimizer"

        // Polling intervals by power mode
        const val INTERVAL_FULL_POWER = 500L    // ms
        const val INTERVAL_NORMAL = 1000L       // ms
        const val INTERVAL_LOW_POWER = 3000L    // ms
        const val INTERVAL_ULTRA_LOW = 10000L   // ms
    }

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    data class PowerProfile(
        val pollingIntervalMs: Long,
        val enableOcr: Boolean,
        val enableOverlay: Boolean,
        val enableAnalytics: Boolean,
        val enableDeepAnalysis: Boolean,
        val label: String
    )

    /**
     * Get the current recommended power profile based on battery and device state.
     */
    fun getCurrentPowerProfile(): PowerProfile {
        val batteryLevel = getBatteryLevel()
        val isCharging = isCharging()
        val isPowerSave = powerManager?.isPowerSaveMode == true

        return when {
            isCharging -> PowerProfile(
                pollingIntervalMs = INTERVAL_FULL_POWER,
                enableOcr = true,
                enableOverlay = true,
                enableAnalytics = true,
                enableDeepAnalysis = true,
                label = "Full Power (Charging)"
            )
            batteryLevel > 50 && !isPowerSave -> PowerProfile(
                pollingIntervalMs = INTERVAL_NORMAL,
                enableOcr = true,
                enableOverlay = true,
                enableAnalytics = true,
                enableDeepAnalysis = true,
                label = "Normal"
            )
            batteryLevel > 20 && !isPowerSave -> PowerProfile(
                pollingIntervalMs = INTERVAL_LOW_POWER,
                enableOcr = true,
                enableOverlay = true,
                enableAnalytics = false,
                enableDeepAnalysis = false,
                label = "Low Power"
            )
            else -> PowerProfile(
                pollingIntervalMs = INTERVAL_ULTRA_LOW,
                enableOcr = false,
                enableOverlay = true,
                enableAnalytics = false,
                enableDeepAnalysis = false,
                label = "Ultra Low Power"
            )
        }
    }

    fun getBatteryLevel(): Int {
        return try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level != -1 && scale != -1) (level.toFloat() / scale.toFloat() * 100).toInt() else 100
        } catch (e: Exception) {
            Log.e(TAG, "Error reading battery level", e)
            100
        }
    }

    fun isCharging(): Boolean {
        return try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        } catch (e: Exception) {
            false
        }
    }

    fun getBatteryTemperature(): Float {
        return try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val temp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            if (temp != -1) temp / 10f else 25f
        } catch (e: Exception) {
            25f
        }
    }
}
