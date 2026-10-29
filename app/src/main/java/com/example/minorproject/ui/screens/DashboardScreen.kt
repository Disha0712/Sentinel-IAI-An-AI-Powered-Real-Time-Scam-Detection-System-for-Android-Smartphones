package com.example.minorproject.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.Alert
import com.example.minorproject.data.model.MonitoredApp
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.ui.components.SafetyTipsCarousel
import com.example.minorproject.ui.components.ScamNewsFeed
import com.example.minorproject.ui.theme.*
import com.example.minorproject.viewmodel.DashboardViewModel

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = viewModel(),
    onNavigateToChat: () -> Unit = {},
    onNavigateToScanner: () -> Unit = {},
    onNavigateToOverlayPreview: () -> Unit = {},
    onNavigateToAppScanner: () -> Unit = {}
) {
    // Observe REAL data from ThreatManager via StateFlow
    val alerts by viewModel.recentAlerts.collectAsState()
    val stats by viewModel.stats.collectAsState()

    // Show most recent alerts first (reversed)
    val recentAlerts = remember(alerts) { alerts.sortedByDescending { it.timestamp }.take(20) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Shield Status Section
        item {
            ShieldStatusCard(stats)
        }

        // Stats Row
        item {
            StatsRow(stats)
        }

        // Quick Actions
        item {
            QuickActionsSection(onNavigateToChat, onNavigateToScanner, onNavigateToOverlayPreview, onNavigateToAppScanner)
        }

        // Safety Tips Carousel
        item {
            SafetyTipsCarousel()
        }

        // Recent Alerts Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Recent Alerts",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    if (recentAlerts.isEmpty()) "No threats yet" else "Last 24 hours",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        // Alert Cards — REAL data, no dummies
        if (recentAlerts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCard),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = ShieldGreen,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "All Clear!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ShieldGreen
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "No threats detected. NeuroHawk is actively monitoring your apps for scams, phishing, and fraud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            items(recentAlerts) { alert ->
                AlertCard(alert, viewModel)
            }
        }

        // Scam News Feed
        item {
            ScamNewsFeed()
        }

        // Monitored Apps Section (now shows real count from stats)
        item {
            MonitoredAppsSection(stats)
        }

        // Protection Status Footer (live check)
        item {
            val context = LocalContext.current
            val isServiceOn = remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                while (true) {
                    val enabledServices = android.provider.Settings.Secure.getString(
                        context.contentResolver,
                        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                    ) ?: ""
                    isServiceOn.value = enabledServices.contains(
                        "com.example.minorproject/com.example.minorproject.service.SentinelAccessibilityService"
                    )
                    kotlinx.coroutines.delay(3000)
                }
            }
            val enabled = isServiceOn.value
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (enabled) ShieldGreen.copy(alpha = 0.08f) else DangerRed.copy(alpha = 0.08f)
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, if (enabled) ShieldGreen.copy(alpha = 0.2f) else DangerRed.copy(alpha = 0.2f)
                ),
                onClick = {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(10.dp).clip(CircleShape)
                            .background(if (enabled) ShieldGreen else DangerRed)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (enabled) "Protection Active" else "Protection Inactive",
                            fontWeight = FontWeight.SemiBold,
                            color = if (enabled) ShieldGreen else DangerRed,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            if (enabled) "AI detection engine running" else "Tap to enable in Accessibility Settings",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    if (!enabled) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = DangerRed)
                    }
                }
            }
        }

        // Bottom spacing
        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun MonitoredAppsSection(stats: ThreatManager.Stats) {
    val context = LocalContext.current
    val monitoredApps by ThreatManager.monitoredApps.collectAsState()
    val allAlerts by ThreatManager.alerts.collectAsState()

    // Count threats per source app for accurate per-app stats
    val threatsBySource = remember(allAlerts) {
        allAlerts
            .filter { it.riskLevel != RiskLevel.SAFE }
            .groupBy { it.source }
    }

    // Map package names to display info
    val appDisplayInfo = mapOf(
        "com.whatsapp" to Pair("WhatsApp", "Messaging"),
        "com.google.android.apps.messaging" to Pair("Messages", "SMS"),
        "com.google.android.apps.nbu.paisa.user" to Pair("Google Pay", "Payments"),
        "com.phonepe.app" to Pair("PhonePe", "Payments"),
        "com.android.chrome" to Pair("Chrome", "Browser"),
        "org.telegram.messenger" to Pair("Telegram", "Messaging"),
        "com.instagram.android" to Pair("Instagram", "Social"),
        "net.one97.paytm" to Pair("Paytm", "Payments")
    )

    // Filter to only show apps that are ACTUALLY installed
    val pm = context.packageManager
    val apps = monitoredApps.mapNotNull { pkg ->
        val isInstalled = try {
            pm.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
        if (!isInstalled) return@mapNotNull null

        val info = appDisplayInfo[pkg]
        val appName = if (info != null) info.first else pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        val category = if (info != null) info.second else "Other"

        // Count threats whose source matches this app's display name
        val appThreats = threatsBySource[appName]?.size ?: 0
        val lastScanLabel = if (appThreats > 0) "$appThreats threats blocked" else "No threats"

        MonitoredApp(pkg, appName, category, true, appThreats, lastScanLabel)
    }

    Column {
        Text("Monitored Apps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text("${apps.size} apps being protected", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(12.dp))

        // 2-column grid
        for (i in apps.indices step 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MonitoredAppCard(apps[i], Modifier.weight(1f))
                if (i + 1 < apps.size) {
                    MonitoredAppCard(apps[i + 1], Modifier.weight(1f))
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun MonitoredAppCard(app: MonitoredApp, modifier: Modifier = Modifier) {
    val iconColor = getAppIconColor(app.category)
    val appIcon = getAppIcon(app.category)

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App icon
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(appIcon, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, fontWeight = FontWeight.Medium, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                Text(app.lastScan, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            // Status indicator
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Transparent)
                    .then(
                        Modifier.border(
                            width = 2.dp,
                            color = ShieldGreen,
                            shape = CircleShape
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ShieldGreen)
                )
            }
        }
    }
}

@Composable
fun ShieldStatusCard(stats: ThreatManager.Stats) {
    val context = LocalContext.current
    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    // Dynamically read whether the accessibility service is enabled
    val isServiceEnabled = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            val enabledServices = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            isServiceEnabled.value = enabledServices.contains(
                "com.example.minorproject/com.example.minorproject.service.SentinelAccessibilityService"
            )
            kotlinx.coroutines.delay(5000)
        }
    }
    val serviceOn = isServiceEnabled.value
    val shieldColor = if (serviceOn) ShieldGreen else DangerRed
    val statusText = if (serviceOn) "Protection Active" else "Monitoring Disabled"
    val subtitleText = if (serviceOn)
        "${stats.totalThreatsBlocked} threats analyzed total"
    else
        "Tap below to enable in Accessibility Settings"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Header
        Text(
            "NeuroHawk",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            "Real-Time Digital Threat Protection",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Glowing Shield
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(120.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                shieldColor.copy(alpha = glowAlpha * 0.3f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(shieldColor.copy(alpha = glowAlpha), TealAccent.copy(alpha = glowAlpha))
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (serviceOn) Icons.Filled.VerifiedUser else Icons.Filled.Shield,
                    contentDescription = if (serviceOn) "Protected" else "Monitoring disabled",
                    tint = shieldColor,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            statusText,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = if (serviceOn) TextPrimary else DangerRed
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            subtitleText,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
fun StatsRow(stats: ThreatManager.Stats) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StatCard(
                icon = Icons.Filled.Shield,
                iconColor = ShieldGreen,
                iconBg = SafeGreenBg,
                label = "Scans Today",
                value = stats.scansToday.toString(),
                valueColor = ShieldGreen
            )
        }
        item {
            StatCard(
                icon = Icons.Filled.Warning,
                iconColor = DangerRed,
                iconBg = DangerRedBg,
                label = "Threats Found",
                value = stats.threatsFoundToday.toString(),
                valueColor = DangerRed
            )
        }
        item {
            StatCard(
                icon = Icons.Filled.Visibility,
                iconColor = ShieldGreen,
                iconBg = SafeGreenBg,
                label = "Apps Monitored",
                value = stats.appsMonitored.toString(),
                valueColor = TealAccent
            )
        }
        item {
            StatCard(
                icon = Icons.Filled.Speed,
                iconColor = WarningOrange,
                iconBg = WarningOrangeBg,
                label = "Response Time",
                value = "<1s",
                valueColor = WarningOrange
            )
        }
    }
}

@Composable
fun StatCard(
    icon: ImageVector,
    iconColor: Color,
    iconBg: Color,
    label: String,
    value: String,
    valueColor: Color
) {
    Card(
        modifier = Modifier.width(150.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = valueColor)
        }
    }
}

@Composable
fun QuickActionsSection(onNavigateToChat: () -> Unit, onNavigateToScanner: () -> Unit, onNavigateToOverlayPreview: () -> Unit = {}, onNavigateToAppScanner: () -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onNavigateToChat,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Chat", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onNavigateToScanner,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ShieldGreen)
            ) {
                Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Link", fontWeight = FontWeight.SemiBold)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onNavigateToAppScanner,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Apps", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onNavigateToOverlayPreview,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, TealAccent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TealAccent)
            ) {
                Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Overlay", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun AlertCard(alert: Alert, viewModel: DashboardViewModel) {
    val (borderColor, bgColor) = when (alert.riskLevel) {
        RiskLevel.DANGER -> DangerRed to DangerRedBg
        RiskLevel.HIGH -> DangerRed.copy(alpha = 0.8f) to DangerRedBg
        RiskLevel.MEDIUM -> WarningOrange to WarningOrangeBg
        RiskLevel.LOW -> InfoBlue to Color(0x333B82F6)
        RiskLevel.SAFE -> SafeGreen to SafeGreenBg
    }

    val alertIcon = when (alert.category) {
        com.example.minorproject.data.model.AlertCategory.OTP_SCAM -> Icons.Filled.Sms
        com.example.minorproject.data.model.AlertCategory.PHISHING_LINK -> Icons.Filled.Link
        com.example.minorproject.data.model.AlertCategory.UPI_FRAUD -> Icons.Filled.Payment
        com.example.minorproject.data.model.AlertCategory.QR_SCAM -> Icons.Filled.QrCode
        com.example.minorproject.data.model.AlertCategory.FAKE_BANK_ALERT -> Icons.Filled.AccountBalance
        com.example.minorproject.data.model.AlertCategory.SOCIAL_ENGINEERING -> Icons.Filled.Psychology
        com.example.minorproject.data.model.AlertCategory.GENERAL -> Icons.Filled.Info
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(alertIcon, contentDescription = null, tint = borderColor, modifier = Modifier.size(20.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(alert.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    RiskBadge(alert.riskLevel, alert.riskScore)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(alert.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 18.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SurfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
                    ) {
                        Text(
                            alert.source,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        viewModel.getTimeAgo(alert.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
fun RiskBadge(riskLevel: RiskLevel, score: Int) {
    val (color, label) = when (riskLevel) {
        RiskLevel.DANGER -> DangerRed to "High Risk"
        RiskLevel.HIGH -> DangerRed to "High Risk"
        RiskLevel.MEDIUM -> WarningOrange to "Medium Risk"
        RiskLevel.LOW -> InfoBlue to "Low Risk"
        RiskLevel.SAFE -> SafeGreen to "Safe"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.15f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                "$label ($score%)",
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
