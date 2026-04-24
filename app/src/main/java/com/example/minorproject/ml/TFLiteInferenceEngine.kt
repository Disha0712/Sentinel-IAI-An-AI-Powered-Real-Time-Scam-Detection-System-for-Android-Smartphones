package com.example.minorproject.ml

import android.content.Context
import android.content.res.AssetFileDescriptor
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

    private var interpreter: Interpreter? = null
    private val lock = Any()

    fun init(context: Context) {
        synchronized(lock) {
            if (interpreter != null) return
            val options = Interpreter.Options().apply {
                numThreads = 4
                useXNNPACK = true
            }
            interpreter = Interpreter(loadModelFile(context), options)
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

    fun runInference(inputIds: IntArray, attentionMask: IntArray): InferenceResult {
        val interp = synchronized(lock) {
            interpreter ?: error("TFLiteInferenceEngine not initialized")
        }

        // Shape: [1, 128]
        val inputIdsTensor = Array(1) { inputIds }
        val attentionMaskTensor = Array(1) { attentionMask }
        val outputTensor = Array(1) { FloatArray(2) }

        val outputs = mapOf(0 to outputTensor)

        val start = System.currentTimeMillis()
        synchronized(lock) {
            interp.runForMultipleInputsOutputs(arrayOf(inputIdsTensor, attentionMaskTensor), outputs)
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
        }
    }
}
