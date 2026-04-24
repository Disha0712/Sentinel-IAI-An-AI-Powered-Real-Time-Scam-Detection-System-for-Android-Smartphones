package com.example.minorproject.ui.screens

import androidx.compose.animation.core.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.UrlScanResult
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
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Link, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Link Scanner", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Check URLs for phishing and malware", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // URL Input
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
                        singleLine = true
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
                            Text("Scanning...")
                        } else {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scan URL", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Scanning Animation
        if (viewModel.isScanning.value) {
            item {
                ScanningAnimation()
            }
        }

        // Scan Result
        viewModel.scanResult.value?.let { result ->
            item {
                ScanResultCard(result)
            }
        }

        // Recent Scans
        if (viewModel.scanHistory.isNotEmpty()) {
            item {
                Text("Recent Scans", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            items(viewModel.scanHistory.take(5)) { result ->
                RecentScanItem(result)
            }
        }
    }
}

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
            Text("Analyzing URL...", fontWeight = FontWeight.SemiBold, color = TealAccent)
            Text("Checking domain, SSL, phishing indicators", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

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
                    Text("Risk Analysis", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                    Text(result.domain, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = DarkCardBorder)
            Spacer(modifier = Modifier.height(16.dp))

            // Risk Indicators
            Text("Risk Indicators", fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            result.indicators.forEach { indicator ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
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

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = DarkCardBorder)
            Spacer(modifier = Modifier.height(12.dp))

            // Recommendation
            Text(result.recommendation, style = MaterialTheme.typography.bodyMedium, color = borderColor, lineHeight = 20.sp)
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
                Text(result.domain, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = TextPrimary)
                Text(result.riskLevel.label, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}
