package com.example.minorproject.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.minorproject.engine.*
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.ui.components.*
import com.example.minorproject.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// ─────────────────────────────────────────────────────────────────────────────
//  IncidentDetailScreen — Phase 5
//
//  Full incident view showing:
//  - Incident severity and type
//  - Start/last event times
//  - Apps involved
//  - Event sequence timeline (real timestamps from CorrelationEngine)
//  - Individual event assessments
//  - Correlation rationale
//  - Supporting and contradicting evidence
//  - Risk and confidence
//  - Recommended safety actions
//
//  Receives an IncidentReport from CorrelationEngine.
//  All displayed values come from the real IncidentReport object.
//  No fabricated activity.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun IncidentDetailScreen(
    incident: IncidentReport,
    onBack: () -> Unit = {}
) {
    val incidentColor = when {
        incident.combinedRiskScore >= 0.75f -> DangerRed
        incident.combinedRiskScore >= 0.45f -> WarningOrange
        else -> InfoBlue
    }

    val incidentTypeLabel = when (incident.type) {
        IncidentType.STANDALONE -> "Standalone Event"
        IncidentType.RELATED -> "Related Events"
        IncidentType.CROSS_APP -> "Cross-App Attack Pattern"
        IncidentType.URL_CAMPAIGN -> "URL Campaign"
        IncidentType.ESCALATION -> "Escalating Attack Sequence"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ── Back + Header ─────────────────────────────────────────────────────
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text("Incident Report", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(incidentTypeLabel, style = MaterialTheme.typography.bodySmall, color = incidentColor)
                }
            }
        }

        // ── Incident severity card ─────────────────────────────────────────────
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(2.dp, incidentColor.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                .background(incidentColor.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                when (incident.type) {
                                    IncidentType.CROSS_APP -> Icons.Filled.DeviceHub
                                    IncidentType.URL_CAMPAIGN -> Icons.Filled.Link
                                    IncidentType.ESCALATION -> Icons.Filled.TrendingUp
                                    else -> Icons.Filled.Warning
                                },
                                contentDescription = null,
                                tint = incidentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                incidentTypeLabel.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = incidentColor,
                                letterSpacing = 1.sp
                            )
                            Text(
                                incident.correlationRationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = DarkCardBorder)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Metrics row
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        IncidentMetric("Risk Score", "%.0f%%".format(incident.combinedRiskScore * 100), incidentColor)
                        IncidentMetric("Events", incident.eventCount.toString(), TextPrimary)
                        IncidentMetric("Apps", incident.sourceApps.size.toString(), TealAccent)
                        IncidentMetric("Duration", formatDuration(incident.timespanMs), TextSecondary)
                    }
                }
            }
        }

        // ── Apps involved ──────────────────────────────────────────────────────
        item {
            AppsInvolvedCard(apps = incident.sourceApps)
        }

        // ── IMPORTANT NOTICE ─────────────────────────────────────────────────
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = InfoBlue.copy(alpha = 0.06f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, InfoBlue.copy(alpha = 0.25f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = InfoBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Correlation indicates a possible relationship between events, not proof that your account was compromised. Review each event independently before taking action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // ── Event timeline ────────────────────────────────────────────────────
        item {
            Text("Event Timeline", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
        }

        item {
            if (incident.relatedEvents.isEmpty()) {
                AnalysisStateCard(
                    state = AnalysisState.NO_RESULTS,
                    message = "No individual event records available for this incident."
                )
            } else {
                val events = incident.relatedEvents.map { event ->
                    TimelineEvent(
                        timestamp = event.timestamp,
                        appName = event.sourceApp.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                        description = buildEventDescription(event),
                        riskScore = event.threatResult.finalScore,
                        isHighRisk = event.threatResult.level == ThreatLevel.DANGER
                    )
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCard),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        IncidentTimeline(events = events)
                    }
                }
            }
        }

        // ── Individual event assessments ──────────────────────────────────────
        if (incident.relatedEvents.isNotEmpty()) {
            item {
                Text("Event Assessments", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            incident.relatedEvents.forEach { event ->
                item {
                    EventAssessmentCard(event = event)
                }
            }
        }

        // ── Escalation notice ─────────────────────────────────────────────────
        if (incident.escalationDetected) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DangerRed.copy(alpha = 0.06f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.3f))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Escalation detected: Risk scores increased across events. The attacker may be adapting their approach.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed.copy(alpha = 0.9f),
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        // ── Recommended actions ───────────────────────────────────────────────
        item {
            val label = when {
                incident.combinedRiskScore >= 0.75f -> ThreatAssessmentLabel.HIGH_RISK_PHISHING
                incident.combinedRiskScore >= 0.45f -> ThreatAssessmentLabel.SUSPICIOUS
                else -> ThreatAssessmentLabel.UNKNOWN
            }
            RecommendedActionCard(
                primaryAction = buildIncidentAction(incident),
                secondaryActions = buildIncidentSecondaryActions(incident),
                urgency = label
            )
        }

        // Bottom spacing
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

// ── Supporting composables ─────────────────────────────────────────────────

@Composable
private fun IncidentMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun AppsInvolvedCard(apps: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Apps, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Apps Involved", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))
            apps.forEachIndexed { i, app ->
                val appDisplayName = app.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                            .background(TealAccent.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${i + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TealAccent
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(appDisplayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = TextPrimary)
                        Text(app, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
                if (i < apps.size - 1) {
                    Row(modifier = Modifier.padding(start = 42.dp, top = 2.dp, bottom = 2.dp)) {
                        Box(modifier = Modifier.width(2.dp).height(12.dp).background(DarkCardBorder))
                    }
                }
            }
        }
    }
}

@Composable
private fun EventAssessmentCard(event: com.example.minorproject.engine.ThreatEvent) {
    var expanded by remember { mutableStateOf(false) }
    val riskColor = when (event.threatResult.level) {
        ThreatLevel.DANGER -> DangerRed
        ThreatLevel.WARNING -> WarningOrange
        ThreatLevel.SAFE -> SafeGreen
    }
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, riskColor.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(8.dp).clip(CircleShape).background(riskColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        event.sourceApp.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        sdf.format(Date(event.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Text(
                    "${event.threatResult.finalScorePct}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = riskColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    if (event.threatResult.triggeredRules.isNotEmpty()) {
                        Text("Triggered Rules", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Spacer(modifier = Modifier.height(4.dp))
                        event.threatResult.triggeredRules.forEach { rule ->
                            Row(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text("•", color = riskColor, modifier = Modifier.width(14.dp))
                                Text(rule, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                    if (event.extractedDomain.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Domain: ${event.extractedDomain}", style = MaterialTheme.typography.bodySmall, color = TealAccent)
                    }
                    if (event.extractedUpiId.isNotEmpty()) {
                        Text("UPI ID: ${event.extractedUpiId}", style = MaterialTheme.typography.bodySmall, color = WarningOrange)
                    }
                }
            }
        }
    }
}

// ── Helper functions ────────────────────────────────────────────────────────

private fun buildEventDescription(event: com.example.minorproject.engine.ThreatEvent): String {
    val level = when (event.threatResult.level) {
        ThreatLevel.DANGER -> "High-risk event"
        ThreatLevel.WARNING -> "Suspicious event"
        ThreatLevel.SAFE -> "Low-risk event"
    }
    val details = buildList {
        if (event.extractedDomain.isNotEmpty()) add("URL: ${event.extractedDomain}")
        if (event.extractedUpiId.isNotEmpty()) add("UPI: ${event.extractedUpiId}")
        if (event.threatResult.triggeredRules.isNotEmpty()) add(event.threatResult.triggeredRules.first())
    }.joinToString(" • ")
    return if (details.isNotEmpty()) "$level — $details" else level
}

private fun buildIncidentAction(incident: IncidentReport): String = when {
    incident.type == IncidentType.CROSS_APP && incident.combinedRiskScore >= 0.7f ->
        "Multiple apps detected suspicious activity in sequence. This pattern is consistent with a coordinated phishing and OTP theft attempt. Do not share any OTPs, PINs, or account details."
    incident.type == IncidentType.URL_CAMPAIGN ->
        "Multiple messages containing similar suspicious URLs were detected. Do not click any links from these messages. Verify the organization directly through their official website."
    incident.type == IncidentType.ESCALATION ->
        "Risk scores increased across related events. The attacker may be testing approaches. Do not respond to any of these messages."
    incident.combinedRiskScore >= 0.75f ->
        "High-risk incident detected. Do not take any action based on these messages until you have verified their legitimacy through official channels."
    else ->
        "Related events detected. Review each event individually. If you recognize a legitimate sequence (e.g., banking app OTP), no action is needed."
}

private fun buildIncidentSecondaryActions(incident: IncidentReport): List<String> = buildList {
    if (incident.type == IncidentType.CROSS_APP || incident.type == IncidentType.ESCALATION) {
        add("Call the organization's official helpline using the number on their official website, not any number from the messages.")
        add("Report to Cyber Crime Helpline: 1930")
    }
    if (incident.escalationDetected) {
        add("Consider temporarily freezing your UPI / net banking as a precaution.")
    }
}

private fun formatDuration(ms: Long): String = when {
    ms < 60_000 -> "${ms / 1000}s"
    ms < 3_600_000 -> "${ms / 60_000}m"
    else -> "${ms / 3_600_000}h"
}
