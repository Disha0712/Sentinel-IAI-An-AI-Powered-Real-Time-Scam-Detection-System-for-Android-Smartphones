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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.Alert
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.ui.theme.*

@Composable
fun HistoryScreen(
    onBack: () -> Unit = {}
) {
    // Observe REAL alerts from ThreatManager
    val allAlerts by ThreatManager.alerts.collectAsState()
    val sortedAlerts = remember(allAlerts) { allAlerts.sortedByDescending { it.timestamp } }

    var selectedFilter by remember { mutableStateOf<RiskLevel?>(null) }

    val filteredAlerts = if (selectedFilter != null) {
        sortedAlerts.filter { it.riskLevel == selectedFilter }
    } else {
        sortedAlerts
    }

    // Stats from real data
    val totalAlerts = sortedAlerts.size
    val highRiskCount = sortedAlerts.count { it.riskLevel == RiskLevel.DANGER || it.riskLevel == RiskLevel.HIGH }
    val mediumRiskCount = sortedAlerts.count { it.riskLevel == RiskLevel.MEDIUM }
    val safeCount = sortedAlerts.count { it.riskLevel == RiskLevel.SAFE || it.riskLevel == RiskLevel.LOW }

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
                Icon(Icons.Filled.History, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Alert History", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        if (totalAlerts == 0) "No alerts recorded yet" else "$totalAlerts alerts detected",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Stats chips (real data)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryStatChip("All", totalAlerts, selectedFilter == null, ShieldGreen) { selectedFilter = null }
                HistoryStatChip("High", highRiskCount, selectedFilter == RiskLevel.HIGH || selectedFilter == RiskLevel.DANGER, DangerRed) {
                    selectedFilter = if (selectedFilter == RiskLevel.HIGH) null else RiskLevel.HIGH
                }
                HistoryStatChip("Medium", mediumRiskCount, selectedFilter == RiskLevel.MEDIUM, WarningOrange) {
                    selectedFilter = if (selectedFilter == RiskLevel.MEDIUM) null else RiskLevel.MEDIUM
                }
                HistoryStatChip("Safe", safeCount, selectedFilter == RiskLevel.SAFE, SafeGreen) {
                    selectedFilter = if (selectedFilter == RiskLevel.SAFE) null else RiskLevel.SAFE
                }
            }
        }

        // Alert items — REAL data from ThreatManager
        if (filteredAlerts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCard),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = ShieldGreen.copy(alpha = 0.6f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            if (selectedFilter != null) "No ${selectedFilter?.label ?: ""} alerts" else "No Alerts Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            if (selectedFilter != null) "Try a different filter" else "SentinelX is monitoring your apps. Alerts will appear here when threats are detected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            items(filteredAlerts, key = { it.id }) { alert ->
                HistoryAlertItem(alert)
            }
        }
    }
}

@Composable
fun HistoryAlertItem(alert: Alert) {
    val riskColor = when (alert.riskLevel) {
        RiskLevel.DANGER -> DangerRed
        RiskLevel.HIGH -> DangerRed
        RiskLevel.MEDIUM -> WarningOrange
        RiskLevel.LOW -> InfoBlue
        RiskLevel.SAFE -> SafeGreen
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

    val timeAgo = remember(alert.timestamp) {
        val diff = System.currentTimeMillis() - alert.timestamp
        when {
            diff < 60_000 -> "Just now"
            diff < 3_600_000 -> "${diff / 60_000} min ago"
            diff < 86_400_000 -> "${diff / 3_600_000} hrs ago"
            diff < 604_800_000 -> "${diff / 86_400_000} days ago"
            else -> "${diff / 604_800_000} weeks ago"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Risk color indicator
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(riskColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(alertIcon, contentDescription = null, tint = riskColor, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        alert.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    // Risk score badge
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = riskColor.copy(alpha = 0.15f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, riskColor.copy(alpha = 0.3f))
                    ) {
                        Text(
                            "${alert.riskScore}%",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = riskColor
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(alert.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, lineHeight = 16.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SurfaceVariant
                    ) {
                        Text(
                            alert.source,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Text(timeAgo, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
        }
    }
}

@Composable
fun HistoryStatChip(
    label: String,
    count: Int,
    isSelected: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    FilterChip(
        onClick = onClick,
        selected = isSelected,
        label = { Text("$label ($count)", style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = if (isSelected) color.copy(alpha = 0.15f) else SurfaceVariant,
            labelColor = if (isSelected) color else TextMuted,
            selectedContainerColor = color.copy(alpha = 0.15f),
            selectedLabelColor = color
        ),
        border = FilterChipDefaults.filterChipBorder(
            borderColor = if (isSelected) color.copy(alpha = 0.3f) else DarkCardBorder,
            enabled = true,
            selected = isSelected,
            selectedBorderColor = color.copy(alpha = 0.3f)
        )
    )
}
