package com.example.data

enum class QuestionCategory(val code: String, val labelAr: String, val shortLabelAr: String) {
    MCQ("MCQ", "اختيار من متعدد", "اختياري"),
    TRUE_FALSE("TRUE_FALSE", "صح أم خطأ", "صح/خطأ"),
    ESSAY("ESSAY", "مقالي وتعليل", "مقالي"),
    DEFINITION("DEFINITION", "تعريفات ومصطلحات", "تعريفات"),
    FILL_BLANK("FILL_BLANK", "أكمل الفراغ", "أكمل"),
    COMPARISON("COMPARISON", "مقارنات وفروق", "مقارنة"),
    PROBLEM("PROBLEM", "مسائل وتطبيقات", "مسائل");

    companion object {
        fun fromCode(code: String): QuestionCategory {
            val normalized = code.trim().uppercase()
            return entries.firstOrNull { it.code == normalized } ?: ESSAY
        }
    }
}

enum class DifficultyLevel(val code: String, val labelAr: String) {
    EASY("EASY", "سهل"),
    MEDIUM("MEDIUM", "متوسط"),
    HARD("HARD", "صعب");

    companion object {
        fun fromCode(code: String): DifficultyLevel {
            val normalized = code.trim().uppercase()
            return entries.firstOrNull { it.code == normalized } ?: MEDIUM
        }
    }
}

enum class MasteryState(val code: String, val labelAr: String) {
    NEW("NEW", "جديد"),
    REVIEW("REVIEW", "للمراجعة"),
    MASTERED("MASTERED", "متقن");

    companion object {
        fun fromCode(code: String): MasteryState {
            return entries.firstOrNull { it.code == code.trim().uppercase() } ?: NEW
        }
    }
}

enum class ChunkStatus(val code: String) {
    PENDING("PENDING"),
    PROCESSING("PROCESSING"),
    DONE("DONE"),
    FAILED("FAILED")
}

enum class StudyFileType(val code: String, val labelAr: String) {
    PDF("PDF", "ملف PDF"),
    TEXT("TEXT", "ملف نصي"),
    IMAGE("IMAGE", "صورة"),
    PASTED("PASTED", "نص ملصوق")
}

enum class ExtractionGranularity(val pagesPerChunk: Int, val labelAr: String, val descAr: String) {
    ULTRA_DEEP(1, "أقصى عمق (صفحة بصفحة)", "يستخرج كل سؤال وحقيقة ومصطلح من كل صفحة منفردة دون أي اختصار."),
    BALANCED(2, "شامل ومتوازن (صفحتان)", "سرعة ممتازة مع استخراج كامل ومصنف لكل صفحة."),
    FAST_BATCH(4, "سريع للملفات الضخمة (4 صفحات)", "مناسب للكتب الكبيرة جداً مع تغطية كل الأفكار الرئيسية والفرعية.")
}

data class TopicStat(
    val topic: String,
    val count: Int
)

data class CategoryStat(
    val category: String,
    val count: Int
)

data class QuestionFilter(
    val projectId: Long? = null,
    val topic: String? = null,
    val category: String? = null,
    val difficulty: String? = null,
    val masteryState: String? = null,
    val bookmarkedOnly: Boolean = false,
    val searchQuery: String = ""
)

data class ExtractionState(
    val isRunning: Boolean = false,
    val activeProjectId: Long? = null,
    val activeFileName: String = "",
    val currentChunkLabel: String = "",
    val completedChunks: Int = 0,
    val totalChunks: Int = 0,
    val failedChunks: Int = 0,
    val extractedThisRun: Int = 0,
    val lastTopicFound: String = "",
    val errorMessage: String? = null,
    val statusBanner: String? = null
)

data class GlobalStats(
    val projectCount: Int = 0,
    val fileCount: Int = 0,
    val totalQuestions: Int = 0,
    val totalChunks: Int = 0,
    val completedChunks: Int = 0
)
