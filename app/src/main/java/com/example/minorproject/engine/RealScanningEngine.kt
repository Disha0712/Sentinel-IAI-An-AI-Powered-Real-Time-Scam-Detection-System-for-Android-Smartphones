package com.example.minorproject.engine

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.detectors.LinkSafetyDetector
import com.example.minorproject.detectors.OTPScamDetector
import com.example.minorproject.overlay.EnhancedSentinelBubble
import com.example.minorproject.overlay.ThreatExpandedView
import com.example.minorproject.security.BlockchainSecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * REAL SCANNING ENGINE
 *
 * Reads ACTUAL text from screen via AccessibilityNodeInfo,
 * passes through all detectors (OTP + Link + Blockchain),
 * produces results for bubble display and ThreatManager storage.
 *
 * Pipeline:
 *   AccessibilityNodeInfo
 *       → extractScreenText()          // reads every text node
 *       → extractLinks()               // regex URL extraction
 *       → OTPScamDetector.analyzeMessage()
 *       → LinkSafetyDetector.analyzeLink()
 *       → BlockchainSecurityManager    // verification + logging
 *       → ScanResult                   // returned to caller
 *           → ThreatManager.addThreat()
 *           → EnhancedSentinelBubble.updateAlert()
 *           → ThreatExpandedView.show()
 */
