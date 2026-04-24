package com.example.minorproject.intelligence

import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Vision & Screen Intelligence Engine (VSIE)
 * Extracts contextual input from accessibility nodes privately.
 * All data is processed in-memory and never persisted.
 */
class VisionScreenIntelligenceEngine(private val context: Context) {

    companion object {
        private const val TAG = "VSIE"
    }

    /**
     * Extract screen content from accessibility nodes.
     */
    suspend fun extractFromAccessibility(rootNode: AccessibilityNodeInfo?): ScreenContent {
        return withContext(Dispatchers.Default) {
            val texts = mutableListOf<String>()
            val inputFields = mutableListOf<InputField>()
            val buttons = mutableListOf<String>()

            try {
                rootNode?.let { traverseNode(it, texts, inputFields, buttons, depth = 0) }
            } catch (e: Exception) {
                Log.e(TAG, "Error traversing accessibility nodes", e)
            }

            ScreenContent(
                allText = texts.joinToString(" "),
                inputFields = inputFields,
                buttons = buttons,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo,
        texts: MutableList<String>,
        inputFields: MutableList<InputField>,
        buttons: MutableList<String>,
        depth: Int
    ) {
        // Prevent stack overflow on deeply nested views
        if (depth > 30) return

        // Extract text
        node.text?.toString()?.let { text ->
            if (text.isNotBlank() && text.length > 1) {
                texts.add(text)
            }
        }

        // Content description
        node.contentDescription?.toString()?.let { desc ->
            if (desc.isNotBlank() && desc.length > 1) {
                texts.add(desc)
            }
        }

        // Extract input fields
        if (node.isEditable) {
            inputFields.add(
                InputField(
                    text = node.text?.toString() ?: "",
                    hint = node.hintText?.toString() ?: "",
                    className = node.className?.toString() ?: "",
                    isPassword = node.isPassword
                )
            )
        }

        // Extract buttons
        if (node.isClickable && node.className?.contains("Button") == true) {
            node.text?.toString()?.let { buttons.add(it) }
        }

        // Traverse children
        for (i in 0 until node.childCount) {
            try {
                node.getChild(i)?.let { child ->
                    traverseNode(child, texts, inputFields, buttons, depth + 1)
                    child.recycle()
                }
            } catch (e: Exception) {
                // Skip problematic child nodes
            }
        }
    }

    /**
     * Decode QR code and interpret payment intent.
     */
    fun decodeQRIntent(qrContent: String): PaymentIntent? {
        return try {
            when {
                qrContent.startsWith("upi://") -> parseUPIIntent(qrContent)
                qrContent.contains("bhim") -> parseUPIIntent(qrContent)
                else -> null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding QR intent", e)
            null
        }
    }

    private fun parseUPIIntent(upiString: String): PaymentIntent {
        val params = try {
            upiString.substringAfter("?")
                .split("&")
                .filter { it.contains("=") }
                .associate { param ->
                    val parts = param.split("=", limit = 2)
                    parts[0] to (parts.getOrNull(1) ?: "")
                }
        } catch (e: Exception) {
            emptyMap()
        }

        return PaymentIntent(
            type = if (params.containsKey("am")) PaymentType.SEND else PaymentType.RECEIVE,
            vpa = params["pa"] ?: "",
            amount = params["am"]?.toDoubleOrNull(),
            merchant = params["pn"] ?: "",
            transactionNote = params["tn"] ?: ""
        )
    }

    // Data classes
    data class ScreenContent(
        val allText: String,
        val inputFields: List<InputField>,
        val buttons: List<String>,
        val timestamp: Long
    )

    data class InputField(
        val text: String,
        val hint: String,
        val className: String,
        val isPassword: Boolean
    )

    data class PaymentIntent(
        val type: PaymentType,
        val vpa: String,
        val amount: Double?,
        val merchant: String,
        val transactionNote: String
    )

    enum class PaymentType {
        SEND, RECEIVE, UNKNOWN
    }
}
