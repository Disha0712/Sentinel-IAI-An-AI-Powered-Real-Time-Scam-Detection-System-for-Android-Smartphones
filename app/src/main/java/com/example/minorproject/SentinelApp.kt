package com.example.minorproject

import android.app.Application
import com.example.minorproject.engine.UnifiedThreatEngine

class SentinelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.google.firebase.FirebaseApp.initializeApp(this)
        com.example.minorproject.engine.NeuroHawkFlags.initFromPreferences(this)
        // UnifiedThreatEngine.init() is idempotent and initialises TFLiteInferenceEngine internally.
        // Calling it here ensures the engine is warm before any Service or Activity starts.
        UnifiedThreatEngine.init(this)
    }
}