class RealScanningEngine(
    private val otpDetector: OTPScamDetector,
    private val linkDetector: LinkSafetyDetector,
    private val blockchain: BlockchainSecurityManager
) {

    companion object {
        private const val TAG = "ScanEngine"
        private const val MIN_TEXT_LENGTH = 5
        private const val MAX_LINKS_PER_SCAN = 5
    }

    // Dedup: avoid re-scanning identical content
    private var lastScanText: String = ""

    /**
     * Main entry point: scan a live accessibility window.
     * Returns null if content is blank, too short, or identical to last scan.
     */
    suspend fun scan(rootNode: AccessibilityNodeInfo?, sourcePackage: String?): ScanResult? {
        // 1. Extract REAL text from screen
        val screenText = withContext(Dispatchers.Main) {
            extractScreenText(rootNode)
        }

        if (screenText.isBlank() || screenText.length < MIN_TEXT_LENGTH) {
            return ScanResult.safe()
        }

        // 2. Dedup
        if (screenText == lastScanText) return null
        lastScanText = screenText

        Log.d(TAG, "📄 Scanning ${screenText.length} chars from $sourcePackage")

        // 3. Run detectors
        val threats = mutableListOf<DetectedThreat>()

        // ── OTP Detection ──────────────────────────────────────────────
        val otpResult = otpDetector.analyzeMessage(screenText, sourcePackage, null)
        if (otpResult.isThreat) {
            threats.add(
                DetectedThreat(
                    type = "OTP Scam",
                    level = mapOTPLevel(otpResult.threatLevel),
                    title = if (otpResult.isBlockchainVerified)
                        "BLOCKCHAIN VERIFIED SCAM" else "OTP SCAM DETECTED",
                    message = otpResult.reason,
                    confidence = otpResult.confidence,
                    isBlockchainVerified = otpResult.isBlockchainVerified,
                    communityReports = otpResult.communityReports,
                    redFlags = otpResult.dangerousPatterns,
                    recommendations = otpResult.recommendations,
                    category = AlertCategory.OTP_SCAM
                )
            )
        }

        // ── Link Detection ─────────────────────────────────────────────
        val links = extractLinks(screenText)
        for (link in links.take(MAX_LINKS_PER_SCAN)) {
            val linkResult = linkDetector.analyzeLink(link)
            if (linkResult.isThreat) {
                threats.add(
                    DetectedThreat(
                        type = "Phishing Link",
                        level = mapLinkLevel(linkResult.threatLevel),
                        title = if (linkResult.isBlockchainVerified)
                            "BLOCKCHAIN VERIFIED PHISHING" else "DANGEROUS LINK DETECTED",
                        message = linkResult.reason,
                        confidence = linkResult.confidence,
                        isBlockchainVerified = linkResult.isBlockchainVerified,
                        communityReports = linkResult.communityReports,
                        redFlags = linkResult.redFlags,
                        recommendations = linkResult.recommendations,
                        category = AlertCategory.PHISHING_LINK
                    )
                )
            }
        }

        // 4. Record scan and push threats to ThreatManager
        ThreatManager.recordScan()

        if (threats.isNotEmpty()) {
            val worst = threats.maxByOrNull { it.level.ordinal } ?: threats.first()
            val riskLevel = when (worst.level) {
                EnhancedSentinelBubble.ThreatLevel.CRITICAL -> RiskLevel.DANGER
                EnhancedSentinelBubble.ThreatLevel.DANGER -> RiskLevel.HIGH
                EnhancedSentinelBubble.ThreatLevel.WARNING -> RiskLevel.MEDIUM
                else -> RiskLevel.LOW
            }
            ThreatManager.addThreat(
                title = worst.title,
                description = worst.message,
                riskScore = (worst.confidence * 100).toInt().coerceIn(0, 100),
                riskLevel = riskLevel,
                source = sourcePackage ?: "Unknown",
                category = worst.category
            )
        }

        return ScanResult(
            threats = threats,
            scannedTextLength = screenText.length,
            linkCount = links.size
        )
    }

    /**
     * Scan raw text content (e.g., from notifications).
     * Uses the same detector pipeline as screen scanning.
     * Returns null if text is blank or too short.
     */
    suspend fun scanText(text: String, sourcePackage: String?): ScanResult? {
        if (text.isBlank() || text.length < MIN_TEXT_LENGTH) return null

        Log.d(TAG, "📩 Scanning text (${text.length} chars) from $sourcePackage")

        val threats = mutableListOf<DetectedThreat>()

        // OTP Detection
        val otpResult = otpDetector.analyzeMessage(text, sourcePackage, null)
        if (otpResult.isThreat) {
            threats.add(
                DetectedThreat(
                    type = "OTP Scam",
                    level = mapOTPLevel(otpResult.threatLevel),
                    title = if (otpResult.isBlockchainVerified)
                        "BLOCKCHAIN VERIFIED SCAM" else "OTP SCAM DETECTED",
                    message = otpResult.reason,
                    confidence = otpResult.confidence,
                    isBlockchainVerified = otpResult.isBlockchainVerified,
                    communityReports = otpResult.communityReports,
                    redFlags = otpResult.dangerousPatterns,
                    recommendations = otpResult.recommendations,
                    category = AlertCategory.OTP_SCAM
                )
            )
        }

        // Link Detection
        val links = extractLinks(text)
        for (link in links.take(MAX_LINKS_PER_SCAN)) {
            val linkResult = linkDetector.analyzeLink(link)
            if (linkResult.isThreat) {
                threats.add(
                    DetectedThreat(
                        type = "Phishing Link",
                        level = mapLinkLevel(linkResult.threatLevel),
                        title = if (linkResult.isBlockchainVerified)
                            "BLOCKCHAIN VERIFIED PHISHING" else "DANGEROUS LINK DETECTED",
                        message = linkResult.reason,
                        confidence = linkResult.confidence,
                        isBlockchainVerified = linkResult.isBlockchainVerified,
                        communityReports = linkResult.communityReports,
                        redFlags = linkResult.redFlags,
                        recommendations = linkResult.recommendations,
                        category = AlertCategory.PHISHING_LINK
                    )
                )
            }
        }

        // Record scan and push threats
        ThreatManager.recordScan()

        if (threats.isNotEmpty()) {
            val worst = threats.maxByOrNull { it.level.ordinal } ?: threats.first()
            val riskLevel = when (worst.level) {
                EnhancedSentinelBubble.ThreatLevel.CRITICAL -> RiskLevel.DANGER
                EnhancedSentinelBubble.ThreatLevel.DANGER -> RiskLevel.HIGH
                EnhancedSentinelBubble.ThreatLevel.WARNING -> RiskLevel.MEDIUM
                else -> RiskLevel.LOW
            }
            ThreatManager.addThreat(
                title = worst.title,
                description = worst.message,
                riskScore = (worst.confidence * 100).toInt().coerceIn(0, 100),
                riskLevel = riskLevel,
                source = sourcePackage ?: "Notification",
                category = worst.category
            )
        }

        return ScanResult(
            threats = threats,
            scannedTextLength = text.length,
            linkCount = links.size
        )
    }

    // ── Screen text extraction ───────────────────────────────────────────

    /**
     * Recursively walks AccessibilityNodeInfo tree,
     * collecting text and contentDescription from every node.
     */
    private fun extractScreenText(node: AccessibilityNodeInfo?): String {
        val texts = mutableListOf<String>()
        val visited = mutableSetOf<Int>()

        fun traverse(n: AccessibilityNodeInfo?) {
            n ?: return
            val id = System.identityHashCode(n)
            if (id in visited) return
            visited.add(id)

            n.text?.toString()?.let { text ->
                if (text.isNotBlank()) texts.add(text)
            }
            n.contentDescription?.toString()?.let { desc ->
                if (desc.isNotBlank()) texts.add(desc)
            }
            for (i in 0 until n.childCount) {
                try {
                    traverse(n.getChild(i))
                } catch (_: Exception) {
                    // Skip stale or recycled nodes
                }
            }
        }

        traverse(node)
        return texts.joinToString(" ")
    }

    // ── URL extraction ───────────────────────────────────────────────────

    private val urlRegex = Regex(
        """(?:https?://[\w\-._~:/?#\[\]@!$&'()*+,;=%]+)""",
        RegexOption.IGNORE_CASE
    )

    private fun extractLinks(text: String): List<String> {
        return urlRegex.findAll(text).map { it.value }.toList()
    }

    // ── Level mapping ────────────────────────────────────────────────────

    private fun mapOTPLevel(level: OTPScamDetector.ThreatLevel): EnhancedSentinelBubble.ThreatLevel {
        return when (level) {
            OTPScamDetector.ThreatLevel.SAFE -> EnhancedSentinelBubble.ThreatLevel.SAFE
            OTPScamDetector.ThreatLevel.MEDIUM -> EnhancedSentinelBubble.ThreatLevel.WARNING
            OTPScamDetector.ThreatLevel.HIGH -> EnhancedSentinelBubble.ThreatLevel.DANGER
            OTPScamDetector.ThreatLevel.CRITICAL -> EnhancedSentinelBubble.ThreatLevel.CRITICAL
        }
    }

    private fun mapLinkLevel(level: LinkSafetyDetector.ThreatLevel): EnhancedSentinelBubble.ThreatLevel {
        return when (level) {
            LinkSafetyDetector.ThreatLevel.SAFE -> EnhancedSentinelBubble.ThreatLevel.SAFE
            LinkSafetyDetector.ThreatLevel.MEDIUM -> EnhancedSentinelBubble.ThreatLevel.WARNING
            LinkSafetyDetector.ThreatLevel.HIGH -> EnhancedSentinelBubble.ThreatLevel.DANGER
            LinkSafetyDetector.ThreatLevel.CRITICAL -> EnhancedSentinelBubble.ThreatLevel.CRITICAL
        }
    }

    // ── Result data classes ──────────────────────────────────────────────

    data class ScanResult(
        val threats: List<DetectedThreat>,
        val scannedTextLength: Int = 0,
        val linkCount: Int = 0
    ) {
        val hasThreat: Boolean get() = threats.isNotEmpty()
        val worstThreat: DetectedThreat? get() = threats.maxByOrNull { it.level.ordinal }

        /** Build bubble display message from worst threat */
        fun bubbleMessage(): String {
            val threat = worstThreat ?: return "✓ Safe"
            return when {
                threat.isBlockchainVerified && threat.communityReports > 0 ->
                    "🔐 VERIFIED (${threat.communityReports}+ reports)"
                threat.isBlockchainVerified ->
                    "🔐 BLOCKCHAIN VERIFIED"
                else -> when (threat.level) {
                    EnhancedSentinelBubble.ThreatLevel.CRITICAL ->
                        "🚨 ${threat.type} ${(threat.confidence * 100).toInt()}%"
                    EnhancedSentinelBubble.ThreatLevel.DANGER ->
                        "⚠️ ${threat.type} ${(threat.confidence * 100).toInt()}%"
                    EnhancedSentinelBubble.ThreatLevel.WARNING ->
                        "⚠️ ${threat.type}"
                    else -> "ℹ️ ${threat.type}"
                }
            }
        }

        /** Build ThreatExpandedView.ThreatData from worst threat */
        fun expandedData(): ThreatExpandedView.ThreatData? {
            val threat = worstThreat ?: return null
            return ThreatExpandedView.ThreatData(
                level = threat.level,
                title = threat.title,
                message = threat.message,
                details = threat.redFlags,
                recommendations = threat.recommendations
            )
        }

        /** Bubble threat level */
        fun bubbleLevel(): EnhancedSentinelBubble.ThreatLevel {
            return worstThreat?.level ?: EnhancedSentinelBubble.ThreatLevel.SAFE
        }

        companion object {
            fun safe() = ScanResult(emptyList())
        }
    }

    data class DetectedThreat(
        val type: String,
        val level: EnhancedSentinelBubble.ThreatLevel,
        val title: String,
        val message: String,
        val confidence: Float,
        val isBlockchainVerified: Boolean = false,
        val communityReports: Int = 0,
        val redFlags: List<String> = emptyList(),
        val recommendations: List<String> = emptyList(),
        val category: AlertCategory = AlertCategory.PHISHING_LINK
    )
}
