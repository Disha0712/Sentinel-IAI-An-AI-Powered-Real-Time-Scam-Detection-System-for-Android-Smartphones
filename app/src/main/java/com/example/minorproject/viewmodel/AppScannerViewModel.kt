package com.example.minorproject.viewmodel

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AppScannerViewModel — Powers the AI App Scanner.
 * Scans real installed apps for: dangerous permissions, unknown sources, suspicious names.
 */
class AppScannerViewModel : ViewModel() {

    val isScanning = mutableStateOf(false)
    val scanProgress = mutableStateOf(0f)
    val currentApp = mutableStateOf("")
    val scanResults = mutableStateOf<List<AppScanResult>>(emptyList())
    val scanComplete = mutableStateOf(false)
    val totalAppsScanned = mutableStateOf(0)

    data class AppScanResult(
        val packageName: String,
        val appName: String,
        val riskLevel: RiskLevel,
        val riskScore: Int,
        val issues: List<String>,
        val installSource: String,
        val dangerousPermissions: Int,
        val category: String
    )

    fun startScan(context: Context) {
        if (isScanning.value) return
        isScanning.value = true
        scanComplete.value = false
        scanResults.value = emptyList()
        scanProgress.value = 0f

        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                scanAllApps(context)
            }
            scanResults.value = results.sortedByDescending { it.riskScore }
            totalAppsScanned.value = results.size
            scanComplete.value = true
            isScanning.value = false

            // Record the scan
            ThreatManager.recordScan()

