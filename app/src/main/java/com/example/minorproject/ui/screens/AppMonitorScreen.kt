package com.example.minorproject.ui.screens

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.MonitoredApp
import com.example.minorproject.ui.theme.*

@Composable
fun AppMonitorScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val monitoredSet by ThreatManager.monitoredApps.collectAsState()

    // Get real installed apps from PackageManager
    val installedApps = remember {
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        packages
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 } // non-system apps
            .map { appInfo ->
                val appName = pm.getApplicationLabel(appInfo).toString()
                val category = categorizeApp(appInfo.packageName)
                MonitoredApp(
                    packageName = appInfo.packageName,
                    appName = appName,
                    category = category,
                    isMonitored = false, // will be overridden by monitoredSet
                    threatsBlocked = 0,
                    lastScan = "Not scanned"
                )
            }
            .sortedBy { it.appName.lowercase() }
    }

    // Merge installed apps with monitoring state from ThreatManager
    val appsWithState = remember(installedApps, monitoredSet) {
        installedApps.map { app ->
            app.copy(
                isMonitored = monitoredSet.contains(app.packageName),
                lastScan = if (monitoredSet.contains(app.packageName)) "Active" else "Not monitored"
            )
        }
    }

    val monitoredApps = appsWithState.filter { it.isMonitored }
    val unmonitoredApps = appsWithState.filter { !it.isMonitored }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("App Monitor", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        "${monitoredApps.size} of ${appsWithState.size} apps monitored",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Monitored Apps Section
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen.copy(alpha = 0.2f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Monitored Apps", fontWeight = FontWeight.Bold, color = ShieldGreen, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("AI activates only when these apps are opened", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }

        // Monitored app items
        if (monitoredApps.isEmpty()) {
            item {
                Text("No apps being monitored", style = MaterialTheme.typography.bodySmall, color = TextMuted, modifier = Modifier.padding(8.dp))
            }
        } else {
            items(monitoredApps, key = { it.packageName }) { app ->
                AppMonitorItem(app) { enabled ->
                    ThreatManager.setAppMonitored(app.packageName, enabled)
                }
            }
        }

        // Divider
        item {
            HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))
        }

        // Not Monitored Section
        item {
            Text("Available Apps (${unmonitoredApps.size})", fontWeight = FontWeight.SemiBold, color = TextSecondary)
        }

        items(unmonitoredApps, key = { it.packageName }) { app ->
            AppMonitorItem(app) { enabled ->
                ThreatManager.setAppMonitored(app.packageName, enabled)
            }
        }

        // Protection Status
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = ShieldGreen.copy(alpha = 0.08f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(10.dp).clip(CircleShape).background(ShieldGreen)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Protection Active", fontWeight = FontWeight.SemiBold, color = ShieldGreen, style = MaterialTheme.typography.bodyMedium)
                        Text("${monitoredApps.size} apps protected by AI", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun AppMonitorItem(
    app: MonitoredApp,
    onToggle: (Boolean) -> Unit
) {
    val appIcon = getAppIcon(app.category)
    val iconBgColor = getAppIconBg(app.category)
    val iconColor = getAppIconColor(app.category)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // App icon
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(appIcon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
        }

        Spacer(modifier = Modifier.width(14.dp))

        // App info
        Column(modifier = Modifier.weight(1f)) {
            Text(app.appName, fontWeight = FontWeight.Medium, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
            if (app.isMonitored) {
                Text(
                    "Protected · ${app.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShieldGreen
                )
            } else {
                Text("${app.category} · Not monitored", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }

        // Toggle
        Switch(
            checked = app.isMonitored,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ShieldGreen,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = SurfaceVariant
            )
        )
    }
}

/**
 * Categorize apps by package name for appropriate icon display.
 */
fun categorizeApp(packageName: String): String {
    return when {
        packageName.contains("whatsapp", true) || packageName.contains("telegram", true) ||
        packageName.contains("signal", true) || packageName.contains("messenger", true) ||
        packageName.contains("viber", true) -> "Messaging"

        packageName.contains("sms", true) || packageName.contains("messaging", true) ||
        packageName.contains("mms", true) -> "SMS"

        packageName.contains("paytm", true) || packageName.contains("phonepe", true) ||
        packageName.contains("gpay", true) || packageName.contains("paisa", true) ||
        packageName.contains("upi", true) || packageName.contains("payment", true) ||
        packageName.contains("banking", true) || packageName.contains("bank", true) ||
        packageName.contains("wallet", true) -> "Payments"

        packageName.contains("chrome", true) || packageName.contains("browser", true) ||
        packageName.contains("firefox", true) || packageName.contains("opera", true) ||
        packageName.contains("brave", true) || packageName.contains("edge", true) -> "Browser"

        packageName.contains("instagram", true) || packageName.contains("facebook", true) ||
        packageName.contains("twitter", true) || packageName.contains("snapchat", true) ||
        packageName.contains("tiktok", true) || packageName.contains("linkedin", true) -> "Social"

        packageName.contains("gmail", true) || packageName.contains("mail", true) ||
        packageName.contains("outlook", true) || packageName.contains("email", true) -> "Email"

        packageName.contains("camera", true) || packageName.contains("photo", true) ||
        packageName.contains("gallery", true) -> "Media"

        packageName.contains("game", true) || packageName.contains("play", true) -> "Games"

        else -> "Other"
    }
}

fun getAppIcon(category: String): ImageVector {
    return when (category) {
        "Messaging" -> Icons.Filled.Chat
        "SMS" -> Icons.Filled.Sms
        "Payments" -> Icons.Filled.Payment
        "UPI" -> Icons.Filled.Payment
        "Browser" -> Icons.Filled.Public
        "Email" -> Icons.Filled.Email
        "Social" -> Icons.Filled.People
        "Media" -> Icons.Filled.PhotoCamera
        "Games" -> Icons.Filled.SportsEsports
        else -> Icons.Filled.Apps
    }
}

fun getAppIconBg(category: String): Color {
    return when (category) {
        "Messaging" -> Color(0xFF1A2A3A)
        "SMS" -> Color(0xFF2A1A2A)
        "Payments" -> Color(0xFF1A2A1A)
        "UPI" -> Color(0xFF1A2A1A)
        "Browser" -> Color(0xFF1A2A3A)
        "Email" -> Color(0xFF2A1A1A)
        "Social" -> Color(0xFF2A2A1A)
        "Media" -> Color(0xFF1A2A2A)
        "Games" -> Color(0xFF2A1A2A)
        else -> SurfaceVariant
    }
}

fun getAppIconColor(category: String): Color {
    return when (category) {
        "Messaging" -> TealAccent
        "SMS" -> Color(0xFFE879F9)
        "Payments" -> ShieldGreen
        "UPI" -> ShieldGreen
        "Browser" -> InfoBlue
        "Email" -> DangerRed
        "Social" -> WarningOrange
        "Media" -> TealAccent
        "Games" -> Color(0xFFA78BFA)
        else -> TextMuted
    }
}
