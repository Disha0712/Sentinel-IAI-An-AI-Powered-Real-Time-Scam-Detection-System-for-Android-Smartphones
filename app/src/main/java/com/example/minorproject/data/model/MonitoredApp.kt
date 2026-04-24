package com.example.minorproject.data.model

data class MonitoredApp(
    val packageName: String,
    val appName: String,
    val category: String,
    val isMonitored: Boolean = true,
    val threatsBlocked: Int = 0,
    val lastScan: String = "Not scanned"
)
