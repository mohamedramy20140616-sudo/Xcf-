package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ArabicTextUtils
import com.example.data.DifficultyLevel
import com.example.data.MasteryState
import com.example.data.ProjectCardData
import com.example.data.QuestionCategory
import com.example.data.QuestionEntity
import com.example.data.QuestionFilter
import com.example.ui.components.CategoryBadge
import com.example.ui.components.DifficultyBadge
import com.example.ui.components.MasteryPill

@Composable
fun QuestionBankScreen(
    projects: List<ProjectCardData>,
    questions: List<QuestionEntity>,
    topics: List<String>,
    filter: QuestionFilter,
    onUpdateFilter: ((QuestionFilter) -> QuestionFilter) -> Unit,
    onClearFilters: () -> Unit,
    onToggleBookmark: (QuestionEntity) -> Unit,
    onCycleMastery: (QuestionEntity) -> Unit,
    onShareQuestion: (QuestionEntity) -> Unit,
    onDeleteQuestion: (Long) -> Unit,
    onStartQuizWithFiltered: () -> Unit,
    onExportFiltered: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTopicMenu by remember { mutableStateOf(false) }
    var showProjectMenu by remember { mutableStateOf(false) }
    var expandAllAnswers by remember { mutableStateOf(false) }

    val selectedProjectTitle = projects.firstOrNull { it.id == filter.projectId }?.title ?: "كل المواد"

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            // Search & Filter Header
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                OutlinedTextField(
                    value = filter.searchQuery,
                    onValueChange = { q -> onUpdateFilter { it.copy(searchQuery = q) } },
                    placeholder = { Text("ابحث في كل الأسئلة والإجابات والموضوعات...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search)
                        )
                    },
                    trailingIcon = {
                        if (filter.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onUpdateFilter { it.copy(searchQuery = "") } }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.cd_clear_search)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("questions_search_input")
                )

                // Dropdown Filters Row (Project + Topic + Bookmarked)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    Box {
                        FilterChip(
                            selected = filter.projectId != null,
                            onClick = { showProjectMenu = true },
                            label = { Text(selectedProjectTitle, maxLines = 1) },
                            trailingIcon = {
                                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        DropdownMenu(
                            expanded = showProjectMenu,
                            onDismissRequest = { showProjectMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("كل المواد") },
                                onClick = {
                                    onUpdateFilter { it.copy(projectId = null, topic = null) }
                                    showProjectMenu = false
                                }
                            )
                            projects.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.title} (${p.questionCount})") },
                                    onClick = {
                                        onUpdateFilter { it.copy(projectId = p.id, topic = null) }
                                        showProjectMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (topics.isNotEmpty()) {
                        Box {
                            FilterChip(
                                selected = !filter.topic.isNullOrBlank(),
                                onClick = { showTopicMenu = true },
                                label = { Text(filter.topic ?: "كل الأبواب", maxLines = 1) },
                                trailingIcon = {
                                    Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            DropdownMenu(
                                expanded = showTopicMenu,
                                onDismissRequest = { showTopicMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("كل الأبواب") },
                                    onClick = {
                                        onUpdateFilter { it.copy(topic = null) }
                                        showTopicMenu = false
                                    }
                                )
                                topics.forEach { topic ->
                                    DropdownMenuItem(
                                        text = { Text(topic) },
                                        onClick = {
                                            onUpdateFilter { it.copy(topic = topic) }
                                            showTopicMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = filter.bookmarkedOnly,
                        onClick = { onUpdateFilter { it.copy(bookmarkedOnly = !it.bookmarkedOnly) } },
                        leadingIcon = {
                            Icon(
                                imageVector = if (filter.bookmarkedOnly) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("المفضلة") }
                    )

                    DifficultyLevel.entries.forEach { diff ->
                        val active = filter.difficulty == diff.code
                        FilterChip(
                            selected = active,
                            onClick = {
                                onUpdateFilter {
                                    it.copy(difficulty = if (active) null else diff.code)
                                }
                            },
                            label = { Text(diff.labelAr) }
                        )
                    }
                }

                // Category Chips Strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = filter.category == null,
                        onClick = { onUpdateFilter { it.copy(category = null) } },
                        label = { Text("الكل") }
                    )
                    QuestionCategory.entries.forEach { cat ->
                        val selected = filter.category == cat.code
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateFilter {
                                    it.copy(category = if (selected) null else cat.code)
                                }
                            },
                            label = { Text(cat.shortLabelAr) }
                        )
                    }
                }

                // Summary Bar + Bulk Actions
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${questions.size} سؤال مصنف",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (questions.isNotEmpty()) {
                            TextButton(onClick = { expandAllAnswers = !expandAllAnswers }) {
                                Text(if (expandAllAnswers) "إخفاء الإجابات" else "إظهار الإجابات")
                            }
                            IconButton(
                                onClick = onExportFiltered,
                                modifier = Modifier.testTag("export_filtered_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.action_export_all),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            FilledTonalButton(
                                onClick = onStartQuizWithFiltered,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("start_filtered_quiz_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("اختبر", style = MaterialTheme.typography.labelMedium)
                            }
                        } else if (filter != QuestionFilter()) {
                            TextButton(onClick = onClearFilters) {
                                Icon(Icons.Rounded.FilterListOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مسح الفلاتر")
                            }
                        }
                    }
                }
            }

            // Questions List
            if (questions.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Quiz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "لا توجد أسئلة مطابقة حالياً",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "ارفع ملفاً دراسياً من «المكتبة» وابدأ الاستخراج الشامل، أو امسح الفلاتر لعرض جميع الأسئلة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (filter != QuestionFilter()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onClearFilters) {
                                Text("عرض كل الأسئلة")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(questions, key = { _, q -> q.id }) { index, question ->
                        QuestionItemCard(
                            index = index + 1,
                            question = question,
                            forceExpanded = expandAllAnswers,
                            onToggleBookmark = { onToggleBookmark(question) },
                            onCycleMastery = { onCycleMastery(question) },
                            onShare = { onShareQuestion(question) },
                            onDelete = { onDeleteQuestion(question.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun QuestionItemCard(
    index: Int,
    question: QuestionEntity,
    forceExpanded: Boolean,
    onToggleBookmark: () -> Unit,
    onCycleMastery: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember(question.id, forceExpanded) { mutableStateOf(forceExpanded) }
    val category = QuestionCategory.fromCode(question.category)
    val difficulty = DifficultyLevel.fromCode(question.difficulty)
    val mastery = MasteryState.fromCode(question.masteryState)
    val options = remember(question.optionsJson) { ArabicTextUtils.decodeOptions(question.optionsJson) }

    Surface(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("question_card_${question.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top Meta Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "س$index",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    CategoryBadge(category = category)
                    DifficultyBadge(difficulty = difficulty)
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (question.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(R.string.cd_bookmark),
                        tint = if (question.isBookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Topic & Source Citation
            Text(
                text = "${question.topic} • ${question.sourceFileName} (${question.pageRange})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )

            // Full Question Text
            Text(
                text = question.questionText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // MCQ Options
            if (options.isNotEmpty()) {
                val letters = listOf("أ", "ب", "ج", "د", "هـ", "و")
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEachIndexed { idx, opt ->
                        val isCorrect = expanded &&
                            ArabicTextUtils.normalize(opt) == ArabicTextUtils.normalize(question.correctAnswer)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCorrect) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${letters.getOrNull(idx) ?: idx + 1})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCorrect) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Expandable Model Answer & Explanation
            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "الإجابة النموذجية:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = question.correctAnswer,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (question.explanation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "الشرح والتعليل:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = question.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // Footer Actions
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                MasteryPill(mastery = mastery, onClick = onCycleMastery)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "إخفاء الإجابة" else "عرض الإجابة", style = MaterialTheme.typography.labelMedium)
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
