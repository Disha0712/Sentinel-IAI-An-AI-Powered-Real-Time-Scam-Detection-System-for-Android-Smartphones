package com.example.minorproject.ai

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.learningStore: DataStore<Preferences> by preferencesDataStore("self_learning")

/**
 * SELF-LEARNING MANAGER
 * Tracks user feedback on alerts and adjusts detection thresholds over time.
 *
 * Learning mechanism:
 * - When user confirms ➯ boost confidence for similar patterns
 * - When user dismisses ➯ lower confidence for similar patterns
 * - Adjusts per-category thresholds stored in DataStore
 */
class SelfLearningManager(private val context: Context) {

    companion object {
        private const val TAG = "SelfLearning"

        // DataStore keys
        private val KEY_SMS_THRESHOLD = floatPreferencesKey("sms_threshold")
        private val KEY_URL_THRESHOLD = floatPreferencesKey("url_threshold")
        private val KEY_TOTAL_CONFIRMED = intPreferencesKey("total_confirmed")
        private val KEY_TOTAL_DISMISSED = intPreferencesKey("total_dismissed")
        private val KEY_TOTAL_SCANS = intPreferencesKey("total_scans")
        private val KEY_LEARNING_RATE = floatPreferencesKey("learning_rate")

        // Defaults
        private const val DEFAULT_SMS_THRESHOLD = 0.5f
        private const val DEFAULT_URL_THRESHOLD = 0.5f
        private const val DEFAULT_LEARNING_RATE = 0.01f
        private const val MIN_THRESHOLD = 0.3f
        private const val MAX_THRESHOLD = 0.8f
    }

    /** Record that user confirmed an alert as legitimate threat. */
    suspend fun recordConfirmed(category: String) {
        context.learningStore.edit { prefs ->
            val confirmed = prefs[KEY_TOTAL_CONFIRMED] ?: 0
            prefs[KEY_TOTAL_CONFIRMED] = confirmed + 1

            // Slightly lower threshold → more sensitive for this category
            val lr = prefs[KEY_LEARNING_RATE] ?: DEFAULT_LEARNING_RATE
            adjustThreshold(prefs, category, -lr)
        }
        Log.d(TAG, "✅ Alert confirmed ($category) — threshold decreased")
    }

    /** Record that user dismissed an alert as false positive. */
    suspend fun recordDismissed(category: String) {
        context.learningStore.edit { prefs ->
            val dismissed = prefs[KEY_TOTAL_DISMISSED] ?: 0
            prefs[KEY_TOTAL_DISMISSED] = dismissed + 1

            // Slightly raise threshold → less sensitive for this category
            val lr = prefs[KEY_LEARNING_RATE] ?: DEFAULT_LEARNING_RATE
            adjustThreshold(prefs, category, lr)
        }
        Log.d(TAG, "❌ Alert dismissed ($category) — threshold increased")
    }

    /** Record a scan (for stats). */
    suspend fun recordScan() {
        context.learningStore.edit { prefs ->
            val scans = prefs[KEY_TOTAL_SCANS] ?: 0
            prefs[KEY_TOTAL_SCANS] = scans + 1
        }
    }

    /** Get the current detection threshold for a category. */
    suspend fun getThreshold(category: String): Float {
        return context.learningStore.data.map { prefs ->
            when (category) {
                "sms" -> prefs[KEY_SMS_THRESHOLD] ?: DEFAULT_SMS_THRESHOLD
                "url" -> prefs[KEY_URL_THRESHOLD] ?: DEFAULT_URL_THRESHOLD
                else -> DEFAULT_SMS_THRESHOLD
            }
        }.first()
    }

    /** Get learning statistics. */
    suspend fun getStats(): LearningStats {
        return context.learningStore.data.map { prefs ->
            LearningStats(
                smsThreshold = prefs[KEY_SMS_THRESHOLD] ?: DEFAULT_SMS_THRESHOLD,
                urlThreshold = prefs[KEY_URL_THRESHOLD] ?: DEFAULT_URL_THRESHOLD,
                totalConfirmed = prefs[KEY_TOTAL_CONFIRMED] ?: 0,
                totalDismissed = prefs[KEY_TOTAL_DISMISSED] ?: 0,
                totalScans = prefs[KEY_TOTAL_SCANS] ?: 0
            )
        }.first()
    }

    /** Combine AI score with rule-based score, weighted by learning. */
    suspend fun getCombinedScore(
        ruleScore: Float,
        aiScore: Float,
        category: String
    ): Float {
        if (aiScore < 0) return ruleScore  // AI not available, use rule-based only

        val threshold = getThreshold(category)
        // Weighted combination: AI gets more weight as learning progresses
        val stats = getStats()
        val totalFeedback = stats.totalConfirmed + stats.totalDismissed
        val aiWeight = (totalFeedback.coerceAtMost(100) / 100f) * 0.4f + 0.3f  // 0.3 to 0.7
        val ruleWeight = 1f - aiWeight

        val combined = (ruleScore * ruleWeight) + (aiScore * aiWeight)
        return combined.coerceIn(0f, 1f)
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private fun adjustThreshold(prefs: MutablePreferences, category: String, delta: Float) {
        val key = when (category) {
            "sms" -> KEY_SMS_THRESHOLD
            "url" -> KEY_URL_THRESHOLD
            else -> KEY_SMS_THRESHOLD
        }
        val current = prefs[key] ?: DEFAULT_SMS_THRESHOLD
        prefs[key] = (current + delta).coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
    }

    data class LearningStats(
        val smsThreshold: Float,
        val urlThreshold: Float,
        val totalConfirmed: Int,
        val totalDismissed: Int,
        val totalScans: Int
    )
}
