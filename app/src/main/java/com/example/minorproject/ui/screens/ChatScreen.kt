package com.example.minorproject.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.minorproject.data.model.ChatMessage
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.engine.ConfidenceLevel
import com.example.minorproject.engine.EvidenceReport
import com.example.minorproject.engine.ThreatResult
import com.example.minorproject.engine.UrlIntelResult
import com.example.minorproject.ml.ThreatLevel
import com.example.minorproject.ui.components.*
import com.example.minorproject.ui.theme.*
import com.example.minorproject.viewmodel.ChatViewModel

@Composable
fun ChatScreen(viewModel: ChatViewModel = viewModel()) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Read structured analysis results from ViewModel
    val lastThreatResult by viewModel.lastThreatResult
    val lastEvidenceReport by viewModel.lastEvidenceReport
    val lastUrlIntel by viewModel.lastUrlIntelResult

    // Auto scroll to bottom on new message
    LaunchedEffect(viewModel.messages.size) {
        if (viewModel.messages.isNotEmpty()) {
            listState.animateScrollToItem(viewModel.messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // ── Header ───────────────────────────────────────────────────────────
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = DarkSurface,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ShieldGreen.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("NeuroHawk AI", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(SafeGreen)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Threat Analysis Engine Active", style = MaterialTheme.typography.bodySmall, color = SafeGreen)
                    }
                }
            }
        }

        // ── Quick Actions ─────────────────────────────────────────────────────
        LazyRow(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(viewModel.quickActions) { action ->
                SuggestionChip(
                    onClick = { viewModel.handleQuickAction(action) },
                    label = { Text(action, style = MaterialTheme.typography.labelMedium) },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = DarkCard,
                        labelColor = TealAccent
                    ),
                    border = SuggestionChipDefaults.suggestionChipBorder(
                        enabled = true,
                        borderColor = DarkCardBorder
                    )
                )
            }
        }

        // ── Messages ──────────────────────────────────────────────────────────
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(viewModel.messages) { message ->
                ChatBubble(message)
            }

            // Typing indicator
            if (viewModel.isTyping.value) {
                item {
                    TypingIndicator()
                }
            }

            // Structured analysis result cards (show after typing is done)
            if (!viewModel.isTyping.value && lastThreatResult != null) {
                item {
                    StructuredAnalysisCards(
                        threatResult = lastThreatResult!!,
                        evidenceReport = lastEvidenceReport,
                        urlIntel = lastUrlIntel
                    )
                }
            }
        }

        // ── Input Bar ─────────────────────────────────────────────────────────
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = DarkSurface,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Paste suspicious message or URL...", color = TextMuted) },
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldGreen,
                        unfocusedBorderColor = DarkCardBorder,
                        cursorColor = TealAccent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        viewModel.sendMessage(inputText)
                        inputText = ""
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = ShieldGreen
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }
    }
}

// ─── Structured analysis cards panel shown after analysis ──────────────────

@Composable
fun StructuredAnalysisCards(
    threatResult: ThreatResult,
    evidenceReport: EvidenceReport?,
    urlIntel: UrlIntelResult?
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 })
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Overall assessment header
            ThreatSummaryCard(
                result = threatResult,
                urlIntel = urlIntel,
                evidenceReport = evidenceReport
            )

            // OTP context card (Phase 4 — OTP+URL fusion)
            val otpState = OtpIntentState.fromRules(threatResult.triggeredRules, threatResult.finalScore)
            if (otpState != null) {
                OtpContextCard(otpState = otpState)
            }

            // Domain identity card if URL was analyzed
            if (urlIntel != null) {
                DomainIdentityCard(urlIntel = urlIntel)
            }

            // Evidence reasoning section
            if (evidenceReport != null) {
                EvidenceList(evidenceReport = evidenceReport)
            }

            // Recommended action
            val label = ThreatAssessmentLabel.fromThreatResult(threatResult, urlIntel)
            val action = buildRecommendedAction(threatResult, urlIntel, otpState)
            RecommendedActionCard(
                primaryAction = action,
                urgency = label
            )
        }
    }
}

private fun buildRecommendedAction(
    result: ThreatResult,
    urlIntel: UrlIntelResult?,
    otpState: OtpIntentState?
): String {
    return when {
        otpState == OtpIntentState.OTP_THEFT_ATTEMPT ->
            "Do not share your OTP with anyone — not by phone, message, or on any website. No legitimate bank or service will ever ask for your OTP."
        otpState == OtpIntentState.OTP_DISCLOSURE_REQUEST ->
            "This message asks you to provide your OTP to another person or service. This is a common scam tactic. Do not comply."
        urlIntel != null && urlIntel.impersonationSuspected ->
            "This URL does not match the verified official domain for the claimed organization. Do not enter personal details, OTPs, or payment information on this page."
        urlIntel != null && urlIntel.domainVerification.name == "OFFICIAL_VERIFIED" ->
            "The domain matches the official verified record. Exercise normal caution — do not share OTPs with anyone."
        result.level == com.example.minorproject.ml.ThreatLevel.DANGER ->
            "High risk detected. Do not click links, provide information, or transfer money based on this message."
        result.level == com.example.minorproject.ml.ThreatLevel.WARNING ->
            "This message shows suspicious indicators. Verify the source independently before taking any action."
        else ->
            "The message appears legitimate. Always exercise caution with unexpected messages asking for personal information."
    }
}

// ─── Existing components preserved ────────────────────────────────────────

@Composable
fun ChatBubble(message: ChatMessage) {
    val isUser = message.isUser

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) ShieldGreen.copy(alpha = 0.2f) else DarkCard
            ),
            border = if (!isUser && message.riskLevel != null) {
                val borderColor = when (message.riskLevel) {
                    RiskLevel.DANGER, RiskLevel.HIGH -> DangerRed.copy(alpha = 0.3f)
                    RiskLevel.MEDIUM -> WarningOrange.copy(alpha = 0.3f)
                    else -> DarkCardBorder
                }
                androidx.compose.foundation.BorderStroke(1.dp, borderColor)
            } else {
                androidx.compose.foundation.BorderStroke(1.dp, if (isUser) ShieldGreen.copy(alpha = 0.3f) else DarkCardBorder)
            }
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // Risk badge for AI responses
                if (!isUser && message.riskScore != null && message.riskLevel != null) {
                    if (message.riskLevel != RiskLevel.SAFE) {
                        RiskBadge(message.riskLevel, message.riskScore)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                Text(
                    message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) TealAccent else TextPrimary,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
fun TypingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "typing")

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(DarkCard)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val alpha by infiniteTransition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = index * 200),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$index"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(ShieldGreen.copy(alpha = alpha))
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text("Analyzing with NeuroHawk...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}
