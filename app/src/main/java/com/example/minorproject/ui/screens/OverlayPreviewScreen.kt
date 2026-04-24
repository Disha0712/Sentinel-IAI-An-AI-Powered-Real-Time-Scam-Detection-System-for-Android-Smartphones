package com.example.minorproject.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minorproject.ui.theme.*
import kotlinx.coroutines.delay

data class OverlayScenario(
    val badgeText: String,
    val badgeColor: Color,
    val score: Int,
    val title: String,
    val description: String,
    val action: String,
    val actionColor: Color,
    val glowColor: Color,
    val borderColor: Color
)

@Composable
fun OverlayPreviewScreen(onBack: () -> Unit = {}) {
    val scenarios = listOf(
        OverlayScenario("DANGER", DangerRed, 92, "OTP Scam Detected", "Message asks you to share OTP —\nlikely fraud", "⚡ Do NOT share OTP", DangerRed, DangerRed, DangerRed),
        OverlayScenario("DANGER", DangerRed, 88, "Phishing Link", "Fake bank URL detected", "⚡ Do NOT click link", DangerRed, DangerRed, DangerRed),
        OverlayScenario("CAUTION", WarningOrange, 56, "Risky Payment", "First-time receiver with high amount", "⚡ Verify recipient", WarningOrange, WarningOrange, WarningOrange),
        OverlayScenario("SAFE", ShieldGreen, 8, "Safe Content", "Verified legitimate domain", "⚡ No action needed", ShieldGreen, ShieldGreen, ShieldGreen)
    )

    var currentScenario by remember { mutableStateOf(0) }
    var isOverlayVisible by remember { mutableStateOf(true) }
    var isOverlayExpanded by remember { mutableStateOf(true) }

    // Auto-cycle through scenarios
    LaunchedEffect(currentScenario) {
        try {
            delay(4000)
            isOverlayVisible = false
            delay(500)
            currentScenario = (currentScenario + 1) % scenarios.size
            isOverlayVisible = true
            isOverlayExpanded = true
        } catch (_: Exception) {
            // Handles CancellationException during disposal
        }
    }

    val scenario = scenarios[currentScenario]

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
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Overlay Preview", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Text("See how the floating AI guardian overlay appears on your screen", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // Phone Mockup
        item {
            PhoneMockup(scenario, isOverlayVisible, isOverlayExpanded, onCollapse = { isOverlayExpanded = !isOverlayExpanded }, onDismiss = { isOverlayVisible = false })
        }

        // Scenario selector chips
        item {
            Text("Tap to preview different scenarios:", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                scenarios.forEachIndexed { index, s ->
                    FilterChip(
                        selected = index == currentScenario,
                        onClick = {
                            currentScenario = index
                            isOverlayVisible = true
                            isOverlayExpanded = true
                        },
                        label = { Text(s.badgeText, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = s.badgeColor.copy(alpha = 0.2f),
                            selectedLabelColor = s.badgeColor,
                            containerColor = SurfaceVariant,
                            labelColor = TextMuted
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (index == currentScenario) s.badgeColor.copy(alpha = 0.5f) else DarkCardBorder
                        )
                    )
                }
            }
        }

        // How It Works Section
        item {
            HowItWorksSection()
        }
    }
}

@Composable
fun PhoneMockup(
    scenario: OverlayScenario,
    isOverlayVisible: Boolean,
    isOverlayExpanded: Boolean,
    onCollapse: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.52f)
            .clip(RoundedCornerShape(32.dp))
            .background(Color(0xFF0A0A0A))
            .border(2.dp, Color(0xFF2A2A2A), RoundedCornerShape(32.dp))
    ) {
        // Chat content
        Column(modifier = Modifier.fillMaxSize()) {
            // Status bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("9:41", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier
                        .width(100.dp)
                        .height(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1A1A1A))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.SignalCellularAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Icon(Icons.Filled.BatteryFull, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(16.dp))
                }
            }

            // WhatsApp header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF25D366)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text("WhatsApp", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }

            // Chat messages
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                FakeChatLine(120)
                FakeChatLine(180)
                FakeChatLine(240)

                Box(
                    modifier = Modifier
                        .width(180.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF1A3A2A), Color(0xFF0D2818))
                            )
                        )
                )
                Spacer(modifier = Modifier.height(8.dp))

                FakeChatLine(140)
                FakeChatLine(180)

                Spacer(modifier = Modifier.weight(1f))

                Card(
                    modifier = Modifier.fillMaxWidth(0.85f),
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2A38))
                ) {
                    Text(
                        "\"Urgent! Your bank account will be blocked. Send me the OTP that just came to your phone immediately!\"",
                        modifier = Modifier.padding(12.dp),
                        color = Color.White,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // AI Guardian Overlay - floating panel (in BoxScope, not ColumnScope)
        androidx.compose.animation.AnimatedVisibility(
            visible = isOverlayVisible,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 100.dp, end = 8.dp)
        ) {
            AiGuardianOverlay(scenario, isOverlayExpanded, onCollapse, onDismiss)
        }
    }
}

