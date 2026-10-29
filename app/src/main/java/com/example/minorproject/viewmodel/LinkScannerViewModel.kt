package com.example.minorproject.viewmodel

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.minorproject.ai.UrlAnalyzer
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskIndicator
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.UrlScanResult
import com.example.minorproject.engine.NeuroHawkFlags
import com.example.minorproject.engine.UrlIntelligenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LinkScannerViewModel : ViewModel() {

    val urlInput = mutableStateOf("")
    val isScanning = mutableStateOf(false)
    val scanResult = mutableStateOf<UrlScanResult?>(null)
    val scanHistory = mutableListOf<UrlScanResult>()
    // Exposed for LinkScannerScreen UrlIntelCard display
    val lastUrlIntelResult = mutableStateOf<com.example.minorproject.engine.UrlIntelResult?>(null)

    fun scanUrl(url: String) {
        if (url.isBlank()) return

        isScanning.value = true
        scanResult.value = null

        viewModelScope.launch {
            delay(600) // Brief animation delay
            val result = withContext(Dispatchers.Default) {
                val baseResult = UrlAnalyzer.analyzeUrl(url)
                if (NeuroHawkFlags.URL_INTELLIGENCE_ENABLED) {
                    try {
                        val intel = UrlIntelligenceEngine.analyzeText(url, listOf(url))
                        val indicators = baseResult.indicators.toMutableList()
                        if (intel.impersonationSuspected) {
                            indicators.add(
                                RiskIndicator(
                                    name = "Brand Impersonation Detected",
                                    description = "Domain mimics a protected brand without official authorization",
                                    severity = RiskLevel.DANGER,
                                    score = 40
                                )
                            )
                        }
                        if (intel.typosquattingDetected) {
                            indicators.add(
                                RiskIndicator(
                                    name = "Typosquatting Detected",
                                    description = "Domain employs deceptive character substitution or homoglyphs",
                                    severity = RiskLevel.HIGH,
                                    score = 30
                                )
                            )
                        }
                        for (obs in intel.observed) {
                            indicators.add(
                                RiskIndicator(
                                    name = "URL Signal",
                                    description = obs,
                                    severity = if (intel.riskScore > 0.5f) RiskLevel.HIGH else RiskLevel.MEDIUM,
                                    score = (intel.riskScore * 30).toInt().coerceAtLeast(10)
                                )
                            )
                        }

                        val combinedScore = maxOf(baseResult.riskScore, (intel.riskScore * 100).toInt())
                        val combinedLevel = when {
                            combinedScore >= 60 -> RiskLevel.DANGER
                            combinedScore >= 40 -> RiskLevel.HIGH
                            combinedScore >= 20 -> RiskLevel.MEDIUM
                            else -> RiskLevel.LOW
                        }

                        val recommendation = when {
                            intel.inferred.isNotEmpty() -> intel.inferred.joinToString("; ")
                            intel.observed.isNotEmpty() -> intel.observed.joinToString("; ")
                            else -> baseResult.recommendation
                        }

                        // Expose intel for UrlIntelCard display in LinkScannerScreen
                        lastUrlIntelResult.value = intel

                        baseResult.copy(
                            riskScore = combinedScore,
                            riskLevel = combinedLevel,
                            indicators = indicators,
                            recommendation = recommendation
                        )
                    } catch (_: Exception) {
                        lastUrlIntelResult.value = null
                        baseResult
                    }
                } else {
                    baseResult
                }
            }

            scanResult.value = result
            scanHistory.add(0, result)
            isScanning.value = false

            // Feed into ThreatManager so Dashboard/History stay in sync
            ThreatManager.recordScan()
            if (result.riskLevel >= RiskLevel.MEDIUM) {
                ThreatManager.addThreat(
                    title = "Suspicious Link: ${result.domain}",
                    description = "${result.recommendation} (${result.sslStatus})",
                    riskScore = result.riskScore,
                    riskLevel = result.riskLevel,
                    source = "Link Scanner",
                    category = AlertCategory.PHISHING_LINK
                )
            }
        }
    }

    fun clearResult() {
        scanResult.value = null
        urlInput.value = ""
    }
}
