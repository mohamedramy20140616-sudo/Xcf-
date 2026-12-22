package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StudyAiEngine
import com.example.data.ArabicTextUtils
import com.example.data.CategoryStat
import com.example.data.ChatMessageEntity
import com.example.data.ChunkStatus
import com.example.data.ExtractionGranularity
import com.example.data.ExtractionState
import com.example.data.GlobalStats
import com.example.data.MasteryState
import com.example.data.ProjectCardData
import com.example.data.QuestionCategory
import com.example.data.QuestionEntity
import com.example.data.QuestionFilter
import com.example.data.StudyDatabase
import com.example.data.StudyExporter
import com.example.data.StudyFileEntity
import com.example.data.StudyProjectEntity
import com.example.data.StudyRepository
import com.example.data.TopicStat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"

enum class AppTab(val labelAr: String) {
    LIBRARY("المكتبة"),
    QUESTIONS("الأسئلة"),
    ASK("اسأل ملفاتك"),
    QUIZ("الاختبار")
}

data class QuizSessionState(
    val active: Boolean = false,
    val title: String = "",
    val questions: List<QuestionEntity> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOption: String? = null,
    val isAnswerRevealed: Boolean = false,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val isFinished: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = StudyRepository(
        context = application.applicationContext,
        dao = StudyDatabase.getInstance(application.applicationContext).studyDao()
    )

    private val aiEngine by lazy { StudyAiEngine() }

    private var extractionJob: Job? = null
    private var chatJob: Job? = null

    private val _selectedTab = MutableStateFlow(AppTab.LIBRARY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _openProjectId = MutableStateFlow<Long?>(null)
    val openProjectId: StateFlow<Long?> = _openProjectId.asStateFlow()

    private val _selectedAskProjectId = MutableStateFlow<Long?>(null)
    val selectedAskProjectId: StateFlow<Long?> = _selectedAskProjectId.asStateFlow()

    private val _questionFilter = MutableStateFlow(QuestionFilter())
    val questionFilter: StateFlow<QuestionFilter> = _questionFilter.asStateFlow()

    private val _extractionState = MutableStateFlow(ExtractionState())
    val extractionState: StateFlow<ExtractionState> = _extractionState.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _userBannerMessage = MutableStateFlow<String?>(null)
    val userBannerMessage: StateFlow<String?> = _userBannerMessage.asStateFlow()

    private val _userErrorMessage = MutableStateFlow<String?>(null)
    val userErrorMessage: StateFlow<String?> = _userErrorMessage.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _streamingAnswer = MutableStateFlow("")
    val streamingAnswer: StateFlow<String> = _streamingAnswer.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _quizState = MutableStateFlow(QuizSessionState())
    val quizState: StateFlow<QuizSessionState> = _quizState.asStateFlow()

    // Observed DB streams
    val projectCards: StateFlow<List<ProjectCardData>> = repository.observeProjectCards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val globalStats: StateFlow<GlobalStats> = repository.observeGlobalStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GlobalStats())

    val openProject: StateFlow<StudyProjectEntity?> = _openProjectId
        .flatMapLatest { id -> if (id != null) repository.observeProject(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val openProjectFiles: StateFlow<List<StudyFileEntity>> = _openProjectId
        .flatMapLatest { id -> if (id != null) repository.observeFilesForProject(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openProjectTopicStats: StateFlow<List<TopicStat>> = _openProjectId
        .flatMapLatest { id -> if (id != null) repository.observeTopicStats(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openProjectCategoryStats: StateFlow<List<CategoryStat>> = _openProjectId
        .flatMapLatest { id -> if (id != null) repository.observeCategoryStats(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openProjectChunksCount: StateFlow<Triple<Int, Int, Int>> = _openProjectId
        .flatMapLatest { id ->
            if (id != null) {
                combine(
                    repository.observeChunksForProject(id),
                    _extractionState
                ) { chunks, _ ->
                    val total = chunks.size
                    val done = chunks.count { it.status == ChunkStatus.DONE.code }
                    val failed = chunks.count { it.status == ChunkStatus.FAILED.code }
                    Triple(total, done, failed)
                }
            } else {
                flowOf(Triple(0, 0, 0))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Triple(0, 0, 0))

    val allQuestions: StateFlow<List<QuestionEntity>> = repository.observeAllQuestions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredQuestions: StateFlow<List<QuestionEntity>> = combine(
        allQuestions,
        _questionFilter
    ) { questions, filter ->
        val normQuery = ArabicTextUtils.normalize(filter.searchQuery)
        questions.filter { q ->
            val matchProject = filter.projectId == null || q.projectId == filter.projectId
            val matchTopic = filter.topic.isNullOrBlank() || q.topic == filter.topic
            val matchCategory = filter.category.isNullOrBlank() || q.category == filter.category
            val matchDifficulty = filter.difficulty.isNullOrBlank() || q.difficulty == filter.difficulty
            val matchMastery = filter.masteryState.isNullOrBlank() || q.masteryState == filter.masteryState
            val matchBookmark = !filter.bookmarkedOnly || q.isBookmarked
            val matchQuery = if (normQuery.isBlank()) {
                true
            } else {
                ArabicTextUtils.normalize(
                    "${q.questionText} ${q.correctAnswer} ${q.explanation} ${q.topic} ${q.sourceFileName}"
                ).contains(normQuery)
            }
            matchProject && matchTopic && matchCategory && matchDifficulty && matchMastery && matchBookmark && matchQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableTopicsForFilter: StateFlow<List<String>> = combine(
        allQuestions,
        _questionFilter
    ) { questions, filter ->
        questions
            .filter { filter.projectId == null || it.projectId == filter.projectId }
            .map { it.topic.ifBlank { "موضوعات عامة" } }
            .distinct()
            .sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeAskMessages: StateFlow<List<ChatMessageEntity>> = combine(
        _selectedAskProjectId,
        projectCards
    ) { selected, cards ->
        selected ?: cards.firstOrNull()?.id
    }.flatMapLatest { id ->
        if (id != null) repository.observeChatMessages(id) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Navigation helpers
    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab != AppTab.LIBRARY) {
            _openProjectId.value = null
        }
    }

    fun openProject(projectId: Long) {
        _openProjectId.value = projectId
        _selectedAskProjectId.value = projectId
        _selectedTab.value = AppTab.LIBRARY
    }

    fun closeProjectDetail() {
        _openProjectId.value = null
    }

    fun jumpToQuestions(
        projectId: Long? = null,
        topic: String? = null,
        category: String? = null
    ) {
        _questionFilter.value = QuestionFilter(
            projectId = projectId,
            topic = topic,
            category = category
        )
        _openProjectId.value = null
        _selectedTab.value = AppTab.QUESTIONS
    }

    fun jumpToAskProject(projectId: Long) {
        _selectedAskProjectId.value = projectId
        _openProjectId.value = null
        _selectedTab.value = AppTab.ASK
    }

    fun selectAskProject(projectId: Long) {
        _selectedAskProjectId.value = projectId
        _chatError.value = null
    }

    fun updateFilter(transform: (QuestionFilter) -> QuestionFilter) {
        _questionFilter.update(transform)
    }

    fun clearFilters() {
        _questionFilter.value = QuestionFilter()
    }

    fun dismissBanner() {
        _userBannerMessage.value = null
    }

    fun dismissError() {
        _userErrorMessage.value = null
    }

    // Project creation & management
    fun createProject(title: String, subject: String, onCreated: (Long) -> Unit = {}) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _userErrorMessage.value = "يرجى إدخال اسم المادة أو المكتبة."
            return
        }
        viewModelScope.launch {
            try {
                val id = repository.createProject(cleanTitle, subject)
                _openProjectId.value = id
                _selectedAskProjectId.value = id
                _userBannerMessage.value = "تم إنشاء «$cleanTitle». أضف ملفاتك الآن لبدء الاستخراج."
                onCreated(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create project", e)
                _userErrorMessage.value = e.localizedMessage ?: "تعذّر إنشاء المادة."
            }
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            try {
                if (_extractionState.value.activeProjectId == projectId) {
                    pauseExtraction()
                }
                repository.deleteProject(projectId)
                if (_openProjectId.value == projectId) {
                    _openProjectId.value = null
                }
                if (_selectedAskProjectId.value == projectId) {
                    _selectedAskProjectId.value = null
                }
                if (_questionFilter.value.projectId == projectId) {
                    _questionFilter.update { it.copy(projectId = null, topic = null) }
                }
                _userBannerMessage.value = "تم حذف المادة وجميع أسئلتها."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete project", e)
                _userErrorMessage.value = e.localizedMessage ?: "تعذّر حذف المادة."
            }
        }
    }

    fun saveProjectConfig(
        projectId: Long,
        customInstruction: String,
        categories: List<QuestionCategory>
    ) {
        viewModelScope.launch {
            try {
                repository.updateProjectConfig(projectId, customInstruction, categories)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save config", e)
            }
        }
    }

    // Multi-file & text import (zero-permission SAF)
    fun importFilesIntoProject(
        projectId: Long,
        uris: List<Uri>,
        granularity: ExtractionGranularity,
        autoStart: Boolean = false
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            _userErrorMessage.value = null
            try {
                val addedChunks = repository.importFiles(projectId, uris, granularity)
                _userBannerMessage.value =
                    "تم تجهيز ${uris.size} ملف وتقسيمها إلى $addedChunks جزء للمعالجة الكاملة بدون اختصار."
                if (autoStart && !_extractionState.value.isRunning) {
                    startOrResumeExtraction(projectId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                _userErrorMessage.value = e.localizedMessage ?: "تعذّر استيراد أحد الملفات."
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun importFilesQuickCreate(
        uris: List<Uri>,
        granularity: ExtractionGranularity = ExtractionGranularity.BALANCED
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            _userErrorMessage.value = null
            try {
                val count = projectCards.value.size + 1
                val projectId = repository.createProject("مكتبة دراسية $count", "ملفات مرفوعة")
                _openProjectId.value = projectId
                _selectedAskProjectId.value = projectId
                val addedChunks = repository.importFiles(projectId, uris, granularity)
                _userBannerMessage.value =
                    "تم إنشاء المكتبة وتقسيم ${uris.size} ملف إلى $addedChunks جزء جاهز للاستخراج الشامل."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quick import failed", e)
                _userErrorMessage.value = e.localizedMessage ?: "تعذّر استيراد الملفات."
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun importPastedText(projectId: Long, title: String, text: String) {
        if (text.isBlank()) {
            _userErrorMessage.value = "يرجى لصق النص الدراسي أولاً."
            return
        }
        viewModelScope.launch {
            _isImporting.value = true
            _userErrorMessage.value = null
            try {
                val addedChunks = repository.importPastedText(projectId, title, text)
                _userBannerMessage.value = "تم إضافة النص وتقسيمه إلى $addedChunks جزء جاهز للاستخراج."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Paste import failed", e)
                _userErrorMessage.value = e.localizedMessage ?: "تعذّر حفظ النص."
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun deleteFile(fileId: Long) {
        viewModelScope.launch {
            try {
                repository.deleteFile(fileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete file", e)
                _userErrorMessage.value = e.localizedMessage ?: "تعذّر حذف الملف."
            }
        }
    }

    // Exhaustive Resumable Chunk Extraction Engine
    fun startOrResumeExtraction(
        projectId: Long,
        customInstructionOverride: String? = null,
        categoriesOverride: List<QuestionCategory>? = null,
        reprocessAll: Boolean = false
    ) {
        if (_extractionState.value.isRunning) {
            if (_extractionState.value.activeProjectId == projectId) return
            pauseExtraction()
        }

        extractionJob = viewModelScope.launch {
            try {
                val project = repository.getProjectById(projectId)
                    ?: run {
                        _userErrorMessage.value = "لم يتم العثور على المادة."
                        return@launch
                    }

                val selectedCategories = categoriesOverride ?: project.selectedCategoriesCsv
                    .split(",")
                    .filter { it.isNotBlank() }
                    .map { QuestionCategory.fromCode(it) }
                val instruction = customInstructionOverride ?: project.customInstruction
                repository.updateProjectConfig(projectId, instruction, selectedCategories)

                if (reprocessAll) {
                    repository.resetAllChunksForReextract(projectId)
                } else {
                    repository.resetFailedChunks(projectId)
                }

                val pendingChunks = repository.getPendingChunks(projectId)
                val totalChunks = repository.countChunks(projectId)
                var doneChunks = repository.countDoneChunks(projectId)
                var failedChunks = repository.countFailedChunks(projectId)

                if (totalChunks == 0) {
                    _userErrorMessage.value = "أضف ملفاً أو نصاً دراسياً أولاً قبل بدء الاستخراج."
                    return@launch
                }

                if (pendingChunks.isEmpty()) {
                    _extractionState.value = ExtractionState(
                        isRunning = false,
                        activeProjectId = projectId,
                        completedChunks = doneChunks,
                        totalChunks = totalChunks,
                        failedChunks = failedChunks,
                        statusBanner = "تم استخراج جميع الأجزاء بالكامل ($doneChunks / $totalChunks) دون اختصار."
                    )
                    return@launch
                }

                var extractedTotal = 0
                _extractionState.value = ExtractionState(
                    isRunning = true,
                    activeProjectId = projectId,
                    completedChunks = doneChunks,
                    totalChunks = totalChunks,
                    failedChunks = failedChunks,
                    extractedThisRun = 0,
                    statusBanner = "جاري المسح الشامل واستخراج كل الأسئلة دون اختصار..."
                )

                for (chunk in pendingChunks) {
                    val pageRangeLabel = ArabicTextUtils.formatPageRange(
                        chunk.pageStart,
                        chunk.pageEnd,
                        chunk.fileType
                    )
                    _extractionState.update {
                        it.copy(
                            activeFileName = chunk.fileName,
                            currentChunkLabel = pageRangeLabel,
                            errorMessage = null
                        )
                    }
                    repository.updateChunkStatus(chunk.id, ChunkStatus.PROCESSING)

                    val bitmaps = try {
                        repository.importer.renderChunkBitmaps(chunk)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed rendering chunk ${chunk.id}", e)
                        repository.updateChunkStatus(
                            chunk.id,
                            ChunkStatus.FAILED,
                            e.localizedMessage ?: "تعذّر قراءة الصفحة"
                        )
                        failedChunks++
                        _extractionState.update {
                            it.copy(
                                failedChunks = failedChunks,
                                errorMessage = "تعذّر فتح ${chunk.fileName} ($pageRangeLabel): ${e.localizedMessage}"
                            )
                        }
                        continue
                    }

                    try {
                        val result = aiEngine.extractAllQuestionsFromChunk(
                            chunk = chunk,
                            bitmaps = bitmaps,
                            selectedCategories = selectedCategories,
                            customInstruction = instruction,
                            pageRangeLabel = pageRangeLabel
                        )

                        val entities = result.questions.map { dto ->
                            QuestionEntity(
                                projectId = projectId,
                                fileId = chunk.fileId,
                                chunkId = chunk.id,
                                sourceFileName = chunk.fileName,
                                pageRange = pageRangeLabel,
                                topic = dto.topic,
                                category = dto.category,
                                difficulty = dto.difficulty,
                                questionText = dto.questionText,
                                optionsJson = ArabicTextUtils.encodeOptions(dto.options),
                                correctAnswer = dto.correctAnswer,
                                explanation = dto.explanation,
                                normalizedHash = ArabicTextUtils.hashQuestion(dto.questionText)
                            )
                        }

                        val insertedCount = repository.insertQuestions(entities)
                        extractedTotal += insertedCount
                        doneChunks++
                        repository.markChunkDone(
                            chunkId = chunk.id,
                            topic = result.detectedTopic,
                            summaryNote = result.summaryNote,
                            extractedCount = insertedCount
                        )

                        _extractionState.update {
                            it.copy(
                                completedChunks = doneChunks,
                                extractedThisRun = extractedTotal,
                                lastTopicFound = result.detectedTopic
                            )
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.e(TAG, "Chunk ${chunk.id} timed out", e)
                        val msg = "انتهت مهلة الاتصال أثناء تحليل $pageRangeLabel. يمكنك استكمال الاستخراج."
                        repository.updateChunkStatus(chunk.id, ChunkStatus.FAILED, msg)
                        failedChunks++
                        _extractionState.update {
                            it.copy(failedChunks = failedChunks, errorMessage = msg)
                        }
                    } catch (e: CancellationException) {
                        repository.updateChunkStatus(chunk.id, ChunkStatus.PENDING)
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Chunk ${chunk.id} AI extraction failed", e)
                        val msg = e.localizedMessage ?: "فشل الاتصال بالذكاء الاصطناعي."
                        repository.updateChunkStatus(chunk.id, ChunkStatus.FAILED, msg)
                        failedChunks++
                        _extractionState.update {
                            it.copy(
                                failedChunks = failedChunks,
                                errorMessage = msg
                            )
                        }
                        // Stop immediately on non-transient configuration/AppCheck/auth errors
                        val lower = msg.lowercase()
                        if ("403" in lower || "app check" in lower || "400" in lower || "401" in lower) {
                            break
                        }
                    } finally {
                        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    }
                }

                val finalDone = repository.countDoneChunks(projectId)
                val finalFailed = repository.countFailedChunks(projectId)
                _extractionState.update {
                    it.copy(
                        isRunning = false,
                        completedChunks = finalDone,
                        failedChunks = finalFailed,
                        statusBanner = if (finalFailed == 0) {
                            "اكتمل الاستخراج الشامل بنجاح! تمت إضافة $extractedTotal سؤالاً جديداً."
                        } else {
                            "تم استخراج $extractedTotal سؤالاً جديداً. تعذّر معالجة $finalFailed جزء ويمكنك إعادة المحاولة."
                        }
                    )
                }
            } catch (e: CancellationException) {
                _extractionState.update {
                    it.copy(
                        isRunning = false,
                        statusBanner = "تم إيقاف الاستخراج مؤقتاً. اضغط «استكمال الاستخراج» للمتابعة من حيث توقفت."
                    )
                }
                throw e
            }
        }
    }

    fun pauseExtraction() {
        extractionJob?.cancel()
        extractionJob = null
    }

    // Question interactions
    fun toggleBookmark(question: QuestionEntity) {
        viewModelScope.launch {
            repository.setBookmarked(question.id, !question.isBookmarked)
        }
    }

    fun cycleMastery(question: QuestionEntity) {
        val next = when (MasteryState.fromCode(question.masteryState)) {
            MasteryState.NEW -> MasteryState.REVIEW
            MasteryState.REVIEW -> MasteryState.MASTERED
            MasteryState.MASTERED -> MasteryState.NEW
        }
        viewModelScope.launch {
            repository.setMastery(question.id, next)
        }
    }

    fun setMastery(questionId: Long, mastery: MasteryState) {
        viewModelScope.launch {
            repository.setMastery(questionId, mastery)
        }
    }

    fun deleteQuestion(questionId: Long) {
        viewModelScope.launch {
            repository.deleteQuestion(questionId)
        }
    }

    // Export helpers
    fun buildExportMarkdown(title: String, questions: List<QuestionEntity>): String {
        return StudyExporter.toMarkdown(title, questions)
    }

    fun buildExportJson(title: String, questions: List<QuestionEntity>): String {
        return StudyExporter.toJson(title, questions)
    }

    // Ask Your Files (RAG Streaming Chat)
    fun sendAskMessage(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty() || _isChatStreaming.value) return

        val targetProjectId = _selectedAskProjectId.value ?: projectCards.value.firstOrNull()?.id
        if (targetProjectId == null) {
            _chatError.value = "أنشئ مادة وارفع ملفاً دراسياً أولاً حتى أتمكن من الإجابة عنه."
            return
        }

        _selectedAskProjectId.value = targetProjectId
        _chatError.value = null
        _isChatStreaming.value = true
        _streamingAnswer.value = ""

        chatJob = viewModelScope.launch {
            try {
                val project = repository.getProjectById(targetProjectId)
                val projectTitle = project?.title ?: "مكتبتي الدراسية"
                val existingMessages = activeAskMessages.value
                val historyPairs = existingMessages.takeLast(8).map { it.isUser to it.text }

                repository.addChatMessage(targetProjectId, isUser = true, text = query)

                // Gather relevant indexed chunks + matching extracted questions locally (works at huge scale!)
                val allChunks = repository.getAllChunksForProject(targetProjectId)
                val rankedChunks = ArabicTextUtils.rankRelevantChunks(query, allChunks, maxResults = 8)
                val projectQuestions = repository.getQuestionsForProjectSync(targetProjectId)
                val normQuery = ArabicTextUtils.normalize(query)
                val matchingQuestions = projectQuestions
                    .filter { q ->
                        if (normQuery.isBlank()) true
                        else {
                            val hay = ArabicTextUtils.normalize("${q.topic} ${q.questionText} ${q.correctAnswer}")
                            normQuery.split(" ").any { token -> token.length >= 2 && hay.contains(token) }
                        }
                    }
                    .take(18)

                val citationsSet = linkedSetOf<String>()
                val snippetBuilder = StringBuilder()

                rankedChunks.forEach { chunk ->
                    val ref = "${chunk.fileName} (${ArabicTextUtils.formatPageRange(chunk.pageStart, chunk.pageEnd, chunk.fileType)})"
                    citationsSet.add(ref)
                    snippetBuilder.appendLine("### المصدر: $ref — الموضوع: ${chunk.detectedTopic.ifBlank { "غير محدد" }}")
                    if (chunk.summaryNote.isNotBlank()) {
                        snippetBuilder.appendLine("الملخص المفهرس: ${chunk.summaryNote}")
                    }
                    if (chunk.textContent.isNotBlank()) {
                        snippetBuilder.appendLine("مقتطف النص: ${chunk.textContent.take(1600)}")
                    }
                    snippetBuilder.appendLine()
                }

                if (matchingQuestions.isNotEmpty()) {
                    snippetBuilder.appendLine("### أسئلة مستخرجة مسبقاً ذات صلة:")
                    matchingQuestions.forEachIndexed { idx, q ->
                        snippetBuilder.appendLine(
                            "${idx + 1}. [${QuestionCategory.fromCode(q.category).labelAr} | ${q.topic} | ${q.pageRange}] " +
                                "س: ${q.questionText} — ج: ${q.correctAnswer}"
                        )
                    }
                }

                val finalReply = aiEngine.streamAnswerAboutFiles(
                    userQuery = query,
                    projectTitle = projectTitle,
                    contextSnippet = snippetBuilder.toString(),
                    historyPairs = historyPairs,
                    onDelta = { partial ->
                        _streamingAnswer.value = partial
                    }
                )

                if (finalReply.isNotBlank()) {
                    repository.addChatMessage(
                        projectId = targetProjectId,
                        isUser = false,
                        text = finalReply,
                        citations = citationsSet.take(4).joinToString(" • ")
                    )
                } else {
                    _chatError.value = "أعاد النموذج إجابة فارغة. حاول إعادة صياغة سؤالك."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                _chatError.value = "انتهت مهلة الاستجابة. يرجى المحاولة مرة أخرى."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ask files failed", e)
                _chatError.value = e.localizedMessage ?: "حدث خطأ أثناء تحليل ملفاتك."
            } finally {
                _streamingAnswer.value = ""
                _isChatStreaming.value = false
            }
        }
    }

    fun clearChatForActiveProject() {
        val id = _selectedAskProjectId.value ?: return
        viewModelScope.launch {
            chatJob?.cancel()
            _isChatStreaming.value = false
            _streamingAnswer.value = ""
            _chatError.value = null
            repository.clearChat(id)
        }
    }

    // Quiz Mode
    fun startQuiz(title: String, questions: List<QuestionEntity>) {
        if (questions.isEmpty()) {
            _userErrorMessage.value = "لا توجد أسئلة متاحة لبدء الاختبار."
            return
        }
        _quizState.value = QuizSessionState(
            active = true,
            title = title,
            questions = questions,
            currentIndex = 0
        )
        _openProjectId.value = null
        _selectedTab.value = AppTab.QUIZ
    }

    fun selectQuizOption(option: String) {
        _quizState.update { state ->
            if (state.isAnswerRevealed) state else state.copy(selectedOption = option)
        }
    }

    fun submitQuizMcqAnswer() {
        val state = _quizState.value
        val q = state.questions.getOrNull(state.currentIndex) ?: return
        if (state.isAnswerRevealed || state.selectedOption == null) return
        val isCorrect = ArabicTextUtils.normalize(state.selectedOption) == ArabicTextUtils.normalize(q.correctAnswer)
        _quizState.update {
            it.copy(
                isAnswerRevealed = true,
                correctCount = it.correctCount + if (isCorrect) 1 else 0,
                wrongCount = it.wrongCount + if (isCorrect) 0 else 1
            )
        }
        viewModelScope.launch {
            repository.setMastery(q.id, if (isCorrect) MasteryState.MASTERED else MasteryState.REVIEW)
        }
    }

    fun revealQuizAnswer() {
        _quizState.update { it.copy(isAnswerRevealed = true) }
    }

    fun gradeSelfQuizAnswer(knewIt: Boolean) {
        val state = _quizState.value
        val q = state.questions.getOrNull(state.currentIndex) ?: return
        viewModelScope.launch {
            repository.setMastery(q.id, if (knewIt) MasteryState.MASTERED else MasteryState.REVIEW)
        }
        val nextIndex = state.currentIndex + 1
        _quizState.update {
            it.copy(
                correctCount = it.correctCount + if (knewIt) 1 else 0,
                wrongCount = it.wrongCount + if (knewIt) 0 else 1,
                currentIndex = if (nextIndex < it.questions.size) nextIndex else it.currentIndex,
                selectedOption = null,
                isAnswerRevealed = false,
                isFinished = nextIndex >= it.questions.size
            )
        }
    }

    fun nextQuizQuestion() {
        val state = _quizState.value
        val nextIndex = state.currentIndex + 1
        _quizState.update {
            if (nextIndex >= it.questions.size) {
                it.copy(isFinished = true)
            } else {
                it.copy(
                    currentIndex = nextIndex,
                    selectedOption = null,
                    isAnswerRevealed = false
                )
            }
        }
    }

    fun exitQuiz() {
        _quizState.value = QuizSessionState()
    }
}
