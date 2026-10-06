package com.example.minorproject.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.example.minorproject.logging.SupabaseLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FeedbackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val textHash = intent.getStringExtra("EXTRA_HASH") ?: return START_NOT_STICKY

        serviceScope.launch {
            val fbAction = when (action) {
                "ACTION_MARK_SAFE" -> SupabaseLogger.FeedbackAction.MARK_SAFE
                "ACTION_BLOCK" -> SupabaseLogger.FeedbackAction.BLOCK
                "ACTION_REPORT" -> SupabaseLogger.FeedbackAction.REPORT
                else -> null
            }
            fbAction?.let {
                SupabaseLogger.logFeedback(textHash, it)
            }
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
