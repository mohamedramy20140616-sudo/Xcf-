package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ArabicTextUtils
import com.example.data.DifficultyLevel
import com.example.data.ProjectCardData
import com.example.data.QuestionCategory
import com.example.data.QuestionEntity
import com.example.ui.components.CategoryBadge
import com.example.ui.components.DifficultyBadge
import com.example.ui.theme.DiffEasy
import com.example.ui.theme.DiffHard
import com.example.viewmodel.QuizSessionState

@Composable
fun QuizScreen(
    projects: List<ProjectCardData>,
    allQuestions: List<QuestionEntity>,
    quizState: QuizSessionState,
    onStartQuiz: (title: String, questions: List<QuestionEntity>) -> Unit,
    onSelectOption: (String) -> Unit,
    onSubmitMcq: () -> Unit,
    onRevealAnswer: () -> Unit,
    onSelfGrade: (knewIt: Boolean) -> Unit,
    onNextQuestion: () -> Unit,
    onExitQuiz: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        when {
            !quizState.active -> QuizBuilderView(
                projects = projects,
                allQuestions = allQuestions,
                onStartQuiz = onStartQuiz
            )
            quizState.isFinished -> QuizFinishedView(
                quizState = quizState,
                onRestart = { onStartQuiz(quizState.title, quizState.questions) },
                onExit = onExitQuiz
            )
            else -> QuizActiveView(
                quizState = quizState,
                onSelectOption = onSelectOption,
                onSubmitMcq = onSubmitMcq,
                onRevealAnswer = onRevealAnswer,
                onSelfGrade = onSelfGrade,
                onNextQuestion = onNextQuestion,
                onExit = onExitQuiz
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuizBuilderView(
    projects: List<ProjectCardData>,
    allQuestions: List<QuestionEntity>,
    onStartQuiz: (title: String, questions: List<QuestionEntity>) -> Unit
) {
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedDifficulty by remember { mutableStateOf<String?>(null) }
    var selectedLimit by remember { mutableStateOf(0) } // 0 = all without truncation

    val pool = remember(allQuestions, selectedProjectId, selectedCategory, selectedDifficulty) {
        allQuestions.filter { q ->
            (selectedProjectId == null || q.projectId == selectedProjectId) &&
                (selectedCategory == null || q.category == selectedCategory) &&
                (selectedDifficulty == null || q.difficulty == selectedDifficulty)
        }
    }

    val chosenTitle = projects.firstOrNull { it.id == selectedProjectId }?.title ?: "اختبار شامل لكل المواد"

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 700.dp)
    ) {
        item {
            Column {
                Text(
                    text = "بناء اختبار تفاعلي",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "اختر المادة ونوع الأسئلة وتدرب مع تصحيح فوري ومتابعة إتقانك.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text("المادة:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedProjectId == null,
                            onClick = { selectedProjectId = null },
                            label = { Text("كل المواد (${allQuestions.size})") }
                        )
                        projects.forEach { p ->
                            FilterChip(
                                selected = selectedProjectId == p.id,
                                onClick = { selectedProjectId = p.id },
                                label = { Text("${p.title} (${p.questionCount})") }
                            )
                        }
                    }

                    Text("نوع الأسئلة:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("كل الأنواع") }
                        )
                        QuestionCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat.code,
                                onClick = {
                                    selectedCategory = if (selectedCategory == cat.code) null else cat.code
                                },
                                label = { Text(cat.shortLabelAr) }
                            )
                        }
                    }

                    Text("مستوى الصعوبة:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedDifficulty == null,
                            onClick = { selectedDifficulty = null },
                            label = { Text("الكل") }
                        )
                        DifficultyLevel.entries.forEach { diff ->
                            FilterChip(
                                selected = selectedDifficulty == diff.code,
                                onClick = {
                                    selectedDifficulty = if (selectedDifficulty == diff.code) null else diff.code
                                },
                                label = { Text(diff.labelAr) }
                            )
                        }
                    }

                    Text("عدد الأسئلة:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "الكل (${pool.size})", 10 to "10", 25 to "25", 50 to "50").forEach { (limit, label) ->
                            FilterChip(
                                selected = selectedLimit == limit,
                                onClick = { selectedLimit = limit },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val list = if (selectedLimit > 0) pool.shuffled().take(selectedLimit) else pool
                            onStartQuiz(chosenTitle, list)
                        },
                        enabled = pool.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("start_quiz_builder_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        val countLabel = if (selectedLimit > 0) minOf(selectedLimit, pool.size) else pool.size
                        Text(
                            text = if (pool.isEmpty()) "لا توجد أسئلة متاحة بعد" else "ابدأ الاختبار ($countLabel سؤال)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizActiveView(
    quizState: QuizSessionState,
    onSelectOption: (String) -> Unit,
    onSubmitMcq: () -> Unit,
    onRevealAnswer: () -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    onNextQuestion: () -> Unit,
    onExit: () -> Unit
) {
    val question = quizState.questions.getOrNull(quizState.currentIndex) ?: return
    val category = QuestionCategory.fromCode(question.category)
    val difficulty = DifficultyLevel.fromCode(question.difficulty)
    val options = remember(question.optionsJson) { ArabicTextUtils.decodeOptions(question.optionsJson) }
    val isMcq = category == QuestionCategory.MCQ && options.isNotEmpty()
    val progress = ((quizState.currentIndex + 1).toFloat() / quizState.questions.size.toFloat()).coerceIn(0f, 1f)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 700.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "سؤال ${quizState.currentIndex + 1} من ${quizState.questions.size}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = DiffEasy.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "✓ ${quizState.correctCount}",
                            color = DiffEasy,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(color = DiffHard.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "✗ ${quizState.wrongCount}",
                            color = DiffHard,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(onClick = onExit) {
                        Icon(Icons.Rounded.Close, contentDescription = "إنهاء الاختبار")
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(18.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryBadge(category = category)
                        DifficultyBadge(difficulty = difficulty)
                    }
                    Text(
                        text = "${question.topic} • ${question.pageRange}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = question.questionText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    if (isMcq) {
                        val letters = listOf("أ", "ب", "ج", "د", "هـ", "و")
                        options.forEachIndexed { idx, opt ->
                            val isSelected = quizState.selectedOption == opt
                            val isCorrect = ArabicTextUtils.normalize(opt) == ArabicTextUtils.normalize(question.correctAnswer)
                            val bg = when {
                                quizState.isAnswerRevealed && isCorrect -> DiffEasy.copy(alpha = 0.16f)
                                quizState.isAnswerRevealed && isSelected && !isCorrect -> DiffHard.copy(alpha = 0.16f)
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                            Surface(
                                onClick = { onSelectOption(opt) },
                                color = bg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = "${letters.getOrNull(idx) ?: idx + 1})",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = opt,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                        }
                    }

                    if (quizState.isAnswerRevealed) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "الإجابة النموذجية:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = question.correctAnswer,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (question.explanation.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = question.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            if (isMcq) {
                if (!quizState.isAnswerRevealed) {
                    Button(
                        onClick = onSubmitMcq,
                        enabled = quizState.selectedOption != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("quiz_submit_mcq_button")
                    ) {
                        Text("تحقق من الإجابة", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onNextQuestion,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("quiz_next_button")
                    ) {
                        Text(
                            text = if (quizState.currentIndex + 1 >= quizState.questions.size) "عرض النتيجة" else "السؤال التالي",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                if (!quizState.isAnswerRevealed) {
                    Button(
                        onClick = onRevealAnswer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("quiz_reveal_button")
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إظهار الإجابة النموذجية", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onSelfGrade(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = DiffEasy),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("أجبت صحيح")
                        }
                        FilledTonalButton(
                            onClick = { onSelfGrade(false) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text("أحتاج مراجعة")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizFinishedView(
    quizState: QuizSessionState,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    val total = (quizState.correctCount + quizState.wrongCount).coerceAtLeast(1)
    val percent = ((quizState.correctCount * 100f) / total).toInt()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(24.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "أحسنت! أنهيت الاختبار",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "نسبة الإتقان: $percent% (${quizState.correctCount} صحيح من $total)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onRestart,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("إعادة الاختبار")
            }
            OutlinedButton(
                onClick = onExit,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("اختبار جديد")
            }
        }
    }
}
