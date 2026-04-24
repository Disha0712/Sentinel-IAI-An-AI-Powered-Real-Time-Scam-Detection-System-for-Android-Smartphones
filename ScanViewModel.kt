package com.example.minorproject

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.minorproject.data.ScanLogEntity
import com.example.minorproject.data.SentinelDatabase
import com.example.minorproject.threat.SharedThreatEngine
import com.example.minorproject.threat.ThreatResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class ScanUiState {
    object Idle : ScanUiState()
    object Scanning : ScanUiState()
    data class Result(val result: ThreatResult) : ScanUiState()
    data class Error(val message: String) : ScanUiState()
}

data class DashboardStats(
    val totalScanned: Int = 0,
    val totalDanger: Int = 0,
    val totalWarning: Int = 0,
    val recentThreats: List<ScanLogEntity> = emptyList()
)

class ScanViewModel(application: Application) : AndroidViewModel(application) {
    private val db = SentinelDatabase.getInstance(application)
    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()
    private val _stats = MutableStateFlow(DashboardStats())
    val stats: StateFlow<DashboardStats> = _stats.asStateFlow()

    init { SharedThreatEngine.init(application); loadStats() }

    // Uses the SAME SharedThreatEngine as accessibility overlay
    // guaranteeing identical scores inside and outside the app
    fun scanText(text: String) {
        if (text.isBlank() || text.length < 5) { _scanState.value = ScanUiState.Error("Enter a message to scan"); return }
        viewModelScope.launch(Dispatchers.Default) {
            _scanState.value = ScanUiState.Scanning
            try {
                val result = SharedThreatEngine.analyze(text)
                db.scanLogDao().insert(ScanLogEntity(
                    messageHash = result.messageHash, scamProbability = result.finalScore,
                    threatLevel = result.threatLevel.name, inferenceTimeMs = result.inferenceTimeMs,
                    sourceApp = "IN_APP", textPreview = result.textPreview,
                    mlProbability = result.mlProbability, urlRisk = result.urlRisk,
                    otpRisk = result.otpRisk, behavioralRisk = result.behavioralRisk
                ))
                _scanState.value = ScanUiState.Result(result)
                loadStats()
            } catch (e: Exception) { _scanState.value = ScanUiState.Error(e.message ?: "Analysis failed") }
        }
    }

    fun loadStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _stats.value = DashboardStats(
                totalScanned  = db.scanLogDao().totalScanned(),
                totalDanger   = db.scanLogDao().totalHighRisk(),
                totalWarning  = db.scanLogDao().totalWarning(),
                recentThreats = db.scanLogDao().getThreatsOnly(10)
            )
        }
    }

    fun resetScan() { _scanState.value = ScanUiState.Idle }
}
