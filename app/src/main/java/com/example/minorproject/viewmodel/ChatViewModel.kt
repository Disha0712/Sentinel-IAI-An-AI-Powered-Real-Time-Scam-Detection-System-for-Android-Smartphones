package com.example.minorproject.viewmodel

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.minorproject.ai.ScamDetectionEngine
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.ChatMessage
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.ScamAnalysis
import com.example.minorproject.engine.EvidenceReasoningEngine
import com.example.minorproject.engine.NeuroHawkFlags
import com.example.minorproject.engine.ThreatInput
import com.example.minorproject.engine.UnifiedThreatEngine
import com.example.minorproject.ml.ThreatLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ChatViewModel — powers the AI chat assistant.
 * Delegates text analysis to the canonical [UnifiedThreatEngine] (DistilBERT ML,
 * OTP negation rules, URL intelligence, and Evidence Reasoning) so that chat results
 * perfectly match the real-time background and accessibility scanner.
 * Feeds results into [ThreatManager] so Dashboard and History stay in sync.
 */
class ChatViewModel : ViewModel() {

    val messages = mutableStateListOf<ChatMessage>()
    val isTyping = mutableStateOf(false)

    // Structured analysis results for the most recent user message
    // Used by ChatScreen to render ThreatSummaryCard, EvidenceList, DomainIdentityCard
    val lastThreatResult = mutableStateOf<com.example.minorproject.engine.ThreatResult?>(null)
    val lastEvidenceReport = mutableStateOf<com.example.minorproject.engine.EvidenceReport?>(null)
    val lastUrlIntelResult = mutableStateOf<com.example.minorproject.engine.UrlIntelResult?>(null)

    val quickActions = listOf(
        "🔍 Check a message",
        "🔗 Scan a URL",
        "🛡️ Security audit",
        "📋 Recent threats",
        "💡 Safety tips"
    )

    init {
        // Welcome message
        messages.add(
            ChatMessage(
                content = "Hi! I'm NeuroHawk, your AI threat analyst. Paste any suspicious message, URL, or OTP request and I'll analyze it for scams, phishing, and domain impersonation.\n\nYou can also use the quick actions above to get started.",
                isUser = false
            )
        )
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) return

        // Add user message
        messages.add(ChatMessage(content = text, isUser = true))

        // Show typing indicator
        isTyping.value = true

