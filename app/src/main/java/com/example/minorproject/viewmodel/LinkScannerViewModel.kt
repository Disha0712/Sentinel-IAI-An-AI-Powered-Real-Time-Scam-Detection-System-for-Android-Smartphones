package com.example.minorproject.viewmodel

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.minorproject.ai.UrlAnalyzer
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.data.model.AlertCategory
import com.example.minorproject.data.model.RiskLevel
import com.example.minorproject.data.model.UrlScanResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LinkScannerViewModel : ViewModel() {

    val urlInput = mutableStateOf("")
    val isScanning = mutableStateOf(false)
    val scanResult = mutableStateOf<UrlScanResult?>(null)
    val scanHistory = mutableListOf<UrlScanResult>()

    fun scanUrl(url: String) {
        if (url.isBlank()) return

        isScanning.value = true
        scanResult.value = null

        viewModelScope.launch {
            delay(1500) // Simulate scanning animation
            val result = UrlAnalyzer.analyzeUrl(url)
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
