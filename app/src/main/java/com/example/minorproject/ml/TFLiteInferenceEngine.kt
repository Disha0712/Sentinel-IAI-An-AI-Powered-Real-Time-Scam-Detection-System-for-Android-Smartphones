package com.example.minorproject.ml

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.exp

enum class ThreatLevel { SAFE, WARNING, DANGER }

data class InferenceResult(
    val scamProbability: Float,
    val threatLevel: ThreatLevel,
    val inferenceTimeMs: Long,
    val logits: FloatArray,
    val textSnippet: String = "",
    val category: String = ""
)

object TFLiteInferenceEngine {

    private const val TAG = "TFLiteInferenceEngine"
    private var interpreter: Interpreter? = null
    private val lock = Any()

    // Resolved tensor indices — set during init() by inspecting tensor names.
    private var inputIdsIndex: Int = -1
    private var attentionMaskIndex: Int = -1

    // Flag set to false when the model fails to load (e.g. unsupported op on this device).
    // When false, runInference() returns null and the engine falls back to rule-based scoring.
    var modelAvailable: Boolean = false
        private set

    fun init(context: Context) {
        synchronized(lock) {
            if (interpreter != null) return
            try {
                val options = Interpreter.Options().apply {
                    val cores = Runtime.getRuntime().availableProcessors()
                    numThreads = if (cores >= 4) 4 else 2
                    useXNNPACK = true
                }
                val interp = Interpreter(loadModelFile(context), options)
                interpreter = interp

                // Resolve input tensor indices by name — never rely on positional order.
                val inputCount = interp.inputTensorCount
                for (i in 0 until inputCount) {
                    val name = interp.getInputTensor(i).name().lowercase()
                    when {
                        "input_id" in name -> inputIdsIndex = i
                        "attention" in name || "attn" in name -> attentionMaskIndex = i
                    }
                }
                // Fallback if name matching fails
                if (inputIdsIndex < 0 || attentionMaskIndex < 0) {
                    Log.w(TAG, "Could not resolve tensor indices by name; falling back to [attn=0,ids=1]")
                    attentionMaskIndex = 0
                    inputIdsIndex = 1
                }
                modelAvailable = true
                Log.d(TAG, "✅ Model loaded. input_ids=$inputIdsIndex, attention_mask=$attentionMaskIndex")
            } catch (e: Exception) {
                // Model uses an op not supported by this device's TFLite runtime.
                // Log the error and continue — the app will use rule-based detection only.
                modelAvailable = false
                Log.e(TAG, "⚠️ TFLite model failed to load — falling back to rule-based detection. Reason: ${e.message}")
            }
        }
    }

    private fun loadModelFile(context: Context): MappedByteBuffer {
        val afd: AssetFileDescriptor = context.assets.openFd("sentinelx_model.tflite")
        return FileInputStream(afd.fileDescriptor).channel.map(
            FileChannel.MapMode.READ_ONLY,
            afd.startOffset,
            afd.declaredLength
        )
    }

    fun runInference(inputIds: IntArray, attentionMask: IntArray): InferenceResult? {
        // Return null when model failed to load — callers must handle null gracefully.
        if (!modelAvailable) return null
        val interp = synchronized(lock) {
            interpreter ?: return null
        }

        // Shape: [1, 128]
        val inputIdsTensor = Array(1) { inputIds }
        val attentionMaskTensor = Array(1) { attentionMask }
        val outputTensor = Array(1) { FloatArray(2) }

        val outputs = mapOf(0 to outputTensor)

        // Build input array with correct index positions.
        // Model tensor names are alphabetical: attention_mask=index 0, input_ids=index 1.
        val inputs = arrayOfNulls<Any>(2)
        inputs[inputIdsIndex] = inputIdsTensor
        inputs[attentionMaskIndex] = attentionMaskTensor

        val start = System.currentTimeMillis()
        synchronized(lock) {
            interp.runForMultipleInputsOutputs(inputs, outputs)
        }
        val elapsed = System.currentTimeMillis() - start

        val logits = outputTensor[0]
        val probs = softmax(logits)
        val scamProb = probs[1]

        val level = when {
            scamProb >= 0.70f -> ThreatLevel.DANGER
            scamProb >= 0.30f -> ThreatLevel.WARNING
            else -> ThreatLevel.SAFE
        }

        return InferenceResult(
            scamProbability = scamProb,
            threatLevel = level,
            inferenceTimeMs = elapsed,
            logits = logits
        )
    }

    private fun softmax(logits: FloatArray): FloatArray {
        val max = logits.max()
        val exps = FloatArray(logits.size) { exp((logits[it] - max).toDouble()).toFloat() }
        val sum = exps.sum()
        return FloatArray(exps.size) { exps[it] / sum }
    }

    fun close() {
        synchronized(lock) {
            interpreter?.close()
            interpreter = null
            inputIdsIndex = -1
            attentionMaskIndex = -1
        }
    }
}
