package com.example.minorproject.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.engine.*
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.ui.theme.*

// ─────────────────────────────────────────────────────────────────────────────
//  NeuroHawk Unified Threat Result Components — Phase 2
//
//  All entry points (Chat, LinkScanner, QrScanner, Background monitoring)
//  use these shared composables to present analysis results, ensuring
//  consistent evidence display across the entire application.
//
//  Components:
//   1. ThreatAssessmentLabel — extended vocab: HIGH_RISK_PHISHING, VERIFIED_OFFICIAL, etc.
//   2. ThreatSummaryCard — overall assessment header
//   3. EvidenceList — expandable observed/inferred evidence section
//   4. DomainIdentityCard — org / domain / verification display
//   5. OtpContextCard — OTP intent state display
//   6. ConfidenceIndicator — confidence level badge
//   7. IncidentTimeline — chronological event list
//   8. RecommendedActionCard — action guidance box
//   9. AnalysisStateCard — loading / error / limited / unknown states
//  10. RiskLevelChip — extended vocabulary chip
//  11. SignalBadge — single detected signal (URL, OTP, Brand, etc.)
//  12. UrlIntelCard — structured URL intelligence result
// ─────────────────────────────────────────────────────────────────────────────

// ─────────────────────────────────────────────────────────────────────────────
// 1. Extended Assessment Vocabulary
// ─────────────────────────────────────────────────────────────────────────────