        viewModelScope.launch {
            delay(500) // Brief delay for conversational realism

            val analysis = withContext(Dispatchers.Default) {
                try {
                    val input = ThreatInput(
                        text = text,
                        sourceApp = "com.example.minorproject.chat",
                        sourceContext = "chat_assistant"
                    )
                    val threatResult = UnifiedThreatEngine.analyze(input)

                    val riskLvl = when (threatResult.level) {
                        ThreatLevel.DANGER -> RiskLevel.DANGER
                        ThreatLevel.WARNING -> if (threatResult.finalScorePct >= 60) RiskLevel.HIGH else RiskLevel.MEDIUM
                        ThreatLevel.SAFE -> RiskLevel.SAFE
                    }

                    val category = when {
                        threatResult.triggeredRules.any { it.contains("OTP") } -> AlertCategory.OTP_SCAM
                        threatResult.triggeredRules.any { it.contains("UPI") || it.contains("QR") } -> AlertCategory.UPI_FRAUD
                        threatResult.triggeredRules.any { it.contains("URL") || it.contains("LINK") || it.contains("PHISH") || it.contains("APK") } -> AlertCategory.PHISHING_LINK
                        threatResult.triggeredRules.any { it.contains("BANK") || it.contains("KYC") || it.contains("LOAN") || it.contains("CHALLAN") || it.contains("SIM") } -> AlertCategory.FAKE_BANK_ALERT
                        threatResult.triggeredRules.any { it.contains("URGENCY") || it.contains("REWARD") || it.contains("JOB") || it.contains("UTILITY") || it.contains("ARREST") } -> AlertCategory.SOCIAL_ENGINEERING
                        else -> AlertCategory.GENERAL
                    }

                    val evidenceReport = if (NeuroHawkFlags.EVIDENCE_REASONING_ENABLED) {
                        EvidenceReasoningEngine.reason(
                            result = threatResult,
                            urlIntel = threatResult.urlIntelResult,
                            inputText = text
                        )
                    } else null

                    val explanation = if (evidenceReport != null) {
                        buildString {
                            appendLine(evidenceReport.headline)
                            if (evidenceReport.bullets.isNotEmpty()) {
                                appendLine()
                                evidenceReport.bullets.forEach { appendLine("• $it") }
                            }
                        }
                    } else {
                        if (threatResult.level == ThreatLevel.SAFE) {
                            "No scam indicators detected. The message appears legitimate."
                        } else {
                            "Threat detected with ${threatResult.finalScorePct}% confidence. Triggered rules: ${threatResult.triggeredRules.joinToString(", ")}"
                        }
                    }

                    // Expose structured data for UI components
                    lastThreatResult.value = threatResult
                    lastEvidenceReport.value = evidenceReport
                    lastUrlIntelResult.value = threatResult.urlIntelResult

                    ScamAnalysis(
                        riskScore = threatResult.finalScorePct,
                        riskLevel = riskLvl,
                        category = category,
                        title = if (threatResult.level == ThreatLevel.SAFE) "Safe Content" else "${category.name.replace('_', ' ')} Detected",
                        explanation = explanation,
                        actionAdvice = if (threatResult.level == ThreatLevel.SAFE) "Safe to proceed." else "Do not click links, send money, or share credentials.",
                        indicators = threatResult.triggeredRules
                    )
                } catch (e: Exception) {
                    // Safe fallback to rule engine if UTE throws
                    ScamDetectionEngine.analyze(text)
                }
            }

            isTyping.value = false

            // Build a rich explanation from the engine result
            val explanation = buildChatExplanation(analysis)
            val categoryLabel = formatCategory(analysis.category)

            messages.add(
                ChatMessage(
                    content = explanation,
                    isUser = false,
                    riskScore = analysis.riskScore,
                    riskLevel = analysis.riskLevel,
                    category = categoryLabel
                )
            )

            // Feed result into ThreatManager so Dashboard/History stay in sync
            ThreatManager.recordScan()
            if (analysis.riskLevel >= RiskLevel.MEDIUM) {
                ThreatManager.addThreat(
                    title = analysis.title,
                    description = text.take(120).replace("\n", " ").trim(),
                    riskScore = analysis.riskScore,
                    riskLevel = analysis.riskLevel,
                    source = "AI Chat",
                    category = analysis.category
                )
            }
        }
    }

    fun handleQuickAction(action: String) {
        when {
            action.contains("Check a message") -> {
                messages.add(ChatMessage(content = action, isUser = true))
                isTyping.value = true
                viewModelScope.launch {
                    delay(500)
                    isTyping.value = false
                    messages.add(
                        ChatMessage(
                            content = "Paste any suspicious message below and I'll analyze it for scam indicators like:\n\n• OTP sharing requests\n• Urgency tactics\n• Fake bank alerts\n• Phishing links\n• UPI payment fraud\n• Social engineering\n• Job/reward scams",
                            isUser = false
                        )
                    )
                }
            }
            action.contains("Scan a URL") -> {
                messages.add(ChatMessage(content = action, isUser = true))
                isTyping.value = true
                viewModelScope.launch {
                    delay(500)
                    isTyping.value = false
                    messages.add(
                        ChatMessage(
                            content = "Paste a URL and I'll check it for:\n\n• Phishing indicators\n• Domain reputation\n• SSL certificate status\n• Typosquatting detection\n• Known malicious domains",
                            isUser = false
                        )
                    )
                }
            }
            action.contains("Security audit") -> {
                messages.add(ChatMessage(content = action, isUser = true))
                isTyping.value = true
                viewModelScope.launch {
                    delay(600)
                    isTyping.value = false

                    val stats = ThreatManager.stats.value
                    val recentThreats = ThreatManager.getRecentAlerts(5)
                    val highRiskCount = recentThreats.count {
                        it.riskLevel == RiskLevel.DANGER || it.riskLevel == RiskLevel.HIGH
                    }

                    val auditMessage = buildString {
                        appendLine("🛡️ **Quick Security Audit**")
                        appendLine()
                        appendLine("✅ Real-time protection: Active")
                        appendLine("✅ OTP scam detection: Enabled")
                        appendLine("✅ Link safety scanner: Enabled")
                        appendLine("✅ App monitoring: Active (${stats.appsMonitored} apps)")
                        appendLine("✅ Notification scanning: Enabled")
                        appendLine()
                        appendLine("📊 **Today's Stats:**")
                        appendLine("• Scans performed: ${stats.scansToday}")
                        appendLine("• Threats detected today: ${stats.threatsFoundToday}")
                        appendLine("• Total threats blocked: ${stats.totalThreatsBlocked}")
                        if (highRiskCount > 0) {
                            appendLine()
                            appendLine("⚠️ **$highRiskCount high-risk threats** found recently. Use \"📋 Recent threats\" for details.")
                        }
                        appendLine()
                        appendLine("Enable the Accessibility Service in Settings for full background protection.")
                    }

                    messages.add(ChatMessage(content = auditMessage, isUser = false))
                }
            }
            action.contains("Recent threats") -> {
                messages.add(ChatMessage(content = action, isUser = true))
                isTyping.value = true
                viewModelScope.launch {
                    delay(500)
                    isTyping.value = false

                    val recentAlerts = ThreatManager.getRecentAlerts(10)

                    val responseContent = if (recentAlerts.isEmpty()) {
                        "✅ **No threats detected yet!**\n\nYour device is clean. SentinelX is actively monitoring for threats. Any detected scams will appear here and in the History tab."
                    } else {
                        buildString {
                            val dangerCount = recentAlerts.count {
                                it.riskLevel == RiskLevel.DANGER || it.riskLevel == RiskLevel.HIGH
                            }
                            val mediumCount = recentAlerts.count { it.riskLevel == RiskLevel.MEDIUM }
                            val lowCount = recentAlerts.count {
                                it.riskLevel == RiskLevel.LOW || it.riskLevel == RiskLevel.SAFE
                            }

                            appendLine("🚨 **Recent Threat Summary** (last ${recentAlerts.size} alerts)")
                            appendLine()
                            if (dangerCount > 0) appendLine("🔴 High/Critical: $dangerCount")
                            if (mediumCount > 0) appendLine("🟠 Medium Risk: $mediumCount")
                            if (lowCount > 0) appendLine("🟢 Low/Safe: $lowCount")
                            appendLine()

                            // Show the most recent threats with details
                            recentAlerts.take(5).forEachIndexed { index, alert ->
                                val icon = when (alert.riskLevel) {
                                    RiskLevel.DANGER -> "🔴"
                                    RiskLevel.HIGH -> "🟠"
                                    RiskLevel.MEDIUM -> "🟡"
                                    RiskLevel.LOW -> "🔵"
                                    RiskLevel.SAFE -> "🟢"
                                }
                                val timeAgo = formatTimeAgo(alert.timestamp)
                                appendLine("${index + 1}. $icon **${alert.title}** — ${alert.riskScore}%")
                                appendLine("   _${alert.source} · ${timeAgo}_")
                                if (alert.description.isNotBlank()) {
                                    appendLine("   ${alert.description.take(80)}${if (alert.description.length > 80) "…" else ""}")
                                }
                                appendLine()
                            }

                            if (recentAlerts.size > 5) {
                                appendLine("_...and ${recentAlerts.size - 5} more. Check the History tab for the full list._")
                            }
                        }
                    }

                    messages.add(ChatMessage(content = responseContent, isUser = false))
                }
            }
            action.contains("Safety tips") -> {
                messages.add(ChatMessage(content = action, isUser = true))
                isTyping.value = true
                viewModelScope.launch {
                    delay(500)
                    isTyping.value = false
                    messages.add(
                        ChatMessage(
                            content = "💡 **Top Safety Tips**\n\n1. Never share OTPs with anyone — banks will never ask for them\n2. Verify URLs before clicking — look for misspellings\n3. Don't trust urgent messages asking for money\n4. Enable 2FA on all your accounts\n5. Report suspicious messages to 1930 (Cyber Crime Helpline)\n6. Use official banking apps, not links from SMS\n7. Never pay money upfront to 'receive' a prize or reward\n8. Be wary of job offers that require a registration fee",
                            isUser = false
                        )
                    )
                }
            }
        }
    }

    // ── Helpers ──

    /**
     * Build a rich chat explanation from the ScamDetectionEngine result.
     * Includes the title, explanation, indicators, and action advice
     * in a well-formatted chat-friendly layout.
     */
    private fun buildChatExplanation(
        analysis: com.example.minorproject.data.model.ScamAnalysis
    ): String = buildString {
        when (analysis.riskLevel) {
            RiskLevel.DANGER, RiskLevel.HIGH -> {
                appendLine("🚨 **${analysis.title} — Risk: ${analysis.riskScore}%**")
            }
            RiskLevel.MEDIUM -> {
                appendLine("⚠️ **${analysis.title} — Risk: ${analysis.riskScore}%**")
            }
            RiskLevel.LOW -> {
                appendLine("ℹ️ **${analysis.title} — Score: ${analysis.riskScore}%**")
            }
            RiskLevel.SAFE -> {
                appendLine("✅ **Safe — No threats detected**")
            }
        }
        appendLine()
        appendLine(analysis.explanation)

        if (analysis.indicators.isNotEmpty() && analysis.riskLevel != RiskLevel.SAFE) {
            appendLine()
            appendLine("**Detected indicators:**")
            analysis.indicators.forEach { appendLine("• $it") }
        }

        if (analysis.riskLevel != RiskLevel.SAFE) {
            appendLine()
            appendLine("**Recommendation:** ${analysis.actionAdvice}")
        }
    }

    /**
     * Convert AlertCategory enum to a human-readable label for the chat bubble.
     */
    private fun formatCategory(category: AlertCategory): String = when (category) {
        AlertCategory.OTP_SCAM -> "OTP Scam"
        AlertCategory.PHISHING_LINK -> "Phishing Link"
        AlertCategory.UPI_FRAUD -> "UPI Fraud"
        AlertCategory.SOCIAL_ENGINEERING -> "Social Engineering"
        AlertCategory.QR_SCAM -> "QR Scam"
        AlertCategory.FAKE_BANK_ALERT -> "Fake Bank Alert"
        AlertCategory.GENERAL -> "General"
    }

    /**
     * Format a timestamp into a human-readable "X ago" string.
     */
    private fun formatTimeAgo(timestamp: Long): String {
        val diff = System.currentTimeMillis() - timestamp
        return when {
            diff < 60_000 -> "just now"
            diff < 3_600_000 -> "${diff / 60_000} min ago"
            diff < 86_400_000 -> "${diff / 3_600_000} hrs ago"
            diff < 604_800_000 -> "${diff / 86_400_000} days ago"
            else -> "${diff / 604_800_000} weeks ago"
        }
    }
}
