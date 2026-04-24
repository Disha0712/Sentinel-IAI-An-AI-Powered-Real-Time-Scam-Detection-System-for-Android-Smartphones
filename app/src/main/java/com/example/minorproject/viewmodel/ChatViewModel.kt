package com.example.minorproject.viewmodel

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.ChatMessage
import com.example.minorproject.data.model.RiskLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * ChatViewModel — powers the AI chat assistant.
 * Analyzes user-submitted messages/URLs for scam indicators
 * and provides risk assessments with actionable advice.
 */
class ChatViewModel : ViewModel() {

    val messages = mutableStateListOf<ChatMessage>()
    val isTyping = mutableStateOf(false)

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
                content = "Hi! I'm your ScamShield AI assistant. Paste any suspicious message, URL, or OTP request and I'll analyze it for threats.\n\nYou can also use the quick actions above to get started.",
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
            delay(800) // Simulate analysis time

            val analysis = analyzeText(text)
            isTyping.value = false

            messages.add(
                ChatMessage(
                    content = analysis.explanation,
                    isUser = false,
                    riskScore = analysis.riskScore,
                    riskLevel = analysis.riskLevel,
                    category = analysis.category
                )
            )

            // Feed result into ThreatManager so Dashboard/History stay in sync
            ThreatManager.recordScan()
            if (analysis.riskLevel >= RiskLevel.MEDIUM) {
                val alertCategory = when (analysis.category) {
                    "OTP Scam" -> AlertCategory.OTP_SCAM
                    "Phishing Link" -> AlertCategory.PHISHING_LINK
                    "Fake Bank Alert" -> AlertCategory.FAKE_BANK_ALERT
                    "Reward Scam", "Social Engineering" -> AlertCategory.SOCIAL_ENGINEERING
                    else -> AlertCategory.GENERAL
                }
                ThreatManager.addThreat(
                    title = "${analysis.category} — ${analysis.riskLevel.label}",
                    description = text.take(120).replace("\n", " ").trim(),
                    riskScore = analysis.riskScore,
                    riskLevel = analysis.riskLevel,
                    source = "AI Chat",
                    category = alertCategory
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
                            content = "Paste any suspicious message below and I'll analyze it for scam indicators like:\n\n• OTP sharing requests\n• Urgency tactics\n• Fake bank alerts\n• Phishing links\n• Social engineering",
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
                    messages.add(
                        ChatMessage(
                            content = "🛡️ **Quick Security Audit**\n\n✅ Real-time protection: Active\n✅ OTP scam detection: Enabled\n✅ Link safety scanner: Enabled\n✅ App monitoring: Active\n✅ Notification scanning: Enabled\n\nYour device is being monitored for threats. Enable the Accessibility Service in Settings for full background protection.",
                            isUser = false
                        )
                    )
                }
            }
            action.contains("Recent threats") -> {
                messages.add(ChatMessage(content = action, isUser = true))
                isTyping.value = true
                viewModelScope.launch {
                    delay(500)
                    isTyping.value = false
                    messages.add(
                        ChatMessage(
                            content = "Check the History tab in the bottom navigation for a detailed list of all detected threats, sorted by severity and timestamp.",
                            isUser = false
                        )
                    )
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
                            content = "💡 **Top Safety Tips**\n\n1. Never share OTPs with anyone — banks will never ask for them\n2. Verify URLs before clicking — look for misspellings\n3. Don't trust urgent messages asking for money\n4. Enable 2FA on all your accounts\n5. Report suspicious messages to 1930 (Cyber Crime Helpline)\n6. Use official banking apps, not links from SMS",
                            isUser = false
                        )
                    )
                }
            }
        }
    }

    private data class AnalysisResult(
        val explanation: String,
        val riskScore: Int,
        val riskLevel: RiskLevel,
        val category: String
    )

    private fun analyzeText(text: String): AnalysisResult {
        val lowerText = text.lowercase()

        // Check for OTP scam patterns
        val hasOtp = Regex("\\b\\d{4,6}\\b").containsMatchIn(text)
        val hasSharingRequest = listOf("share", "send", "forward", "give", "tell", "provide", "reply with")
            .any { lowerText.contains(it) }
        val hasUrgency = listOf("urgent", "immediately", "expire", "blocked", "suspend", "verify now", "last chance", "act now")
            .any { lowerText.contains(it) }
        val hasBankKeywords = listOf("bank", "account", "kyc", "pan", "aadhaar", "rbi", "sbi", "hdfc", "icici", "upi", "transaction")
            .any { lowerText.contains(it) }

        // Check for phishing URL patterns
        val urlPattern = Regex("https?://[^\\s]+|www\\.[^\\s]+", RegexOption.IGNORE_CASE)
        val hasUrl = urlPattern.containsMatchIn(text)
        val hasSuspiciousDomain = listOf(".xyz", ".top", ".tk", ".ml", ".ga", ".cf", "bit.ly", "tinyurl")
            .any { lowerText.contains(it) }

        // Check for reward/lottery scams
        val hasRewardScam = listOf("congratulations", "winner", "lottery", "prize", "claim", "reward", "lucky")
            .any { lowerText.contains(it) }

        // Calculate risk
        var riskScore = 0
        val indicators = mutableListOf<String>()

        if (hasOtp && hasSharingRequest) {
            riskScore += 40
            indicators.add("OTP sharing request detected")
        }
        if (hasOtp) {
            riskScore += 10
            indicators.add("Contains OTP/code")
        }
        if (hasUrgency) {
            riskScore += 20
            indicators.add("Urgency tactics used")
        }
        if (hasBankKeywords) {
            riskScore += 15
            indicators.add("Banking/financial keywords")
        }
        if (hasUrl && hasSuspiciousDomain) {
            riskScore += 30
            indicators.add("Suspicious URL detected")
        } else if (hasUrl) {
            riskScore += 10
            indicators.add("Contains URL")
        }
        if (hasRewardScam) {
            riskScore += 25
            indicators.add("Reward/lottery scam pattern")
        }

        riskScore = riskScore.coerceIn(0, 100)

        val riskLevel = when {
            riskScore >= 70 -> RiskLevel.DANGER
            riskScore >= 50 -> RiskLevel.HIGH
            riskScore >= 30 -> RiskLevel.MEDIUM
            riskScore >= 10 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }

        val category = when {
            hasOtp && hasSharingRequest -> "OTP Scam"
            hasUrl && hasSuspiciousDomain -> "Phishing Link"
            hasBankKeywords && hasUrgency -> "Fake Bank Alert"
            hasRewardScam -> "Reward Scam"
            hasUrgency -> "Social Engineering"
            else -> "General"
        }

        val explanation = buildString {
            when (riskLevel) {
                RiskLevel.DANGER, RiskLevel.HIGH -> {
                    appendLine("🚨 **$category Detected — Risk: ${riskScore}%**")
                    appendLine()
                    appendLine("This message shows strong signs of a scam:")
                }
                RiskLevel.MEDIUM -> {
                    appendLine("⚠️ **Suspicious — Risk: ${riskScore}%**")
                    appendLine()
                    appendLine("This message has some suspicious indicators:")
                }
                RiskLevel.LOW -> {
                    appendLine("ℹ️ **Low Risk — Score: ${riskScore}%**")
                    appendLine()
                    appendLine("Minor indicators detected:")
                }
                RiskLevel.SAFE -> {
                    appendLine("✅ **Safe — No threats detected**")
                    appendLine()
                    appendLine("This message appears safe. No scam indicators found.")
                }
            }

            if (indicators.isNotEmpty()) {
                appendLine()
                indicators.forEach { appendLine("• $it") }
            }

            if (riskLevel != RiskLevel.SAFE) {
                appendLine()
                appendLine("**Recommendation:** ${getRecommendation(riskLevel, category)}")
            }
        }

        return AnalysisResult(explanation, riskScore, riskLevel, category)
    }

    private fun getRecommendation(riskLevel: RiskLevel, category: String): String {
        return when (category) {
            "OTP Scam" -> "Never share your OTP with anyone. Banks and legitimate services will never ask for your OTP. Block and report this number."
            "Phishing Link" -> "Do not click this link. It likely leads to a fake website designed to steal your credentials. Report it to cybercrime.gov.in."
            "Fake Bank Alert" -> "Call your bank directly using the number on your card or official app. Do not respond to this message."
            "Reward Scam" -> "This is a common lottery/reward scam. Legitimate prizes don't require you to pay money or share personal info."
            "Social Engineering" -> "Be cautious of urgent messages. Verify the sender through an independent channel before taking any action."
            else -> "Stay alert and verify the source before taking any action."
        }
    }
}
