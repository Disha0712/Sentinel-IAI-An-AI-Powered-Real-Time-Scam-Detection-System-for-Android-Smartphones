package com.example.minorproject.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.minorproject.ui.theme.*
import com.example.minorproject.viewmodel.AuthViewModel
import com.example.minorproject.engine.NeuroHawkFlags

@Composable
fun SettingsScreen(
    authViewModel: AuthViewModel,
    onNavigateToAppMonitor: () -> Unit = {},
    onNavigateToTrustedContacts: () -> Unit = {},
    onNavigateToFraudReport: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("sentinelx_settings", android.content.Context.MODE_PRIVATE)
    }

    // ── Accessibility service status (live check) ──
    val isServiceEnabled = remember { mutableStateOf(false) }
    // Re-check every time the screen is visible
    LaunchedEffect(Unit) {
        while (true) {
            isServiceEnabled.value = isAccessibilityServiceEnabled(context)
            kotlinx.coroutines.delay(2000)
        }
    }

    // ── Persisted settings ──
    var overlayAlerts by remember { mutableStateOf(prefs.getBoolean("overlay_alerts", true)) }
    var backgroundProtection by remember { mutableStateOf(prefs.getBoolean("pref_background_protection", true)) }
    var soundAlerts by remember { mutableStateOf(prefs.getBoolean("sound_alerts", false)) }
    var statusBarIcon by remember { mutableStateOf(prefs.getBoolean("status_bar_icon", true)) }
    var ultraLowPower by remember { mutableStateOf(prefs.getBoolean("ultra_low_power", false)) }
    var autoStopLowBattery by remember { mutableStateOf(prefs.getBoolean("auto_stop_low_battery", true)) }
    var offlineOnly by remember { mutableStateOf(prefs.getBoolean("offline_only", true)) }
    var telemetryEnabled by remember { mutableStateOf(prefs.getBoolean("pref_telemetry", false)) }
    var autoDeleteHistory by remember { mutableStateOf(prefs.getBoolean("auto_delete_history", false)) }

    fun savePref(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Configure AI Guardian behavior", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // ── Protection Status Card (ON/OFF) ──
        item {
            val enabled = isServiceEnabled.value
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (enabled) ShieldGreen.copy(alpha = 0.08f) else DangerRed.copy(alpha = 0.08f)
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (enabled) ShieldGreen.copy(alpha = 0.3f) else DangerRed.copy(alpha = 0.3f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (enabled) ShieldGreen.copy(alpha = 0.15f) else DangerRed.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (enabled) Icons.Filled.Shield else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (enabled) ShieldGreen else DangerRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (enabled) "Real-time Protection ON" else "Real-time Protection OFF",
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) ShieldGreen else DangerRed,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            if (enabled) "SentinelX is actively monitoring for threats"
                            else "Tap the button to enable protection in Accessibility Settings",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                // Toggle button
                Button(
                    onClick = {
                        // Open Android Accessibility Settings to enable/disable the service
                        val intent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        .height(44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (enabled) ShieldGreen.copy(alpha = 0.15f) else DangerRed.copy(alpha = 0.2f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        if (enabled) Icons.Filled.ToggleOn else Icons.Filled.ToggleOff,
                        contentDescription = null,
                        tint = if (enabled) ShieldGreen else DangerRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (enabled) "Manage Service" else "Enable Protection",
                        color = if (enabled) ShieldGreen else DangerRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // User Profile Card
        authViewModel.currentUser.value?.let { user ->
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCard),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(ShieldGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                user.displayName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = ShieldGreen,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.displayName, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(user.email, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        IconButton(onClick = { authViewModel.logout() }) {
                            Icon(Icons.Filled.Logout, contentDescription = "Logout", tint = DangerRed)
                        }
                    }
                }
            }
        }

        // Scanning Section
        item {
            SettingsSection(title = "Scanning", icon = Icons.Filled.Security) {
                SettingsToggle("Background protection", "Scan apps in background for threats", backgroundProtection) {
                    backgroundProtection = it; savePref("pref_background_protection", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Overlay alerts", "Show floating panel on threats", overlayAlerts) {
                    overlayAlerts = it; savePref("overlay_alerts", it)
                }
            }
        }

        // Notifications Section
        item {
            SettingsSection(title = "Notifications", icon = Icons.Filled.Notifications) {
                SettingsToggle("Sound alerts", "Play sound on high-risk threats", soundAlerts) {
                    soundAlerts = it; savePref("sound_alerts", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Status bar icon", "Show protection status in status bar", statusBarIcon) {
                    statusBarIcon = it; savePref("status_bar_icon", it)
                }
            }
        }

        // Quick Navigation Buttons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onNavigateToAppMonitor,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ShieldGreen)
                ) {
                    Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("App Monitor Settings", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onNavigateToTrustedContacts,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TealAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TealAccent)
                ) {
                    Icon(Icons.Filled.People, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Trusted Contacts & SOS", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onNavigateToFraudReport,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
                ) {
                    Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Report Fraud", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Battery Section
        item {
            SettingsSection(title = "Battery", icon = Icons.Filled.BatteryChargingFull) {
                SettingsToggle("Ultra-low power mode", "Reduce scanning frequency", ultraLowPower) {
                    ultraLowPower = it; savePref("ultra_low_power", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Auto-stop on low battery", "Pause at 15% battery", autoStopLowBattery) {
                    autoStopLowBattery = it; savePref("auto_stop_low_battery", it)
                }
            }
        }

        // Privacy Section
        item {
            SettingsSection(title = "Privacy", icon = Icons.Filled.Lock) {
                SettingsToggle("Offline-only mode", "Never send data to servers", offlineOnly) {
                    offlineOnly = it; savePref("offline_only", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Detection telemetry", "Send hash-only analytics to improve detection", telemetryEnabled) {
                    telemetryEnabled = it; savePref("pref_telemetry", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Auto-delete history", "Clear logs after 30 days", autoDeleteHistory) {
                    autoDeleteHistory = it; savePref("auto_delete_history", it)
                }
            }
        }

        // NeuroHawk AI Engine & Connectivity Section
        item {
            var urlIntel by remember { mutableStateOf(NeuroHawkFlags.URL_INTELLIGENCE_ENABLED) }
            var correlationEngine by remember { mutableStateOf(NeuroHawkFlags.CORRELATION_ENGINE_ENABLED) }
            var evidenceReasoning by remember { mutableStateOf(NeuroHawkFlags.EVIDENCE_REASONING_ENABLED) }
            var cloudOptIn by remember { mutableStateOf(NeuroHawkFlags.CLOUD_ANALYSIS_OPTED_IN) }
            var cloudUrl by remember { mutableStateOf(prefs.getString("cloud_api_url", "https://api.sentinelx.app") ?: "https://api.sentinelx.app") }
            var showUrlDialog by remember { mutableStateOf(false) }

            SettingsSection(title = "NeuroHawk AI Engine", icon = Icons.Filled.Memory) {
                SettingsToggle("URL Intelligence Engine", "Entropy, brand distance & typosquatting detection", urlIntel) {
                    urlIntel = it
                    NeuroHawkFlags.saveFlag(context, "flag_url_intelligence", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Cross-App Correlation", "Link multi-stage attacks across SMS, WhatsApp & apps", correlationEngine) {
                    correlationEngine = it
                    NeuroHawkFlags.saveFlag(context, "flag_correlation_engine", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("3-Layer Evidence Reasoning", "Observed facts, inferred findings & confidence scoring", evidenceReasoning) {
                    evidenceReasoning = it
                    NeuroHawkFlags.saveFlag(context, "flag_evidence_reasoning", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                SettingsToggle("Cloud Deep Analysis", "Encrypted secondary ML verification (requires opt-in)", cloudOptIn) {
                    cloudOptIn = it
                    NeuroHawkFlags.saveFlag(context, "flag_cloud_analysis_opted_in", it)
                }
                HorizontalDivider(color = DarkCardBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cloud Endpoint", color = TextPrimary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                        Text(cloudUrl, color = TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { showUrlDialog = true }) {
                        Text("Edit", color = ShieldGreen)
                    }
                }
            }

            if (showUrlDialog) {
                var tempUrl by remember { mutableStateOf(cloudUrl) }
                AlertDialog(
                    onDismissRequest = { showUrlDialog = false },
                    title = { Text("Cloud Inference URL", color = TextPrimary) },
                    text = {
                        Column {
                            Text("Configure FastAPI backend URL (e.g. http://10.0.2.2:8000 for local emulator or your server IP):", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = tempUrl,
                                onValueChange = { tempUrl = it },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            cloudUrl = tempUrl.trim()
                            prefs.edit().putString("cloud_api_url", cloudUrl).apply()
                            showUrlDialog = false
                        }) {
                            Text("Save", color = ShieldGreen)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showUrlDialog = false }) {
                            Text("Cancel", color = TextMuted)
                        }
                    },
                    containerColor = DarkCard
                )
            }
        }

        // About Section
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("About SentinelX AI", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    DetailRow("Version", "1.0.0")
                    DetailRow("AI Engine", "DistilBERT TFLite + Keyword Boost")
                    DetailRow("Privacy", "100% On-Device Processing")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "SentinelX AI uses on-device intelligence to protect you from scams, phishing, and fraud. No data is ever sent to external servers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }

        // Logout Button
        if (authViewModel.isLoggedIn.value) {
            item {
                Button(
                    onClick = { authViewModel.logout() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Logout, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out", color = DangerRed, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Checks whether the SentinelX accessibility service is currently enabled.
 */
private fun isAccessibilityServiceEnabled(context: android.content.Context): Boolean {
    val serviceName = "com.example.minorproject/com.example.minorproject.service.SentinelAccessibilityService"
    val enabledServices = android.provider.Settings.Secure.getString(
        context.contentResolver,
        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return enabledServices.contains(serviceName)
}

@Composable
fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.SemiBold, color = ShieldGreen)
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ShieldGreen,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = SurfaceVariant
            )
        )
    }
}
