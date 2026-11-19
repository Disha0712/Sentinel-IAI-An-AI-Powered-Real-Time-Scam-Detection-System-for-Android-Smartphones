package com.example.minorproject

import android.app.Application
import android.util.Log
import com.example.minorproject.engine.UnifiedThreatEngine

class SentinelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.google.firebase.FirebaseApp.initializeApp(this)
        com.example.minorproject.engine.NeuroHawkFlags.initFromPreferences(this)
        // UnifiedThreatEngine.init() is idempotent and initialises TFLiteInferenceEngine internally.
        // Calling it here ensures the engine is warm before any Service or Activity starts.
        // Belt-and-suspenders: catch any TFLite init failure so the app always starts.
        try {
            UnifiedThreatEngine.init(this)
        } catch (e: Exception) {
            Log.e("NeuroHawk", "Engine init failed, running in rule-only mode: ${e.message}")
        }
    }
}
