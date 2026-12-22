package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.DifficultyLevel
import com.example.data.DocumentChunkEntity
import com.example.data.QuestionCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudyAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ExtractedQuestionDto(
    val topic: String,
    val category: String,
    val difficulty: String,
    val questionText: String,
    val options: List<String>,
    val correctAnswer: String,
    val explanation: String
)

data class ExtractedChunkResult(
    val detectedTopic: String,
    val summaryNote: String,
    val questions: List<ExtractedQuestionDto>
)

class StudyAiEngine {

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "detectedTopic" to Schema.string(
                description = "اسم الباب أو الفصل أو الموضوع الرئيسي لهذا الجزء باللغة العربية"
            ),
            "summaryNote" to Schema.string(
                description = "ملخص كثيف وغني بالمفاهيم والكلمات المفتاحية لتمكين البحث في هذا الجزء لاحقاً"
            ),
            "questions" to Schema.array(
                description = "قائمة شاملة وكاملة بجميع الأسئلة المستخرجة والمولدة من هذا الجزء بدون أي اختصار",
                items = Schema.obj(
                    properties = mapOf(
                        "topic" to Schema.string(description = "اسم الدرس أو القسم الفرعي"),
                        "category" to Schema.enumeration(
                            values = QuestionCategory.entries.map { it.code },
                            description = "تصنيف السؤال"
                        ),
                        "difficulty" to Schema.enumeration(
                            values = DifficultyLevel.entries.map { it.code },
                            description = "مستوى الصعوبة"
                        ),
                        "questionText" to Schema.string(description = "نص السؤال الكامل الواضح"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "4 خيارات لأسئلة اختيار من متعدد فقط، أو قائمة فارغة لغيرها"
                        ),
                        "correctAnswer" to Schema.string(description = "الإجابة النموذجية الكاملة والدقيقة"),
                        "explanation" to Schema.string(description = "الشرح أو التعليل أو الإشارة إلى النقطة في المحتوى")
                    ),
                    optionalProperties = listOf("options", "explanation")
                )
            )
        )
    )

    private val extractionSystemInstruction = content {
        text(
            """
            أنت خبير أكاديمي متخصص في استخراج وصياغة بنوك الأسئلة الشاملة من الملفات الدراسية دون أي اختصار.
            قواعدك الصارمة:
            1. التزم كلياً بالمحتوى المرفق في هذا الجزء فقط، ولا تخترع معلومات خارجية.
            2. استخرج كل سؤال موجود أصلاً في الصفحة/النص بالكامل كما هو مع إجابته النموذجية.
            3. بالإضافة إلى ذلك، حوّل كل حقيقة، تعريف، تعليل، مقارنة، علاقة سبب ونتيجة، قانون، رقم، تاريخ، ومسألة في هذا الجزء إلى سؤال واضح ومصنّف بدون اختصار أو دمج مخلّ.
            4. صنف كل سؤال بدقة ضمن الفئات المطلوبة فقط، واكتب اسم الباب/الموضوع بوضوح لتسهيل التقسيم.
            5. إذا كانت لغة الملف إنجليزية أو لغة أخرى، احتفظ بالمصطلح العلمي الدقيق مع صياغة السؤال والإجابة بلغة واضحة مطابقة لطبيعة المادة الدراسية أو بالعربية عند الحاجة.
            6. أرجع جميع الحقول المطلوبة بدقة بصيغة JSON المطابقة للمخطط فقط.
            """.trimIndent()
        )
    }

    private fun extractionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = extractionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = extractionConfig(ThinkingLevel.LOW),
            systemInstruction = extractionSystemInstruction
        )
    }

    private val fallbackExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = extractionConfig(ThinkingLevel.MINIMAL),
            systemInstruction = extractionSystemInstruction
        )
    }

    private val chatSystemInstruction = content {
        text(
            """
            أنت مساعد دراسي ذكي وموسوعي لتطبيق «بنك الأسئلة».
            مهمتك الإجابة عن أي سؤال يطلبه الطالب من ملفاته الدراسية بشكل شامل ودقيق ومصنّف دون اختصار مخل.
            - استند إلى المقتطفات والفهارس والأسئلة المرفقة من ملفات الطالب واذكر اسم الملف وأرقام الصفحات عند الاستشهاد.
            - إذا طلب الطالب كل الأسئلة حول موضوع معين أو بنوع معين، قدمها مرتبة ومصنفة بالكامل بإجاباتها النموذجية.
            - إذا لم تكن المعلومة موجودة في المقتطفات المرفقة، وضّح ذلك بأمانة وأرشد الطالب لاسم الباب أو الصفحة الأقرب إن وجدت.
            """.trimIndent()
        )
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = chatSystemInstruction
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = chatSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun extractAllQuestionsFromChunk(
        chunk: DocumentChunkEntity,
        bitmaps: List<Bitmap>,
        selectedCategories: List<QuestionCategory>,
        customInstruction: String,
        pageRangeLabel: String
    ): ExtractedChunkResult {
        val allowedCategories = if (selectedCategories.isEmpty()) {
            QuestionCategory.entries
        } else {
            selectedCategories
        }
        val categoriesDescription = allowedCategories.joinToString("، ") { "${it.labelAr} (${it.code})" }
        val instructionLine = if (customInstruction.isNotBlank()) {
            "توجيه إضافي من الطالب: $customInstruction"
        } else {
            "استخرج كل الأسئلة الممكنة والأسئلة الواردة في المحتوى بالكامل بدون أي اختصار."
        }

        val prompt = content {
            bitmaps.forEach { bmp ->
                image(bmp)
            }
            if (chunk.textContent.isNotBlank()) {
                text("النص الدراسي لهذا الجزء:\n---\n${chunk.textContent}\n---\n")
            }
            text(
                """
                الملف المصدر: ${chunk.fileName} ($pageRangeLabel)
                الفئات المطلوبة: $categoriesDescription
                $instructionLine

                قم بتحليل كل سطر وكل نقطة وكل جدول وكل صورة في هذا الجزء تحليلاً كاملاً، واستخرج جميع الأسئلة الموجودة أو المشتقة منه دون أي اختصار (أقصى تغطية ممكنة ضمن المخطط).
                احرص أن تكون الخيارات (options) 4 خيارات منطقية لأسئلة MCQ، وفارغة لباقي الأنواع.
                اكتب detectedTopic لاسم الباب أو الفصل الواضح، و summaryNote كملخص دقيق للكلمات والمفاهيم الموجودة.
                """.trimIndent()
            )
        }

        val rawJson = runWithFallback(
            primary = primaryExtractionModel,
            fallback = fallbackExtractionModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunkResponse ->
                val delta = chunkResponse.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            error("أعاد النموذج استجابة فارغة لهذا الجزء ($pageRangeLabel).")
        }

        return parseExtractionJson(rawJson, defaultTopic = chunk.fileName.substringBeforeLast('.'))
    }

    private fun parseExtractionJson(rawJson: String, defaultTopic: String): ExtractedChunkResult {
        val root = JSONObject(rawJson)
        val detectedTopic = root.optString("detectedTopic").trim().ifBlank { defaultTopic }
        val summaryNote = root.optString("summaryNote").trim()
        val questionsArray = root.optJSONArray("questions") ?: return ExtractedChunkResult(
            detectedTopic = detectedTopic,
            summaryNote = summaryNote,
            questions = emptyList()
        )

        val parsed = buildList(questionsArray.length()) {
            for (i in 0 until questionsArray.length()) {
                val obj = questionsArray.optJSONObject(i) ?: continue
                val questionText = obj.optString("questionText").trim()
                val correctAnswer = obj.optString("correctAnswer").trim()
                if (questionText.isBlank() || correctAnswer.isBlank()) continue

                val category = QuestionCategory.fromCode(obj.optString("category")).code
                val difficulty = DifficultyLevel.fromCode(obj.optString("difficulty")).code
                val topic = obj.optString("topic").trim().ifBlank { detectedTopic }
                val explanation = obj.optString("explanation").trim()
                val optionsArr = obj.optJSONArray("options")
                val options = buildList {
                    if (optionsArr != null) {
                        for (j in 0 until optionsArr.length()) {
                            val opt = optionsArr.optString(j).trim()
                            if (opt.isNotEmpty()) add(opt)
                        }
                    }
                }
                add(
                    ExtractedQuestionDto(
                        topic = topic,
                        category = category,
                        difficulty = difficulty,
                        questionText = questionText,
                        options = if (category == QuestionCategory.MCQ.code) options else emptyList(),
                        correctAnswer = correctAnswer,
                        explanation = explanation
                    )
                )
            }
        }

        return ExtractedChunkResult(
            detectedTopic = detectedTopic,
            summaryNote = summaryNote,
            questions = parsed
        )
    }

    suspend fun streamAnswerAboutFiles(
        userQuery: String,
        projectTitle: String,
        contextSnippet: String,
        historyPairs: List<Pair<Boolean, String>>,
        onDelta: (String) -> Unit
    ): String {
        val historyContent = historyPairs.takeLast(8).map { (isUser, text) ->
            content(role = if (isUser) "user" else "model") {
                text(text)
            }
        }

        val fullPrompt = buildString {
            appendLine("اسم المادة / المكتبة: $projectTitle")
            appendLine()
            if (contextSnippet.isNotBlank()) {
                appendLine("مقتطفات وفهارس وأسئلة مطابقة من ملفات الطالب:")
                appendLine(contextSnippet)
                appendLine()
            } else {
                appendLine("ملاحظة: لم يتم استخراج فهارس كافية بعد، أوضح ذلك للطالب أو أجب بناءً على طلبه.")
                appendLine()
            }
            appendLine("طلب الطالب:")
            appendLine(userQuery)
        }

        return runWithFallback(
            primary = primaryChatModel,
            fallback = fallbackChatModel
        ) { model ->
            val chat = model.startChat(history = historyContent)
            val accumulated = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }
}
