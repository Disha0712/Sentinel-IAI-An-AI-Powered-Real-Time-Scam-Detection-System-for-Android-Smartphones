package com.example.minorproject.ml

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

class WordPieceTokenizer(context: Context) {

    private val vocab: Map<String, Int>
    private val clsId: Int
    private val sepId: Int
    private val padId: Int
    private val unkId: Int
    val maxLen = 128

    init {
        val map = mutableMapOf<String, Int>()
        context.assets.open("vocab.txt").use { stream ->
            BufferedReader(InputStreamReader(stream)).readLines().forEachIndexed { idx, line ->
                map[line.trim()] = idx
            }
        }
        vocab = map
        clsId = map["[CLS]"] ?: 101
        sepId = map["[SEP]"] ?: 102
        padId = map["[PAD]"] ?: 0
        unkId = map["[UNK]"] ?: 100
    }

    data class TokenizerOutput(
        val inputIds: IntArray,
        val attentionMask: IntArray
    )

    fun tokenize(text: String): TokenizerOutput {
        val cleaned = text.lowercase().trim()
        val words = whitespaceAndPunctuationTokenize(cleaned)
        val tokens = mutableListOf<Int>()

        for (word in words) {
            if (tokens.size >= maxLen - 2) break
            val wordPieces = wordpieceEncode(word)
            for (piece in wordPieces) {
                if (tokens.size >= maxLen - 2) break
                tokens.add(piece)
            }
        }

        val inputIds = IntArray(maxLen) { padId }
        val attentionMask = IntArray(maxLen) { 0 }

        inputIds[0] = clsId
        attentionMask[0] = 1

        tokens.forEachIndexed { i, id ->
            inputIds[i + 1] = id
            attentionMask[i + 1] = 1
        }

        val sepPos = tokens.size + 1
        if (sepPos < maxLen) {
            inputIds[sepPos] = sepId
            attentionMask[sepPos] = 1
        }

        return TokenizerOutput(inputIds, attentionMask)
    }

    private fun whitespaceAndPunctuationTokenize(text: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            when {
                ch.isWhitespace() -> {
                    if (sb.isNotEmpty()) { result.add(sb.toString()); sb.clear() }
                }
                isPunctuation(ch) -> {
                    if (sb.isNotEmpty()) { result.add(sb.toString()); sb.clear() }
                    result.add(ch.toString())
                }
                else -> sb.append(ch)
            }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun isPunctuation(ch: Char): Boolean {
        val cp = ch.code
        return when {
            cp in 33..47 || cp in 58..64 || cp in 91..96 || cp in 123..126 -> true
            ch.category in setOf(
                CharCategory.DASH_PUNCTUATION,
                CharCategory.START_PUNCTUATION,
                CharCategory.END_PUNCTUATION,
                CharCategory.CONNECTOR_PUNCTUATION,
                CharCategory.OTHER_PUNCTUATION,
                CharCategory.INITIAL_QUOTE_PUNCTUATION,
                CharCategory.FINAL_QUOTE_PUNCTUATION
            ) -> true
            else -> false
        }
    }

    private fun wordpieceEncode(word: String): List<Int> {
        if (word.length > 200) return listOf(unkId)
        val subTokens = mutableListOf<Int>()
        var start = 0
        var isBad = false

        while (start < word.length) {
            var end = word.length
            var curSubStr: String? = null
            var curId = -1

            while (start < end) {
                val subStr = if (start == 0) word.substring(start, end) else "##${word.substring(start, end)}"
                val id = vocab[subStr]
                if (id != null) {
                    curSubStr = subStr
                    curId = id
                    break
                }
                end--
            }

            if (curSubStr == null) {
                isBad = true
                break
            }

            subTokens.add(curId)
            start = end
        }

        return if (isBad) listOf(unkId) else subTokens
    }
}