enum class ThreatAssessmentLabel(
    val displayText: String,
    val shortText: String,
    val color: Color,
    val bgColor: Color,
    val icon: ImageVector
) {
    VERIFIED_OFFICIAL("Verified Official Domain", "Verified", VerifiedTeal, VerifiedTealBg, Icons.Filled.Verified),
    LIKELY_LEGITIMATE("Likely Legitimate", "Likely Safe", SafeGreen, SafeGreenBg, Icons.Filled.CheckCircle),
    LOW_RISK("Low Risk", "Low Risk", InfoBlue, Color(0x333B82F6), Icons.Filled.Info),
    SUSPICIOUS("Suspicious", "Suspicious", SuspiciousAmber, SuspiciousAmberBg, Icons.Filled.Warning),
    HIGH_RISK_PHISHING("High-Risk Phishing", "Phishing", PhishingRed, PhishingRedBg, Icons.Filled.GppBad),
    POSSIBLE_BRAND_IMPERSONATION("Possible Brand Impersonation", "Impersonation", ImpersonationOrange, ImpersonationOrangeBg, Icons.Filled.PersonOff),
    POSSIBLE_OTP_THEFT("Possible OTP Theft Attempt", "OTP Theft", OtpTheftRed, OtpTheftRedBg, Icons.Filled.LockOpen),
    UNKNOWN("Domain Unknown — Insufficient Evidence", "Unknown", UnknownGray, UnknownGrayBg, Icons.Filled.HelpOutline),
    LIMITED_ANALYSIS("Limited Analysis — External Checks Unavailable", "Limited", LimitedBlue, LimitedBlueBg, Icons.Filled.CloudOff),
    ANALYSIS_FAILED("Analysis Failed", "Failed", UnknownGray, UnknownGrayBg, Icons.Filled.ErrorOutline);

    companion object {
        fun fromThreatResult(result: ThreatResult, urlIntel: UrlIntelResult? = null): ThreatAssessmentLabel {
            // Domain verification takes precedence if URL intel is available
            if (urlIntel != null) {
                if (urlIntel.domainVerification == DomainVerificationState.OFFICIAL_VERIFIED) {
                    // Official domain but still run other risk checks
                    if (result.level == ThreatLevel.SAFE) return VERIFIED_OFFICIAL
                }
                if (urlIntel.impersonationSuspected && result.level != ThreatLevel.SAFE) {
                    return POSSIBLE_BRAND_IMPERSONATION
                }
            }

            // Check OTP rules
            if (result.triggeredRules.any { it.contains("OTP_THEFT") } && result.level == ThreatLevel.DANGER) {
                return POSSIBLE_OTP_THEFT
            }

            return when (result.level) {
                ThreatLevel.DANGER -> HIGH_RISK_PHISHING
                ThreatLevel.WARNING -> {
                    when {
                        result.finalScorePct >= 60 -> SUSPICIOUS
                        urlIntel?.domainVerification == DomainVerificationState.UNKNOWN -> UNKNOWN
                        else -> SUSPICIOUS
                    }
                }
                ThreatLevel.SAFE -> {
                    when {
                        result.finalScorePct <= 15 -> LIKELY_LEGITIMATE
                        else -> LOW_RISK
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. ThreatSummaryCard — overall assessment header
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ThreatSummaryCard(
    result: ThreatResult,
    urlIntel: UrlIntelResult? = null,
    evidenceReport: EvidenceReport? = null,
    onViewDetails: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val label = ThreatAssessmentLabel.fromThreatResult(result, urlIntel)
    val confidence = evidenceReport?.confidence

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(2.dp, label.color.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Assessment label row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(label.bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(label.icon, contentDescription = null, tint = label.color, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        label.displayText.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = label.color,
                        letterSpacing = 1.sp
                    )
                    if (evidenceReport != null) {
                        Text(
                            evidenceReport.headline,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (confidence != null) {
                    ConfidenceIndicator(confidence)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = DarkCardBorder)
            Spacer(modifier = Modifier.height(12.dp))

            // Risk & Confidence row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RiskScoreBox(label = "Risk Score", value = "${result.finalScorePct}%", color = label.color)
                if (confidence != null) {
                    RiskScoreBox(
                        label = "Confidence",
                        value = confidence.name,
                        color = when (confidence) {
                            ConfidenceLevel.HIGH -> ShieldGreen
                            ConfidenceLevel.MODERATE -> WarningOrange
                            ConfidenceLevel.LOW -> LimitedBlue
                            ConfidenceLevel.UNCERTAIN -> UnknownGray
                        }
                    )
                }
                RiskScoreBox(
                    label = "Analysis",
                    value = "${result.processingTimeMs}ms",
                    color = TextSecondary
                )
            }

            // View Details button
            if (onViewDetails != null) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onViewDetails,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, label.color.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = label.color)
                ) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View Evidence", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun RiskScoreBox(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. EvidenceList — expandable observed/inferred evidence
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun EvidenceList(
    evidenceReport: EvidenceReport,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header row (tappable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Insights,
                    contentDescription = null,
                    tint = TealAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Why this result?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = TextSecondary
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))

                    // Layer 1: Observed facts
                    if (evidenceReport.observed.isNotEmpty()) {
                        EvidenceSection(
                            title = "Observed",
                            subtitle = "What the system measured",
                            icon = Icons.Filled.Visibility,
                            iconColor = InfoBlue
                        ) {
                            evidenceReport.observed.forEach { fact ->
                                EvidenceItem(
                                    label = fact.signal,
                                    description = fact.measurement,
                                    value = if (fact.isAvailable) "%.0f%%".format(fact.value * 100) else "Not checked",
                                    available = fact.isAvailable,
                                    positive = fact.value > 0.5f
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Layer 2: Inferred findings
                    if (evidenceReport.inferred.isNotEmpty()) {
                        EvidenceSection(
                            title = "Inferred",
                            subtitle = "What the observations suggest",
                            icon = Icons.Filled.Psychology,
                            iconColor = WarningOrange
                        ) {
                            evidenceReport.inferred.forEach { finding ->
                                EvidenceItem(
                                    label = finding.finding,
                                    description = "Based on: ${finding.basedOn.joinToString(", ")}",
                                    value = "Strength: %.0f%%".format(finding.strength * 100),
                                    available = true,
                                    positive = finding.strength > 0.5f
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Layer 3: Assessment rationale
                    Text(
                        "Assessment Rationale",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        evidenceReport.confidenceRationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )

                    // Bullets
                    if (evidenceReport.bullets.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        evidenceReport.bullets.forEach { bullet ->
                            Row(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text("•", color = TealAccent, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(16.dp))
                                Text(bullet, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvidenceSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    content: @Composable () -> Unit
) {
    Row(modifier = Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = iconColor)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
    content()
}

@Composable
private fun EvidenceItem(
    label: String,
    description: String,
    value: String,
    available: Boolean,
    positive: Boolean
) {
    val indicatorColor = when {
        !available -> UnknownGray
        positive -> DangerRed
        else -> SafeGreen
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(indicatorColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = TextPrimary)
            Text(description, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Text(
            if (!available) "Not checked" else value,
            style = MaterialTheme.typography.labelSmall,
            color = if (!available) UnknownGray else indicatorColor,
            fontWeight = FontWeight.Medium
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. DomainIdentityCard — org / domain / verification display
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun DomainIdentityCard(
    urlIntel: UrlIntelResult,
    modifier: Modifier = Modifier
) {
    val (verificationColor, verificationLabel, verificationIcon) = when (urlIntel.domainVerification) {
        DomainVerificationState.OFFICIAL_VERIFIED ->
            Triple(VerifiedTeal, "Verified Official Domain", Icons.Filled.Verified)
        DomainVerificationState.OFFICIAL_MISMATCH ->
            Triple(DangerRed, "Domain Does Not Match Official Record", Icons.Filled.GppBad)
        DomainVerificationState.UNKNOWN ->
            Triple(UnknownGray, "Domain Not in Verified Registry", Icons.Filled.HelpOutline)
        DomainVerificationState.UNPARSEABLE ->
            Triple(UnknownGray, "URL Could Not Be Parsed", Icons.Filled.ErrorOutline)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, verificationColor.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Title
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Domain, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Domain Identity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Domain display
            DomainRow("URL analyzed", urlIntel.rawUrl.take(60) + if (urlIntel.rawUrl.length > 60) "…" else "", isUrl = true)
            DomainRow("Registered domain", urlIntel.registeredDomain, isUrl = false)

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = DarkCardBorder)
            Spacer(modifier = Modifier.height(8.dp))

            // Verification result
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(verificationColor.copy(alpha = 0.08f))
                    .border(1.dp, verificationColor.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(verificationIcon, contentDescription = null, tint = verificationColor, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    verificationLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = verificationColor,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Impersonation / typosquatting indicators
            if (urlIntel.impersonationSuspected || urlIntel.typosquattingDetected) {
                Spacer(modifier = Modifier.height(8.dp))
                if (urlIntel.impersonationSuspected) {
                    SignalBadge(
                        label = "Possible Brand Impersonation",
                        icon = Icons.Filled.PersonOff,
                        color = ImpersonationOrange
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (urlIntel.typosquattingDetected) {
                    SignalBadge(
                        label = "Typosquatting / Deceptive Characters Detected",
                        icon = Icons.Filled.VisibilityOff,
                        color = DangerRed
                    )
                }
            }
        }
    }
}

@Composable
private fun DomainRow(label: String, value: String, isUrl: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            modifier = Modifier.width(130.dp)
        )
        Text(
            value,
            style = if (isUrl) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            },
            color = if (isUrl) TextSecondary else TealAccent,
            modifier = Modifier.weight(1f)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. OtpContextCard — OTP intent state display
// ─────────────────────────────────────────────────────────────────────────────

enum class OtpIntentState(val displayText: String, val description: String, val color: Color) {
    LEGITIMATE_OTP_NOTIFICATION(
        "Legitimate OTP Notification",
        "Message appears to be a standard OTP delivery with protective wording.",
        SafeGreen
    ),
    OTP_SECURITY_WARNING(
        "OTP Security Warning",
        "Message contains security guidance about not sharing OTPs.",
        InfoBlue
    ),
    OTP_VERIFICATION(
        "OTP Verification Request",
        "OTP entry requested — verify you are on the official app or website.",
        WarningOrange
    ),
    OTP_DISCLOSURE_REQUEST(
        "OTP Disclosure Request — High Risk",
        "Someone or a website is asking you to share or enter your OTP.",
        DangerRed
    ),
    OTP_THEFT_ATTEMPT(
        "Possible OTP Theft Attempt",
        "Message asks you to share your OTP with another person, agent, or external service.",
        OtpTheftRed
    ),
    OTP_UNKNOWN(
        "OTP Context Uncertain",
        "OTP detected but intent could not be determined from the message text.",
        UnknownGray
    );

    companion object {
        fun fromRules(rules: List<String>, finalScore: Float): OtpIntentState? {
            val hasOtp = rules.any { it.contains("OTP") }
            if (!hasOtp) return null

            return when {
                rules.any { it == "OTP_THEFT" } && finalScore >= 0.90f -> OTP_THEFT_ATTEMPT
                rules.any { it == "OTP_THEFT" } && finalScore >= 0.70f -> OTP_DISCLOSURE_REQUEST
                rules.any { it == "OTP_THEFT" } -> OTP_VERIFICATION
                else -> LEGITIMATE_OTP_NOTIFICATION
            }
        }
    }
}

@Composable
fun OtpContextCard(
    otpState: OtpIntentState,
    modifier: Modifier = Modifier
) {
    val bgColor = otpState.color.copy(alpha = 0.08f)
    val borderColor = otpState.color.copy(alpha = 0.35f)
    val icon = when (otpState) {
        OtpIntentState.LEGITIMATE_OTP_NOTIFICATION -> Icons.Filled.LockPerson
        OtpIntentState.OTP_SECURITY_WARNING -> Icons.Filled.Security
        OtpIntentState.OTP_VERIFICATION -> Icons.Filled.Lock
        OtpIntentState.OTP_DISCLOSURE_REQUEST -> Icons.Filled.LockOpen
        OtpIntentState.OTP_THEFT_ATTEMPT -> Icons.Filled.GppBad
        OtpIntentState.OTP_UNKNOWN -> Icons.Filled.HelpOutline
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, contentDescription = null, tint = otpState.color, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    "OTP Analysis",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Text(
                    otpState.displayText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = otpState.color
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    otpState.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. ConfidenceIndicator — badge showing confidence level
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun ConfidenceIndicator(level: ConfidenceLevel, modifier: Modifier = Modifier) {
    val (color, label) = when (level) {
        ConfidenceLevel.HIGH -> ShieldGreen to "High"
        ConfidenceLevel.MODERATE -> WarningOrange to "Moderate"
        ConfidenceLevel.LOW -> LimitedBlue to "Low"
        ConfidenceLevel.UNCERTAIN -> UnknownGray to "Uncertain"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.12f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
            Text(
                "Conf. $label",
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 7. IncidentTimeline — chronological event list for correlation incidents
// ─────────────────────────────────────────────────────────────────────────────

data class TimelineEvent(
    val timestamp: Long,
    val appName: String,
    val description: String,
    val riskScore: Float,
    val isHighRisk: Boolean
)

@Composable
fun IncidentTimeline(
    events: List<TimelineEvent>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        events.forEachIndexed { index, event ->
            Row(modifier = Modifier.fillMaxWidth()) {
                // Timeline column
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(32.dp)
                ) {
                    // Dot
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (event.isHighRisk) DangerRed else WarningOrange)
                    )
                    // Line (not for last item)
                    if (index < events.size - 1) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(40.dp)
                                .background(DarkCardBorder)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Event card
                Column(modifier = Modifier.weight(1f).padding(bottom = if (index < events.size - 1) 8.dp else 0.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            event.appName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Text(
                            formatTimestamp(event.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Text(
                        event.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

private fun formatTimestamp(timestamp: Long): String {
    val sdf = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
    return sdf.format(java.util.Date(timestamp))
}

// ─────────────────────────────────────────────────────────────────────────────
// 8. RecommendedActionCard — safety guidance box
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun RecommendedActionCard(
    primaryAction: String,
    secondaryActions: List<String> = emptyList(),
    urgency: ThreatAssessmentLabel = ThreatAssessmentLabel.UNKNOWN,
    modifier: Modifier = Modifier
) {
    val color = urgency.color

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.06f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ShieldMoon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Recommended Action",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = color
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                primaryAction,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                lineHeight = 22.sp
            )
            if (secondaryActions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                secondaryActions.forEach { action ->
                    Row(modifier = Modifier.padding(vertical = 2.dp)) {
                        Text("→", color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(20.dp))
                        Text(action, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 9. AnalysisStateCard — loading / error / limited / unknown states
// ─────────────────────────────────────────────────────────────────────────────

enum class AnalysisState {
    LOADING,
    NO_RESULTS,
    UNKNOWN,
    LIMITED_ANALYSIS,
    NO_NETWORK,
    PERMISSION_UNAVAILABLE,
    ERROR;
}

@Composable
fun AnalysisStateCard(
    state: AnalysisState,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (icon, title, subtitle, color) = when (state) {
        AnalysisState.LOADING -> Quadruple(Icons.Filled.Radar, "Analyzing…", message ?: "Checking domain, URL structure, and threat signals", ShieldGreen)
        AnalysisState.NO_RESULTS -> Quadruple(Icons.Filled.VerifiedUser, "No Threats Detected", message ?: "Analysis complete — no threat signals found.", ShieldGreen)
        AnalysisState.UNKNOWN -> Quadruple(Icons.Filled.HelpOutline, "Unknown Domain", message ?: "This domain is not in the verified registry. Insufficient evidence to classify as safe or unsafe.", UnknownGray)
        AnalysisState.LIMITED_ANALYSIS -> Quadruple(Icons.Filled.CloudOff, "Limited Analysis", message ?: "External domain checks are unavailable. Local URL analysis completed. This result is limited.", LimitedBlue)
        AnalysisState.NO_NETWORK -> Quadruple(Icons.Filled.WifiOff, "No Network", message ?: "External checks require network access. Local analysis only.", LimitedBlue)
        AnalysisState.PERMISSION_UNAVAILABLE -> Quadruple(Icons.Filled.Lock, "Permission Required", message ?: "Accessibility service is not enabled. Real-time monitoring is inactive.", WarningOrange)
        AnalysisState.ERROR -> Quadruple(Icons.Filled.ErrorOutline, "Analysis Failed", message ?: "An error occurred during analysis. Local results may still be available.", DangerRed)
    }

    val isLoading = state == AnalysisState.LOADING
    val infiniteTransition = rememberInfiniteTransition(label = "loading")
    val rotation by if (isLoading) {
        infiniteTransition.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(1500, easing = LinearEasing)),
            label = "spin"
        )
    } else {
        remember { mutableFloatStateOf(0f) }.let { mutableFloatStateOf(it.floatValue) }
        mutableFloatStateOf(0f).let { derivedStateOf { it.floatValue } }
        // Fallback — won't animate when not loading
        infiniteTransition.animateFloat(
            0f, 0f,
            infiniteRepeatable(tween(10000)),
            label = "noop"
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                lineHeight = 18.sp
            )
            if (onRetry != null && state == AnalysisState.ERROR) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onRetry,
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

// Helper for AnalysisStateCard destructuring
private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
private operator fun <A, B, C, D> Quadruple<A, B, C, D>.component1() = first
private operator fun <A, B, C, D> Quadruple<A, B, C, D>.component2() = second
private operator fun <A, B, C, D> Quadruple<A, B, C, D>.component3() = third
private operator fun <A, B, C, D> Quadruple<A, B, C, D>.component4() = fourth

// ─────────────────────────────────────────────────────────────────────────────
// 10. RiskLevelChip — extended vocabulary chip
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun RiskLevelChip(
    label: ThreatAssessmentLabel,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = label.bgColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, label.color.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(label.icon, contentDescription = null, tint = label.color, modifier = Modifier.size(14.dp))
            Text(
                label.shortText,
                style = MaterialTheme.typography.labelSmall,
                color = label.color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 11. SignalBadge — a single detected signal indicator
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SignalBadge(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 12. UrlIntelCard — full URL intelligence summary for Link Scanner and Chat
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun UrlIntelCard(
    urlIntel: UrlIntelResult,
    onViewFullDetails: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Domain identity section
        DomainIdentityCard(urlIntel = urlIntel)

        // URL signals list
        if (urlIntel.observed.isNotEmpty() || urlIntel.inferred.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "URL Signals",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    urlIntel.observed.forEach { obs ->
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.padding(top = 5.dp).size(5.dp).clip(CircleShape).background(WarningOrange))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(obs, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 18.sp)
                        }
                    }
                    urlIntel.inferred.forEach { inf ->
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.padding(top = 5.dp).size(5.dp).clip(CircleShape).background(DangerRed))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(inf, style = MaterialTheme.typography.bodySmall, color = DangerRed.copy(alpha = 0.85f), lineHeight = 18.sp)
                        }
                    }
                }
            }
        }

        // View full details button
        if (onViewFullDetails != null) {
            OutlinedButton(
                onClick = onViewFullDetails,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, TealAccent.copy(alpha = 0.4f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TealAccent)
            ) {
                Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Full Domain Intelligence Report", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
