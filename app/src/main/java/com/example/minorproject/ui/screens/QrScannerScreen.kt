package com.example.minorproject.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.ai.QrAnalyzer
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.ui.screens.qr.CameraQrScanner
import com.example.minorproject.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun QrScannerScreen(
    onNavigateToLinkScanner: () -> Unit = {}
) {
    var inputText by remember { mutableStateOf("") }
    var isScanning by remember { mutableStateOf(false) }
    var scanResult by remember { mutableStateOf<QrAnalyzer.QrAnalysisResult?>(null) }
    var showCamera by remember { mutableStateOf(true) }
    var cameraScannedOnce by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("QR & Link Scanner", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Scan QR codes and analyze links for threats", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // Camera QR Scanner
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(2.dp, ShieldGreen.copy(alpha = 0.3f))
            ) {
                if (showCamera) {
                    CameraQrScanner(
                        onQrCodeScanned = { qrContent ->
                            if (!cameraScannedOnce) {
                                cameraScannedOnce = true
                                inputText = qrContent
                                showCamera = false
                                isScanning = true
                                scope.launch {
                                    delay(800)
                                    scanResult = QrAnalyzer.analyzeQrContent(qrContent)
                                    isScanning = false
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    // Show scanned state
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = ShieldGreen,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("QR Code Scanned!", fontWeight = FontWeight.SemiBold, color = ShieldGreen)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    showCamera = true
                                    cameraScannedOnce = false
                                    scanResult = null
                                    inputText = ""
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ShieldGreen)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Again", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Manual Input Section
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Manual QR/Link Input", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Paste QR content, UPI link, or URL to analyze", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("upi://pay?pa=...  or  https://...", color = TextMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ShieldGreen, unfocusedBorderColor = DarkCardBorder,
                            cursorColor = TealAccent, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        maxLines = 3
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            isScanning = true
                            scanResult = null
                            scope.launch {
                                delay(1200)
                                scanResult = QrAnalyzer.analyzeQrContent(inputText)
                                isScanning = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen),
                        shape = RoundedCornerShape(12.dp),
                        enabled = inputText.isNotBlank() && !isScanning
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyzing...")
                        } else {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyze Content", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Link Scanner Button
        item {
            OutlinedButton(
                onClick = onNavigateToLinkScanner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldGreen),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ShieldGreen)
            ) {
                Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Link Scanner", fontWeight = FontWeight.SemiBold)
            }
        }

        // Quick Test Examples
        item {
            Text("Quick Test Examples", fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(
                    onClick = { inputText = "upi://pay?pa=scammer123@ybl&pn=Fake%20Merchant&am=5000&mode=01" },
                    label = { Text("UPI Collect", style = MaterialTheme.typography.labelSmall) },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = DangerRedBg, labelColor = DangerRed)
                )
                SuggestionChip(
                    onClick = { inputText = "https://sbi-kyc-update.xyz/login" },
                    label = { Text("Phishing URL", style = MaterialTheme.typography.labelSmall) },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = WarningOrangeBg, labelColor = WarningOrange)
                )
                SuggestionChip(
                    onClick = { inputText = "upi://pay?pa=shop@upi&pn=Local%20Store&am=120" },
                    label = { Text("Safe Pay", style = MaterialTheme.typography.labelSmall) },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = SafeGreenBg, labelColor = SafeGreen)
                )
            }
        }

        // Scan Result
        scanResult?.let { result ->
            item {
                QrResultCard(result)
            }
        }
    }
}

@Composable
fun QrResultCard(result: QrAnalyzer.QrAnalysisResult) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(result.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                    Text("Type: ${result.type.name}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(bgColor)
                        .border(3.dp, borderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${result.riskScore}%", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = borderColor)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            RiskBadge(result.riskLevel, result.riskScore)

            if (result.upiId != null) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = DarkCardBorder)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Payment Details", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                DetailRow("UPI ID", result.upiId)
                result.payeeName?.let { DetailRow("Payee", it) }
                result.amount?.let { DetailRow("Amount", "₹$it") }

                if (result.isCollectRequest) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DangerRedBg),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = DangerRed, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("COLLECT REQUEST: Money will be DEDUCTED from you!", color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = DarkCardBorder)
            Spacer(modifier = Modifier.height(12.dp))
            Text(result.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, lineHeight = 20.sp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(result.actionAdvice, style = MaterialTheme.typography.bodyMedium, color = borderColor, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.Medium)
    }
}
