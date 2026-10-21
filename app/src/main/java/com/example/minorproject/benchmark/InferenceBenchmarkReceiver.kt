package com.example.minorproject.benchmark

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.example.minorproject.engine.ThreatInput
import com.example.minorproject.engine.UnifiedThreatEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * NeuroHawk — On-Device Inference Benchmark Receiver
 * ====================================================
 * Triggered via ADB:
 *
 *   adb shell am broadcast \
 *     -a com.example.minorproject.BENCHMARK_INFERENCE \
 *     --ei n_runs 50 --ei n_warmup 5 \
 *     -n com.example.minorproject/.benchmark.InferenceBenchmarkReceiver
 *
 * Fixed input text (same as ai_training/measure_latency.py protocol):
 *   "HDFC Bank: Your credit card statement for July is ready. Pay Rs 12,450 by Aug 15."
 *
 * Results written to:
 *   /data/data/com.example.minorproject/files/latency_results.json
 *
 * Then pull with:
 *   adb pull /data/data/com.example.minorproject/files/latency_results.json
 *
 * This receiver is ONLY active in debug builds. See AndroidManifest.xml (debug sourceSet).
 */
class InferenceBenchmarkReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SentinelX.Benchmark"
        const val ACTION = "com.example.minorproject.BENCHMARK_INFERENCE"
        const val RESULTS_FILE = "latency_results.json"

        // Fixed input per latency protocol — SAME text as measure_latency.py
        private const val FIXED_INPUT = (
            "HDFC Bank: Your credit card statement for July is ready. " +
            "Pay Rs 12,450 by Aug 15. Log in to https://hdfcbank.com"
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return

        val nRuns   = intent.getIntExtra("n_runs",   50)
        val nWarmup = intent.getIntExtra("n_warmup",  5)
        Log.i(TAG, "Benchmark starting: n_runs=$nRuns warmup=$nWarmup")

        if (!UnifiedThreatEngine.isReady()) {
            Log.w(TAG, "UnifiedThreatEngine not ready — initializing")
            UnifiedThreatEngine.init(context.applicationContext)
            Thread.sleep(500) // allow init
        }

        val input = ThreatInput(
            text          = FIXED_INPUT,
            sourceApp     = "benchmark",
            sourceContext = "benchmark",
        )

        // Warm-up runs (discarded)
        Log.d(TAG, "Warm-up: $nWarmup runs")
        repeat(nWarmup) {
            try { UnifiedThreatEngine.analyze(input) } catch (_: Exception) {}
        }

        // Timed runs
        Log.d(TAG, "Timing: $nRuns runs")
        val times = LongArray(nRuns)
        for (i in 0 until nRuns) {
            val t0 = System.nanoTime()
            try { UnifiedThreatEngine.analyze(input) } catch (_: Exception) {}
            times[i] = (System.nanoTime() - t0) / 1_000_000L  // → ms
        }

        val sorted = times.sorted()
        val result = JSONObject().apply {
            put("status",              "MEASURED")
            put("measured_at",         java.time.Instant.now().toString())
            put("n_timed_runs",        nRuns)
            put("n_warmup_discarded",  nWarmup)
            put("input_text",          FIXED_INPUT.take(80))
            put("model",               "sentinelx (current active model)")
            put("p10_ms",  percentile(sorted, 10))
            put("p25_ms",  percentile(sorted, 25))
            put("p50_ms",  percentile(sorted, 50))
            put("p75_ms",  percentile(sorted, 75))
            put("p90_ms",  percentile(sorted, 90))
            put("p95_ms",  percentile(sorted, 95))
            put("max_ms",  sorted.last())
            put("mean_ms", times.average().toLong())
            put("raw_times_ms", JSONArray(times.toTypedArray()))
            put("device_state", JSONObject().apply {
                put("note", "Run while screen ON — no charging assumed")
            })
        }

        val outFile = File(context.filesDir, RESULTS_FILE)
        outFile.writeText(result.toString(2))
        Log.i(TAG, "✅ Benchmark complete. p50=${percentile(sorted,50)}ms p95=${percentile(sorted,95)}ms → $outFile")
    }

    private fun percentile(sorted: List<Long>, p: Int): Long {
        if (sorted.isEmpty()) return -1L
        val idx = ((p / 100.0) * (sorted.size - 1)).toInt().coerceIn(0, sorted.size - 1)
        return sorted[idx]
    }
}
