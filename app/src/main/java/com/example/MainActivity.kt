package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.ExtractionGranularity
import com.example.data.StudyExporter
import com.example.ui.screens.AskFilesScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProjectDetailScreen
import com.example.ui.screens.QuestionBankScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.theme.StudyQBankTheme
import com.example.viewmodel.AppTab
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModel, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            StudyQBankTheme {
                StudyQBankApp()
            }
        }
    }
}

@Composable
private fun StudyQBankApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val openProjectId by viewModel.openProjectId.collectAsStateWithLifecycle()
    val openProject by viewModel.openProject.collectAsStateWithLifecycle()
    val openProjectFiles by viewModel.openProjectFiles.collectAsStateWithLifecycle()
    val openProjectChunksCount by viewModel.openProjectChunksCount.collectAsStateWithLifecycle()
    val openProjectTopics by viewModel.openProjectTopicStats.collectAsStateWithLifecycle()
    val openProjectCategories by viewModel.openProjectCategoryStats.collectAsStateWithLifecycle()

    val projects by viewModel.projectCards.collectAsStateWithLifecycle()
    val globalStats by viewModel.globalStats.collectAsStateWithLifecycle()
    val extractionState by viewModel.extractionState.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val userBanner by viewModel.userBannerMessage.collectAsStateWithLifecycle()
    val userError by viewModel.userErrorMessage.collectAsStateWithLifecycle()

    val allQuestions by viewModel.allQuestions.collectAsStateWithLifecycle()
    val filteredQuestions by viewModel.filteredQuestions.collectAsStateWithLifecycle()
    val questionFilter by viewModel.questionFilter.collectAsStateWithLifecycle()
    val availableTopics by viewModel.availableTopicsForFilter.collectAsStateWithLifecycle()

    val selectedAskProjectId by viewModel.selectedAskProjectId.collectAsStateWithLifecycle()
    val askMessages by viewModel.activeAskMessages.collectAsStateWithLifecycle()
    val isChatStreaming by viewModel.isChatStreaming.collectAsStateWithLifecycle()
    val streamingAnswer by viewModel.streamingAnswer.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()

    val quizState by viewModel.quizState.collectAsStateWithLifecycle()

    var selectedGranularity by remember { mutableStateOf(ExtractionGranularity.BALANCED) }
    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    // Surface transient notifications & errors cleanly
    LaunchedEffect(userBanner) {
        userBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissBanner()
        }
    }
    LaunchedEffect(userError) {
        userError?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    // Zero-permission SAF multi-file picker (PDF, TXT, MD, CSV, HTML, Images)
    val supportedMimeTypes = remember {
        arrayOf("application/pdf", "text/*", "application/json", "image/*")
    }
    val multiFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val targetProjectId = openProjectId
            if (targetProjectId != null) {
                viewModel.importFilesIntoProject(targetProjectId, uris, selectedGranularity)
            } else {
                viewModel.importFilesQuickCreate(uris, selectedGranularity)
            }
        }
    }

    // Zero-permission Android Photo Picker for page photos
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val targetProjectId = openProjectId
            if (targetProjectId != null) {
                viewModel.importFilesIntoProject(targetProjectId, uris, selectedGranularity)
            } else {
                viewModel.importFilesQuickCreate(uris, selectedGranularity)
            }
        }
    }

    // Save export to device storage via SAF CreateDocument
    val createJsonDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingExportContent
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }
        }
        pendingExportContent = null
    }

    val createMarkdownDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val content = pendingExportContent
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }
        }
        pendingExportContent = null
    }

    fun shareText(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة بنك الأسئلة"))
    }

    val showDetailScreen = selectedTab == AppTab.LIBRARY && openProject != null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail && !showDetailScreen) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.labelAr
                                    )
                                },
                                label = { Text(tab.labelAr, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !showDetailScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.labelAr
                                    )
                                },
                                label = { Text(tab.labelAr, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when {
                        showDetailScreen -> {
                            val currentProject = openProject!!
                            ProjectDetailScreen(
                                project = currentProject,
                                files = openProjectFiles,
                                chunksCount = openProjectChunksCount,
                                topicStats = openProjectTopics,
                                categoryStats = openProjectCategories,
                                extractionState = extractionState,
                                isImporting = isImporting,
                                selectedGranularity = selectedGranularity,
                                onGranularityChange = { selectedGranularity = it },
                                onBack = { viewModel.closeProjectDetail() },
                                onAddFiles = { multiFilePickerLauncher.launch(supportedMimeTypes) },
                                onAddImages = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onPasteText = { title, text ->
                                    viewModel.importPastedText(currentProject.id, title, text)
                                },
                                onDeleteFile = { viewModel.deleteFile(it) },
                                onStartOrResume = { instruction, categories, reprocessAll ->
                                    viewModel.startOrResumeExtraction(
                                        projectId = currentProject.id,
                                        customInstructionOverride = instruction,
                                        categoriesOverride = categories,
                                        reprocessAll = reprocessAll
                                    )
                                },
                                onPause = { viewModel.pauseExtraction() },
                                onJumpToQuestions = { topic, category ->
                                    viewModel.jumpToQuestions(currentProject.id, topic, category)
                                },
                                onJumpToAsk = { viewModel.jumpToAskProject(currentProject.id) },
                                onExportMarkdown = {
                                    val projectQs = allQuestions.filter { it.projectId == currentProject.id }
                                    val md = viewModel.buildExportMarkdown(currentProject.title, projectQs)
                                    pendingExportContent = md
                                    createMarkdownDocLauncher.launch("${currentProject.title}.md")
                                },
                                onExportJson = {
                                    val projectQs = allQuestions.filter { it.projectId == currentProject.id }
                                    val json = viewModel.buildExportJson(currentProject.title, projectQs)
                                    pendingExportContent = json
                                    createJsonDocLauncher.launch("${currentProject.title}.json")
                                },
                                onStartProjectQuiz = {
                                    val projectQs = allQuestions.filter { it.projectId == currentProject.id }
                                    viewModel.startQuiz(currentProject.title, projectQs)
                                }
                            )
                        }
                        selectedTab == AppTab.LIBRARY -> {
                            LibraryScreen(
                                projects = projects,
                                globalStats = globalStats,
                                extractionState = extractionState,
                                isImporting = isImporting,
                                onCreateProject = { title, subject ->
                                    viewModel.createProject(title, subject)
                                },
                                onOpenProject = { viewModel.openProject(it) },
                                onDeleteProject = { viewModel.deleteProject(it) },
                                onQuickUploadFiles = { multiFilePickerLauncher.launch(supportedMimeTypes) },
                                onPauseExtraction = { viewModel.pauseExtraction() }
                            )
                        }
                        selectedTab == AppTab.QUESTIONS -> {
                            QuestionBankScreen(
                                projects = projects,
                                questions = filteredQuestions,
                                topics = availableTopics,
                                filter = questionFilter,
                                onUpdateFilter = { viewModel.updateFilter(it) },
                                onClearFilters = { viewModel.clearFilters() },
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onCycleMastery = { viewModel.cycleMastery(it) },
                                onShareQuestion = { q ->
                                    shareText(q.topic, StudyExporter.formatSingleQuestionForShare(q))
                                },
                                onDeleteQuestion = { viewModel.deleteQuestion(it) },
                                onStartQuizWithFiltered = {
                                    viewModel.startQuiz("اختبار من الأسئلة المصفاة", filteredQuestions)
                                },
                                onExportFiltered = {
                                    val md = viewModel.buildExportMarkdown("الأسئلة المصفاة", filteredQuestions)
                                    shareText("بنك الأسئلة المصفى", md.take(15000))
                                }
                            )
                        }
                        selectedTab == AppTab.ASK -> {
                            AskFilesScreen(
                                projects = projects,
                                selectedProjectId = selectedAskProjectId,
                                messages = askMessages,
                                isStreaming = isChatStreaming,
                                streamingAnswer = streamingAnswer,
                                errorMessage = chatError,
                                onSelectProject = { viewModel.selectAskProject(it) },
                                onSendMessage = { viewModel.sendAskMessage(it) },
                                onClearChat = { viewModel.clearChatForActiveProject() }
                            )
                        }
                        selectedTab == AppTab.QUIZ -> {
                            QuizScreen(
                                projects = projects,
                                allQuestions = allQuestions,
                                quizState = quizState,
                                onStartQuiz = { title, qs -> viewModel.startQuiz(title, qs) },
                                onSelectOption = { viewModel.selectQuizOption(it) },
                                onSubmitMcq = { viewModel.submitQuizMcqAnswer() },
                                onRevealAnswer = { viewModel.revealQuizAnswer() },
                                onSelfGrade = { viewModel.gradeSelfQuizAnswer(it) },
                                onNextQuestion = { viewModel.nextQuizQuestion() },
                                onExitQuiz = { viewModel.exitQuiz() }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.LIBRARY -> if (selected) Icons.Rounded.LibraryBooks else Icons.Outlined.LibraryBooks
    AppTab.QUESTIONS -> if (selected) Icons.Rounded.Quiz else Icons.Outlined.Quiz
    AppTab.ASK -> if (selected) Icons.AutoMirrored.Rounded.Chat else Icons.AutoMirrored.Outlined.Chat
    AppTab.QUIZ -> if (selected) Icons.Rounded.School else Icons.Outlined.School
}
