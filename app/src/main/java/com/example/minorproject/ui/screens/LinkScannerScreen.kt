package com.example.minorproject.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.UrlScanResult
import com.example.minorproject.engine.NeuroHawkFlags
import com.example.minorproject.engine.UrlIntelResult
import com.example.minorproject.ui.components.*
import com.example.minorproject.ui.theme.*
import com.example.minorproject.viewmodel.LinkScannerViewModel

@Composable
fun LinkScannerScreen(viewModel: LinkScannerViewModel = viewModel()) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ── Header ────────────────────────────────────────────────────────────
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Link, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("URL Intelligence", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text("Domain identity, brand verification & threat analysis", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                // Feature flag indicator
                if (NeuroHawkFlags.URL_INTELLIGENCE_ENABLED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ShieldGreen))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Deep URL intelligence active", style = MaterialTheme.typography.labelSmall, color = ShieldGreen)
                    }
                }
            }
        }

        // ── URL Input ─────────────────────────────────────────────────────────
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = viewModel.urlInput.value,
                        onValueChange = { viewModel.urlInput.value = it },
                        placeholder = { Text("Paste suspicious URL here...", color = TextMuted) },
                        leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, tint = TextMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                            cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = false,
                        maxLines = 3
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.scanUrl(viewModel.urlInput.value) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                        shape = RoundedCornerShape(12.dp),
                        enabled = viewModel.urlInput.value.isNotBlank() && !viewModel.isScanning.value
                    ) {
                        if (viewModel.isScanning.value) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyzing Domain...")
                        } else {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyze URL", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // ── Scanning Animation ─────────────────────────────────────────────────
        if (viewModel.isScanning.value) {
            item {
                ScanningAnimation()
            }
        }

        // ── Scan Result — unified components ──────────────────────────────────
        viewModel.scanResult.value?.let { result ->
            item {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 })
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Legacy result card — always shown
                        ScanResultCard(result)

                        // UrlIntelligenceEngine enrichment — shown when flag ON
                        if (NeuroHawkFlags.URL_INTELLIGENCE_ENABLED) {
                            viewModel.lastUrlIntelResult.value?.let { intel ->
                                UrlIntelCard(
                                    urlIntel = intel,
                                    onViewFullDetails = null // Phase 6: wire to UrlThreatDetailScreen
                                )
                            }
                        }

                        // Recommended action derived from result
                        val action = buildUrlRecommendedAction(result, viewModel.lastUrlIntelResult.value)
                        val label = buildUrlAssessmentLabel(result, viewModel.lastUrlIntelResult.value)
                        RecommendedActionCard(primaryAction = action, urgency = label)
                    }
                }
            }
        }

        // ── Recent Scans ──────────────────────────────────────────────────────
        if (viewModel.scanHistory.isNotEmpty()) {
            item {
                Text("Recent Scans", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            items(viewModel.scanHistory.take(5)) { result ->
                RecentScanItem(result)
            }
        }

        // ── Limited analysis notice (when intel disabled) ─────────────────────
        if (!NeuroHawkFlags.URL_INTELLIGENCE_ENABLED && viewModel.scanResult.value != null) {
            item {
                AnalysisStateCard(
                    state = AnalysisState.LIMITED_ANALYSIS,
                    message = "Deep URL intelligence is disabled. Enable it in Settings → NeuroHawk Labs for domain identity verification and brand impersonation detection."
                )
            }
        }
    }
}

// Helper builders for URL assessment
private fun buildUrlRecommendedAction(result: UrlScanResult, intel: UrlIntelResult?): String {
    return when {
        intel != null && intel.impersonationSuspected ->
            "This URL claims to represent an organization but the registered domain does not match the official record. Do not enter personal information, OTPs, or payment details."
        intel != null && intel.typosquattingDetected ->
            "This domain uses deceptive characters that make it appear similar to a trusted website. Verify the URL carefully before proceeding."
        intel != null && intel.domainVerification.name == "OFFICIAL_VERIFIED" ->
            "The domain matches the official verified record. Exercise normal caution — verify you navigated to this URL yourself."
        result.riskLevel >= RiskLevel.HIGH ->
            "High risk indicators detected. Do not proceed to this URL. Verify the organization's address independently from official sources."
        result.riskLevel == RiskLevel.MEDIUM ->
            "Suspicious indicators detected. Verify this URL through an independent official source before taking any action."
        else ->
            "The domain was not found in the verified registry. Insufficient evidence to confirm safety. Proceed with caution."
    }
}

