package com.example.minorproject.data.local.entities

/**
 * UserProfile entity.
 * Stores user preferences, trust profile, and settings.
 */
data class UserProfile(
    val id: Long = 1,
    val displayName: String = "User",
    val trustScore: Float = 1.0f,
    val totalScansPerformed: Long = 0,
    val threatsDetected: Long = 0,
    val threatsReported: Long = 0,
    val darkModeEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val overlayEnabled: Boolean = true,
    val realTimeMonitoringEnabled: Boolean = true,
    val scanSensitivity: String = "MEDIUM", // LOW, MEDIUM, HIGH
    val lastActiveTime: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)