@Composable
fun AiGuardianOverlay(
    scenario: OverlayScenario,
    isExpanded: Boolean,
    onCollapse: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.width(200.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF0D1B1F).copy(alpha = 0.95f)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, scenario.borderColor.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header row: AI GUARDIAN + collapse/close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = scenario.glowColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI GUARDIAN", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                }
                Row {
                    Icon(
                        if (isExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp).clickable { onCollapse() }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Dismiss",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp).clickable { onDismiss() }
                    )
                }
            }

            // Expanded content
            AnimatedVisibility(visible = isExpanded) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))

                    // Badge + Score
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = scenario.badgeColor
                        ) {
                            Text(
                                scenario.badgeText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "${scenario.score}%",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = scenario.badgeColor
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Threat title + description
                    Text(scenario.title, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 13.sp)
                    Text(scenario.description, color = TextMuted, fontSize = 11.sp, lineHeight = 15.sp)

                    Spacer(modifier = Modifier.height(10.dp))

                    // Action recommendation
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = scenario.actionColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            scenario.action,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            color = scenario.actionColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HowItWorksSection() {
    val steps = listOf(
        Triple(Icons.Filled.PhoneAndroid, "App Detection", "When you open a monitored app (WhatsApp, SMS, Google Pay), the AI Guardian service detects it. If not monitored — zero battery usage."),
        Triple(Icons.Filled.RemoveRedEye, "Screen Reading", "Reads visible text on your screen — messages, links, payment details. No screenshots or recordings. Only text nodes currently displayed."),
        Triple(Icons.Filled.Psychology, "On-Device AI Analysis", "Text analyzed locally on your phone (no internet). Detects OTP requests, urgency language, fake URLs, unknown payment receivers."),
        Triple(Icons.Filled.Notifications, "Floating Overlay", "A small panel slides in showing risk badge, score, threat type, reason, and recommended action. You can collapse, dismiss, or drag it."),
        Triple(Icons.Filled.ExitToApp, "Auto-Deactivation", "When you leave the monitored app, overlay hides and analysis stops completely. No background scanning ever happens."),
        Triple(Icons.Filled.Security, "Privacy Model", "All processing on-device. No data sent to servers. No personal data stored. Only threat metadata (type, score, timestamp).")
    )

    Column {
        Text("How It Works", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text("6-step AI Guardian detection flow", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Spacer(modifier = Modifier.height(16.dp))

        steps.forEachIndexed { index, (icon, title, desc) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                // Step number + connector line
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ShieldGreen.copy(alpha = 0.15f))
                            .border(1.dp, ShieldGreen.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${index + 1}", color = ShieldGreen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    if (index < steps.size - 1) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(60.dp)
                                .background(ShieldGreen.copy(alpha = 0.15f))
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Step content
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(title, fontWeight = FontWeight.SemiBold, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 16.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // Detection examples
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCard),
            border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Detection Examples", fontWeight = FontWeight.Bold, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(10.dp))

                DetectionExample("\"Send me the OTP\"", "🔴 High Risk", DangerRed, "OTP Request")
                DetectionExample("\"Your account will be blocked\"", "🔴 High Risk", DangerRed, "Urgency Language")
                DetectionExample("\"sbi-secure-login.xyz\"", "🔴 High Risk", DangerRed, "Fake URL")
                DetectionExample("Unknown receiver · ₹25,000", "🟡 Medium Risk", WarningOrange, "Risky Payment")
                DetectionExample("\"amazon.in\"", "🟢 Safe", ShieldGreen, "Known Domain")
            }
        }
    }
}

@Composable
fun DetectionExample(text: String, risk: String, riskColor: Color, category: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text, color = TextPrimary, fontSize = 12.sp)
            Text(category, color = TextMuted, fontSize = 10.sp)
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = riskColor.copy(alpha = 0.12f)
        ) {
            Text(risk, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = riskColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (category != "Known Domain") {
        HorizontalDivider(color = DarkCardBorder, modifier = Modifier.padding(vertical = 4.dp))
    }
}

@Composable
fun FakeChatLine(widthValue: Int) {
    Box(
        modifier = Modifier
            .width(widthValue.dp)
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF1A2030))
    )
    Spacer(modifier = Modifier.height(8.dp))
}