            // Report any high-risk apps as threats
            results.filter { it.riskLevel == RiskLevel.HIGH || it.riskLevel == RiskLevel.DANGER }.forEach { app ->
                ThreatManager.addThreat(
                    title = "Risky App: ${app.appName}",
                    description = app.issues.joinToString(". "),
                    riskScore = app.riskScore,
                    riskLevel = app.riskLevel,
                    source = "App Scanner",
                    category = AlertCategory.GENERAL
                )
            }
        }
    }

    private suspend fun scanAllApps(context: Context): List<AppScanResult> {
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)

        // Scan all user apps + suspicious system apps
        val appsToScan = packages.filter { appInfo ->
            val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!isSystemApp) return@filter true // always scan user apps
            // Also include suspicious system apps
            isSuspiciousSystemApp(pm, appInfo)
        }
        val results = mutableListOf<AppScanResult>()

        for ((index, appInfo) in appsToScan.withIndex()) {
            val appName = pm.getApplicationLabel(appInfo).toString()
            currentApp.value = appName
            scanProgress.value = (index + 1).toFloat() / appsToScan.size

            val issues = mutableListOf<String>()
            var riskScore = 0

            // 1. Check dangerous permissions
            val dangerousPerms = getDangerousPermissions(pm, appInfo.packageName)
            if (dangerousPerms > 5) {
                issues.add("Requests ${dangerousPerms} dangerous permissions")
                riskScore += minOf(dangerousPerms * 5, 30)
            } else if (dangerousPerms > 3) {
                issues.add("Requests ${dangerousPerms} sensitive permissions")
                riskScore += dangerousPerms * 3
            }

            // 2. Check install source
            val installSource = getInstallSource(pm, appInfo.packageName)
            if (installSource == "Unknown/Sideloaded") {
                issues.add("Installed from unknown source (sideloaded)")
                riskScore += 25
            }

            // 3. Check for suspicious name patterns
            val lowerName = appName.lowercase()
            val suspiciousPatterns = listOf(
                "hack", "crack", "mod ", "modded", "free vpn", "earn money",
                "spy", "track", "hidden", "stealth", "keylog", "password",
                "fake", "clone", "dual"
            )
            for (pattern in suspiciousPatterns) {
                if (lowerName.contains(pattern)) {
                    issues.add("Suspicious app name pattern: '$pattern'")
                    riskScore += 20
                    break
                }
            }

            // 4. Check if app has internet + SMS + contacts (data harvesting combo)
            val hasInternet = hasPermission(pm, appInfo.packageName, "android.permission.INTERNET")
            val hasSms = hasPermission(pm, appInfo.packageName, "android.permission.READ_SMS") ||
                         hasPermission(pm, appInfo.packageName, "android.permission.SEND_SMS")
            val hasContacts = hasPermission(pm, appInfo.packageName, "android.permission.READ_CONTACTS")
            val hasLocation = hasPermission(pm, appInfo.packageName, "android.permission.ACCESS_FINE_LOCATION") ||
                             hasPermission(pm, appInfo.packageName, "android.permission.ACCESS_COARSE_LOCATION")
            if (hasInternet && hasSms && hasContacts) {
                issues.add("Can access SMS + Contacts + Internet (data harvesting risk)")
                riskScore += 15
            }
            if (hasInternet && hasContacts && hasLocation) {
                issues.add("Location + Contacts + Internet (tracking risk)")
                riskScore += 10
            }

            // 5. Check accessibility service registration (potential for overlay attacks)
            if (hasPermission(pm, appInfo.packageName, "android.permission.BIND_ACCESSIBILITY_SERVICE")) {
                issues.add("Has accessibility service access")
                riskScore += 10
            }

            // 6. Hidden app detection — no launcher icon
            if (isHiddenApp(pm, appInfo.packageName)) {
                issues.add("Hidden app — no launcher icon")
                riskScore += 35
            }

            // 7. Overlay attack risk — SYSTEM_ALERT_WINDOW
            if (hasPermission(pm, appInfo.packageName, "android.permission.SYSTEM_ALERT_WINDOW")) {
                issues.add("Can draw over other apps (overlay attack risk)")
                riskScore += 20
            }

            // 8. SMS/Call interception capability
            val canReceiveSms = hasPermission(pm, appInfo.packageName, "android.permission.RECEIVE_SMS")
            val hasReadCallLog = hasPermission(pm, appInfo.packageName, "android.permission.READ_CALL_LOG")
            val hasCallPhone = hasPermission(pm, appInfo.packageName, "android.permission.CALL_PHONE")
            if (canReceiveSms || (hasSms && hasReadCallLog) || (hasSms && hasCallPhone)) {
                issues.add("Can intercept SMS/calls")
                riskScore += 30
            }

            // 9. Device admin rights
            if (hasDeviceAdminRights(context, appInfo.packageName)) {
                issues.add("Has device administrator rights")
                riskScore += 25
            }

            // 10. Can install other packages (dropper risk)
            if (hasPermission(pm, appInfo.packageName, "android.permission.REQUEST_INSTALL_PACKAGES")) {
                issues.add("Can install other apps (dropper risk)")
                riskScore += 15
            }

            // Determine risk level
            val riskLevel = when {
                riskScore >= 60 -> RiskLevel.DANGER
                riskScore >= 40 -> RiskLevel.HIGH
                riskScore >= 20 -> RiskLevel.MEDIUM
                riskScore >= 10 -> RiskLevel.LOW
                else -> RiskLevel.SAFE
            }

            if (issues.isEmpty()) {
                issues.add("No issues found")
            }

            results.add(
                AppScanResult(
                    packageName = appInfo.packageName,
                    appName = appName,
                    riskLevel = riskLevel,
                    riskScore = riskScore.coerceAtMost(100),
                    issues = issues,
                    installSource = installSource,
                    dangerousPermissions = dangerousPerms,
                    category = com.example.minorproject.ui.screens.categorizeApp(appInfo.packageName)
                )
            )

            // Small delay for animation feel
            delay(50)
        }

        return results
    }

    private fun getDangerousPermissions(pm: PackageManager, packageName: String): Int {
        return try {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            info.requestedPermissions?.count { perm ->
                try {
                    val permInfo = pm.getPermissionInfo(perm, 0)
                    permInfo.protection == android.content.pm.PermissionInfo.PROTECTION_DANGEROUS
                } catch (_: Exception) { false }
            } ?: 0
        } catch (_: Exception) { 0 }
    }

    private fun getInstallSource(pm: PackageManager, packageName: String): String {
        return try {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
            when (installer) {
                "com.android.vending" -> "Google Play Store"
                "com.google.android.packageinstaller" -> "Google Play Store"
                "com.samsung.android.vending" -> "Galaxy Store"
                "com.amazon.venezia" -> "Amazon Appstore"
                "com.huawei.appmarket" -> "Huawei AppGallery"
                null -> "Unknown/Sideloaded"
                else -> installer
            }
        } catch (_: Exception) {
            "Unknown"
        }
    }

    private fun hasPermission(pm: PackageManager, packageName: String, permission: String): Boolean {
        return try {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            info.requestedPermissions?.contains(permission) ?: false
        } catch (_: Exception) { false }
    }

    /**
     * Check if app is hidden (no launcher icon).
     */
    private fun isHiddenApp(pm: PackageManager, packageName: String): Boolean {
        return pm.getLaunchIntentForPackage(packageName) == null
    }

    /**
     * Check if app has device administrator rights.
     */
    private fun hasDeviceAdminRights(context: Context, packageName: String): Boolean {
        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val admins = dpm?.activeAdmins ?: return false
            admins.any { it.packageName == packageName }
        } catch (_: Exception) { false }
    }

    /**
     * Check if a system app is suspicious enough to warrant scanning.
     * Catches sideloaded malware hiding behind system-level flags.
     */
    private fun isSuspiciousSystemApp(pm: PackageManager, appInfo: ApplicationInfo): Boolean {
        return try {
            val pkgInfo = pm.getPackageInfo(appInfo.packageName, PackageManager.GET_PERMISSIONS)
            val perms = pkgInfo.requestedPermissions?.toList() ?: emptyList()

            val hasSMS = perms.any { it.contains("SMS", ignoreCase = true) }
            val hasContacts = perms.any { it.contains("CONTACTS", ignoreCase = true) }
            val hasCamera = perms.any { it.contains("CAMERA", ignoreCase = true) }
            val hasLocation = perms.any { it.contains("LOCATION", ignoreCase = true) }

            // Suspicious permission combo for a system app
            val dangerousCombo = listOf(hasSMS, hasContacts, hasCamera, hasLocation).count { it } >= 3

            // Sideloaded install source on a "system" app is very suspicious
            val installSource = getInstallSource(pm, appInfo.packageName)
            val isSideloaded = installSource == "Unknown/Sideloaded"

            // Hidden system app (no launcher icon)
            val isHidden = isHiddenApp(pm, appInfo.packageName)

            dangerousCombo || isSideloaded || isHidden
        } catch (_: Exception) {
            false
        }
    }
}
