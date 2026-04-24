package com.example.minorproject.viewmodel

import androidx.lifecycle.ViewModel
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.Alert
import kotlinx.coroutines.flow.StateFlow

/**
 * DashboardViewModel — Observes REAL detection data from ThreatManager.
 * No hardcoded dummy data. All alerts and stats come from live detection.
 */
class DashboardViewModel : ViewModel() {

    /** Live alerts from real detection pipeline */
    val recentAlerts: StateFlow<List<Alert>> = ThreatManager.alerts

    /** Live stats from real detection pipeline */
    val stats: StateFlow<ThreatManager.Stats> = ThreatManager.stats

    fun getTimeAgo(timestamp: Long): String {
        val diff = System.currentTimeMillis() - timestamp
        return when {
            diff < 60_000 -> "Just now"
            diff < 3_600_000 -> "${diff / 60_000} min ago"
            diff < 86_400_000 -> "${diff / 3_600_000} hrs ago"
            else -> "${diff / 86_400_000} days ago"
        }
    }
}
