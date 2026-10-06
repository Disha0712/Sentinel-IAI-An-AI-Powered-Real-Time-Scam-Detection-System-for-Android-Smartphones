package com.example.minorproject.logging

import android.util.Log
import com.example.minorproject.auth.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object SupabaseLogger {

    private const val TAG = "SupabaseLogger"
    // Use your actual Supabase URL and Anon Key here
    private const val SUPABASE_URL = "https://your-project-ref.supabase.co"
    private const val SUPABASE_ANON_KEY = "your-anon-key"

    private val client = OkHttpClient()

    enum class FeedbackAction { MARK_SAFE, BLOCK, REPORT }

    suspend fun logFeedback(textHash: String, action: FeedbackAction) = withContext(Dispatchers.IO) {
        val uid = SessionManager.currentUID() ?: return@withContext
        try {
            val payload = JSONObject().apply {
                put("uid", uid)
                put("text_hash", textHash)
                put("action", action.name)
            }.toString()

            val request = Request.Builder()
                .url("$SUPABASE_URL/rest/v1/feedback")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $SUPABASE_ANON_KEY")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.e(TAG, "Feedback log failed: HTTP ${response.code}")
            } else {
                Log.d(TAG, "Feedback logged successfully")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Feedback log exception: ${e.message}")
        }
    }
}
