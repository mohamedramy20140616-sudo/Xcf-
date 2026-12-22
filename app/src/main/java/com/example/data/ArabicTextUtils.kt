package com.example.data

import org.json.JSONArray
import java.security.MessageDigest

object ArabicTextUtils {

    private val DIACRITICS_REGEX = Regex("[\\u0617-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")
    private val PUNCT_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun normalize(text: String): String {
        return text
            .lowercase()
            .replace(DIACRITICS_REGEX, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace("ـ", "")
            .replace(PUNCT_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun hashQuestion(questionText: String): String {
        val norm = normalize(questionText)
        val digest = MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun encodeOptions(options: List<String>): String {
        val arr = JSONArray()
        options.map { it.trim() }.filter { it.isNotEmpty() }.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeOptions(optionsJson: String): List<String> {
        if (optionsJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(optionsJson)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Ranks document chunks against a user query using normalized Arabic/Latin keyword overlap.
     * Supports arbitrarily large projects by scanning indexed summaries & text snippets locally.
     */
    fun rankRelevantChunks(
        query: String,
        chunks: List<DocumentChunkEntity>,
        maxResults: Int = 8
    ): List<DocumentChunkEntity> {
        if (chunks.isEmpty()) return emptyList()
        val stopWords = setOf(
            "في", "من", "الي", "على", "عن", "مع", "هذا", "هذه", "التي", "الذي",
            "كل", "ما", "هل", "او", "و", "ان", "لا", "لي", "هات", "اريد", "عايز",
            "the", "and", "for", "with", "what", "how", "all", "from"
        )
        val tokens = normalize(query)
            .split(" ")
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()

        if (tokens.isEmpty()) {
            return chunks.take(maxResults)
        }

        val scored = chunks.map { chunk ->
            val haystack = normalize("${chunk.detectedTopic} ${chunk.summaryNote} ${chunk.textContent} ${chunk.fileName}")
            var score = 0
            for (token in tokens) {
                if (haystack.contains(token)) {
                    score += if (normalize(chunk.detectedTopic).contains(token)) 4 else 2
                }
            }
            // Prefer chunks with rich summaries or raw text
            if (chunk.summaryNote.isNotBlank() || chunk.textContent.isNotBlank()) {
                score += 1
            }
            chunk to score
        }

        val positive = scored.filter { it.second > 1 }.sortedByDescending { it.second }
        return if (positive.isNotEmpty()) {
            positive.take(maxResults).map { it.first }
        } else {
            chunks.take(maxResults)
        }
    }

    fun formatPageRange(start: Int, end: Int, fileType: String): String {
        return when (fileType) {
            StudyFileType.PDF.code -> if (start == end) "ص $start" else "ص $start - $end"
            StudyFileType.IMAGE.code -> "صورة"
            else -> "الجزء $start"
        }
    }
}
