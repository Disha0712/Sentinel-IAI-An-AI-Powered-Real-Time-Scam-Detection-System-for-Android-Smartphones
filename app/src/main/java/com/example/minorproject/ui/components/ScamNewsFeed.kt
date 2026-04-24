package com.example.minorproject.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.ui.theme.*

/**
 * REAL Scam Alerts Feed — shows ONLY real detections from ThreatManager.
 * NO hardcoded fake news articles. If no threats detected, shows empty state.
 */
@Composable
fun ScamNewsFeed(modifier: Modifier = Modifier) {
    val allAlerts by ThreatManager.alerts.collectAsState()

    // Show the most recent real alerts (from App Scanner, Link Scanner, etc.)
    val recentAlerts = remember(allAlerts) {
        allAlerts
            .filter { it.riskLevel != RiskLevel.SAFE }
            .sortedByDescending { it.timestamp }
            .take(5)
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Threat Alerts", fontWeight = FontWeight.Bold, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            if (recentAlerts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DangerRed.copy(alpha = 0.15f)
                ) {
                    Text(
                        "${recentAlerts.size} found",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = DangerRed,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (recentAlerts.isEmpty()) {
            // Empty state — no fake news!
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen.copy(alpha = 0.2f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = ShieldGreen,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "No Threats Detected",
                        fontWeight = FontWeight.Bold,
                        color = ShieldGreen,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "All apps are being monitored.\nYou'll see alerts here when threats are detected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        } else {
            recentAlerts.forEach { alert ->
                RealAlertCard(alert)
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun RealAlertCard(alert: com.example.minorproject.data.model.Alert) {
    val severityColor = when (alert.riskLevel) {
        RiskLevel.DANGER -> DangerRed
        RiskLevel.HIGH -> WarningOrange
        RiskLevel.MEDIUM -> InfoBlue
        RiskLevel.LOW -> TextMuted
        RiskLevel.SAFE -> ShieldGreen
    }

    val riskLabel = when (alert.riskLevel) {
        RiskLevel.DANGER -> "CRITICAL"
        RiskLevel.HIGH -> "HIGH"
        RiskLevel.MEDIUM -> "MEDIUM"
        RiskLevel.LOW -> "LOW"
        RiskLevel.SAFE -> "SAFE"
    }

    val timeAgo = remember(alert.timestamp) {
        val diff = System.currentTimeMillis() - alert.timestamp
        when {
            diff < 60_000 -> "Just now"
            diff < 3_600_000 -> "${diff / 60_000} min ago"
            diff < 86_400_000 -> "${diff / 3_600_000} hrs ago"
            else -> "${diff / 86_400_000} days ago"
        }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = severityColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            riskLabel,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = severityColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = SurfaceVariant
                    ) {
                        Text(
                            alert.source,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Text(timeAgo, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(alert.title, fontWeight = FontWeight.SemiBold, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(alert.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 16.sp, maxLines = 2)
        }
    }
}
