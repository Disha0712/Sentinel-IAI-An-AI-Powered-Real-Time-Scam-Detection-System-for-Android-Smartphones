package com.example.minorproject.ui.screens

import androidx.compose.animation.core.*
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.ui.theme.*
import com.example.minorproject.viewmodel.AppScannerViewModel

@Composable
fun AppScannerScreen(
    viewModel: AppScannerViewModel = viewModel(),
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val isScanning = viewModel.isScanning.value
    val scanProgress = viewModel.scanProgress.value
    val currentApp = viewModel.currentApp.value
    val scanResults = viewModel.scanResults.value
    val scanComplete = viewModel.scanComplete.value

    // Spinning animation for scanner icon
    val infiniteTransition = rememberInfiniteTransition(label = "scan")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "rotation"
    )

    // Stats
    val safeCount = scanResults.count { it.riskLevel == RiskLevel.SAFE }
    val lowCount = scanResults.count { it.riskLevel == RiskLevel.LOW }
    val mediumCount = scanResults.count { it.riskLevel == RiskLevel.MEDIUM }
    val highCount = scanResults.count { it.riskLevel == RiskLevel.HIGH || it.riskLevel == RiskLevel.DANGER }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("AI App Scanner", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Deep scan installed apps for threats", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // Scanner Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (isScanning) TealAccent.copy(alpha = 0.4f) else DarkCardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Scanner icon with glow
                    Box(
                        modifier = Modifier.size(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(100.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            (if (isScanning) TealAccent else ShieldGreen).copy(alpha = 0.15f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Icon(
                            if (isScanning) Icons.Filled.Radar else Icons.Filled.Security,
                            contentDescription = null,
                            tint = if (isScanning) TealAccent else ShieldGreen,
                            modifier = Modifier
                                .size(48.dp)
                                .then(if (isScanning) Modifier.rotate(rotation) else Modifier)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (isScanning) {
                        Text("Scanning...", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TealAccent)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(currentApp, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { scanProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = TealAccent,
                            trackColor = SurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${(scanProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    } else if (scanComplete) {
                        val mainColor = if (highCount > 0) DangerRed else ShieldGreen
                        Text(
                            if (highCount > 0) "Threats Found!" else "All Clear!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = mainColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${scanResults.size} apps scanned",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        Text("Ready to Scan", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Analyze installed apps for security risks", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { viewModel.startScan(context) },
                        enabled = !isScanning,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (scanComplete && highCount == 0) ShieldGreen else TealAccent,
                            disabledContainerColor = TealAccent.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            if (scanComplete) Icons.Filled.Refresh else Icons.Filled.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isScanning) "Scanning..." else if (scanComplete) "Scan Again" else "Start Full Scan",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Results summary (only when scan complete)
        if (scanComplete) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScanStatChip("Safe", safeCount, ShieldGreen, Modifier.weight(1f))
                    ScanStatChip("Low", lowCount, InfoBlue, Modifier.weight(1f))
                    ScanStatChip("Medium", mediumCount, WarningOrange, Modifier.weight(1f))
                    ScanStatChip("High", highCount, DangerRed, Modifier.weight(1f))
                }
            }

            // Results header
            item {
                Text(
                    "Scan Results",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            // App result cards
            items(scanResults, key = { it.packageName }) { result ->
                AppScanResultCard(result)
            }
        }
    }
}

@Composable
fun ScanStatChip(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun AppScanResultCard(result: AppScannerViewModel.AppScanResult) {
    val riskColor = when (result.riskLevel) {
        RiskLevel.DANGER -> DangerRed
        RiskLevel.HIGH -> DangerRed
        RiskLevel.MEDIUM -> WarningOrange
        RiskLevel.LOW -> InfoBlue
        RiskLevel.SAFE -> ShieldGreen
    }

    val categoryIcon = getAppIcon(result.category)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCard),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (result.riskLevel == RiskLevel.SAFE) DarkCardBorder else riskColor.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // App icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(riskColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(categoryIcon, contentDescription = null, tint = riskColor, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        result.appName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    // Risk badge
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = riskColor.copy(alpha = 0.15f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, riskColor.copy(alpha = 0.3f))
                    ) {
                        Text(
                            result.riskLevel.label,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = riskColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Issues
                result.issues.forEach { issue ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 1.dp)
                    ) {
                        Icon(
                            if (issue == "No issues found") Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (issue == "No issues found") ShieldGreen else riskColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            issue,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Metadata row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SurfaceVariant
                    ) {
                        Text(
                            result.installSource,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Text(
                        "${result.dangerousPermissions} permissions",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
