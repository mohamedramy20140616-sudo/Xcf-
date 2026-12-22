package com.example.data

import org.json.JSONArray
import org.json.JSONObject

object StudyExporter {

    fun toMarkdown(projectTitle: String, questions: List<QuestionEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("# بنك الأسئلة: $projectTitle")
        sb.appendLine()
        sb.appendLine("إجمالي الأسئلة: **${questions.size}** سؤالاً (كاملة بدون اختصار)")
        sb.appendLine()

        val groupedByTopic = questions.groupBy { it.topic.ifBlank { "موضوعات عامة" } }
        var globalIndex = 1

        groupedByTopic.forEach { (topic, topicQuestions) ->
            sb.appendLine("---")
            sb.appendLine("## الباب / الموضوع: $topic (${topicQuestions.size} سؤال)")
            sb.appendLine()
            val byCategory = topicQuestions.groupBy { QuestionCategory.fromCode(it.category) }
            byCategory.forEach { (category, catQuestions) ->
                sb.appendLine("### ${category.labelAr} (${catQuestions.size})")
                sb.appendLine()
                catQuestions.forEach { q ->
                    val diff = DifficultyLevel.fromCode(q.difficulty).labelAr
                    sb.appendLine("**س$globalIndex [$diff] (${q.sourceFileName} - ${q.pageRange}):**")
                    sb.appendLine(q.questionText)
                    val options = ArabicTextUtils.decodeOptions(q.optionsJson)
                    if (options.isNotEmpty()) {
                        val letters = listOf("أ", "ب", "ج", "د", "هـ", "و")
                        options.forEachIndexed { idx, opt ->
                            val prefix = letters.getOrNull(idx) ?: "${idx + 1}"
                            sb.appendLine("- $prefix) $opt")
                        }
                    }
                    sb.appendLine("> **الإجابة النموذجية:** ${q.correctAnswer}")
                    if (q.explanation.isNotBlank()) {
                        sb.appendLine("> **الشرح والتعليل:** ${q.explanation}")
                    }
                    sb.appendLine()
                    globalIndex++
                }
            }
        }
        return sb.toString()
    }

    fun toJson(projectTitle: String, questions: List<QuestionEntity>): String {
        val root = JSONObject()
        root.put("title", projectTitle)
        root.put("totalQuestions", questions.size)
        val arr = JSONArray()
        questions.forEach { q ->
            val obj = JSONObject()
            obj.put("topic", q.topic)
            obj.put("category", q.category)
            obj.put("difficulty", q.difficulty)
            obj.put("question", q.questionText)
            obj.put("options", JSONArray(ArabicTextUtils.decodeOptions(q.optionsJson)))
            obj.put("answer", q.correctAnswer)
            obj.put("explanation", q.explanation)
            obj.put("sourceFile", q.sourceFileName)
            obj.put("pageRange", q.pageRange)
            arr.put(obj)
        }
        root.put("questions", arr)
        return root.toString(2)
    }

    fun formatSingleQuestionForShare(q: QuestionEntity): String {
        val sb = StringBuilder()
        val cat = QuestionCategory.fromCode(q.category).labelAr
        sb.appendLine("[$cat - ${q.topic}]")
        sb.appendLine(q.questionText)
        val options = ArabicTextUtils.decodeOptions(q.optionsJson)
        if (options.isNotEmpty()) {
            val letters = listOf("أ", "ب", "ج", "د", "هـ", "و")
            options.forEachIndexed { idx, opt ->
                val prefix = letters.getOrNull(idx) ?: "${idx + 1}"
                sb.appendLine("$prefix) $opt")
            }
        }
        sb.appendLine("\nالإجابة: ${q.correctAnswer}")
        if (q.explanation.isNotBlank()) {
            sb.appendLine("الشرح: ${q.explanation}")
        }
        sb.appendLine("\nالمصدر: ${q.sourceFileName} (${q.pageRange})")
        return sb.toString()
    }
}