private fun buildUrlAssessmentLabel(result: UrlScanResult, intel: UrlIntelResult?): ThreatAssessmentLabel {
    return when {
        intel?.impersonationSuspected == true -> ThreatAssessmentLabel.POSSIBLE_BRAND_IMPERSONATION
        intel?.domainVerification?.name == "OFFICIAL_VERIFIED" -> ThreatAssessmentLabel.VERIFIED_OFFICIAL
        intel?.domainVerification?.name == "UNKNOWN" -> ThreatAssessmentLabel.UNKNOWN
        result.riskLevel >= RiskLevel.DANGER -> ThreatAssessmentLabel.HIGH_RISK_PHISHING
        result.riskLevel == RiskLevel.HIGH -> ThreatAssessmentLabel.SUSPICIOUS
        result.riskLevel == RiskLevel.MEDIUM -> ThreatAssessmentLabel.SUSPICIOUS
        else -> ThreatAssessmentLabel.UNKNOWN
    }
}

// ─── Scanning Animation (preserved) ─────────────────────────────────────────

@Composable
fun ScanningAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "scan")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(1500, easing = LinearEasing)),
        label = "rotate"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.Radar,
                contentDescription = null,
                tint = ShieldGreen,
                modifier = Modifier.size(48.dp).rotate(rotation)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Analyzing Domain...", fontWeight = FontWeight.SemiBold, color = TealAccent)
            Text("Checking domain registry, brand identity, and threat signals", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

// ─── Legacy ScanResultCard (preserved, extended) ──────────────────────────────

@Composable
fun ScanResultCard(result: UrlScanResult) {
    val (borderColor, bgColor) = when (result.riskLevel) {
        RiskLevel.DANGER -> DangerRed to DangerRedBg
        RiskLevel.HIGH -> DangerRed to DangerRedBg
        RiskLevel.MEDIUM -> WarningOrange to WarningOrangeBg
        RiskLevel.LOW -> InfoBlue to Color(0x333B82F6)
        RiskLevel.SAFE -> SafeGreen to SafeGreenBg
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(2.dp, borderColor.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // Risk Score Circle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("URL Analysis", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                    Text(
                        result.domain,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = TextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(bgColor)
                        .border(3.dp, borderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${result.riskScore}%",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = borderColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            RiskBadge(result.riskLevel, result.riskScore)

            Spacer(modifier = Modifier.height(16.dp))

            // SSL Status
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (result.sslStatus.contains("✓")) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = if (result.sslStatus.contains("✓")) SafeGreen else DangerRed,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("SSL: ${result.sslStatus}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }

            if (result.indicators.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = DarkCardBorder)
                Spacer(modifier = Modifier.height(16.dp))

                // Risk Indicators
                Text("Risk Indicators", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                result.indicators.forEach { indicator ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        val indicatorColor = when (indicator.severity) {
                            RiskLevel.DANGER, RiskLevel.HIGH -> DangerRed
                            RiskLevel.MEDIUM -> WarningOrange
                            RiskLevel.LOW -> InfoBlue
                            RiskLevel.SAFE -> SafeGreen
                        }
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(indicatorColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(indicator.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = TextPrimary)
                            Text(indicator.description, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecentScanItem(result: UrlScanResult) {
    val color = when (result.riskLevel) {
        RiskLevel.DANGER, RiskLevel.HIGH -> DangerRed
        RiskLevel.MEDIUM -> WarningOrange
        RiskLevel.LOW -> InfoBlue
        RiskLevel.SAFE -> SafeGreen
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text("${result.riskScore}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    result.domain,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Text(result.riskLevel.label, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}
