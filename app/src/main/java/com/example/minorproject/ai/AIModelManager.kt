package com.example.minorproject.ai

import android.content.Context
import android.util.Log
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * AI MODEL MANAGER
 * Loads TFLite models from assets and runs inference for scam/phishing detection.
 *
 * Falls back gracefully if models are not present (rule-based still works).
 */
class AIModelManager(private val context: Context) {

    companion object {
        private const val TAG = "AIModelManager"
        private const val SMS_MODEL = "sms_model.tflite"
        private const val URL_MODEL = "url_model.tflite"
        private const val SMS_TOKENIZER = "sms_tokenizer.json"
        private const val URL_TOKENIZER = "url_tokenizer.json"
        private const val MAX_SMS_LEN = 100
        private const val MAX_URL_LEN = 200
    }

    private var smsInterpreter: Interpreter? = null
    private var urlInterpreter: Interpreter? = null
    private var smsWordIndex: Map<String, Int> = emptyMap()
    private var urlCharIndex: Map<String, Int> = emptyMap()
    private var smsCharLevel = false
    private var urlCharLevel = true

    var isInitialized = false
        private set

    /** Initialize models – call once on startup. */
    fun initialize() {
        try {
            smsInterpreter = loadModel(SMS_MODEL)
            urlInterpreter = loadModel(URL_MODEL)
            smsWordIndex = loadTokenizer(SMS_TOKENIZER).first
            smsCharLevel = loadTokenizer(SMS_TOKENIZER).second
            val urlTok = loadTokenizer(URL_TOKENIZER)
            urlCharIndex = urlTok.first
            urlCharLevel = urlTok.second
            isInitialized = smsInterpreter != null && urlInterpreter != null
            Log.d(TAG, "✅ AI Models initialized: $isInitialized")
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ AI Models not available (rule-based fallback active): ${e.message}")
            isInitialized = false
        }
    }

    /**
     * Predict scam probability for SMS/message text.
     * @return probability 0.0 (safe) to 1.0 (scam), or -1 if models not loaded.
     */
    fun predictSMS(text: String): Float {
        val interpreter = smsInterpreter ?: return -1f
        return try {
            val sequence = tokenize(text, smsWordIndex, smsCharLevel)
            val padded = padSequence(sequence, MAX_SMS_LEN)
            val input = ByteBuffer.allocateDirect(MAX_SMS_LEN * 4).apply {
                order(ByteOrder.nativeOrder())
                padded.forEach { putFloat(it.toFloat()) }
            }
            val output = Array(1) { FloatArray(1) }
            interpreter.run(input, output)
            output[0][0]
        } catch (e: Exception) {
            Log.e(TAG, "SMS prediction error: ${e.message}")
            -1f
        }
    }

    /**
     * Predict phishing probability for a URL.
     * @return probability 0.0 (safe) to 1.0 (phishing), or -1 if models not loaded.
     */
    fun predictURL(url: String): Float {
        val interpreter = urlInterpreter ?: return -1f
        return try {
            val sequence = tokenize(url, urlCharIndex, urlCharLevel)
            val padded = padSequence(sequence, MAX_URL_LEN)
            val input = ByteBuffer.allocateDirect(MAX_URL_LEN * 4).apply {
                order(ByteOrder.nativeOrder())
                padded.forEach { putFloat(it.toFloat()) }
            }
            val output = Array(1) { FloatArray(1) }
            interpreter.run(input, output)
            output[0][0]
        } catch (e: Exception) {
            Log.e(TAG, "URL prediction error: ${e.message}")
            -1f
        }
    }

    /** Release model resources. */
    fun close() {
        smsInterpreter?.close()
        urlInterpreter?.close()
        smsInterpreter = null
        urlInterpreter = null
        isInitialized = false
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private fun loadModel(fileName: String): Interpreter? {
        return try {
            val modelBuffer = loadMappedFile(fileName)
            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            Interpreter(modelBuffer, options)
        } catch (e: Exception) {
            Log.w(TAG, "Could not load model $fileName: ${e.message}")
            null
        }
    }

    private fun loadMappedFile(fileName: String): MappedByteBuffer {
        val fd = context.assets.openFd(fileName)
        val inputStream = FileInputStream(fd.fileDescriptor)
        val channel = inputStream.channel
        return channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    private fun loadTokenizer(fileName: String): Pair<Map<String, Int>, Boolean> {
        return try {
            val json = context.assets.open(fileName).bufferedReader().use { it.readText() }
            val obj = JSONObject(json)
            val charLevel = obj.optBoolean("char_level", false)
            val wordIndexObj = obj.getJSONObject("word_index")
            val map = mutableMapOf<String, Int>()
            wordIndexObj.keys().forEach { key ->
                map[key] = wordIndexObj.getInt(key)
            }
            Pair(map, charLevel)
        } catch (e: Exception) {
            Log.w(TAG, "Could not load tokenizer $fileName: ${e.message}")
            Pair(emptyMap(), false)
        }
    }

    private fun tokenize(text: String, wordIndex: Map<String, Int>, charLevel: Boolean): List<Int> {
        val tokens = if (charLevel) {
            text.lowercase().map { it.toString() }
        } else {
            text.lowercase().split("\\s+".toRegex())
        }
        return tokens.map { wordIndex[it] ?: 0 }
    }

    private fun padSequence(sequence: List<Int>, maxLen: Int): List<Int> {
        return when {
            sequence.size >= maxLen -> sequence.take(maxLen)
            else -> sequence + List(maxLen - sequence.size) { 0 }
        }
    }
}
