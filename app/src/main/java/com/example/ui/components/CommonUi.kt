package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DifficultyLevel
import com.example.data.MasteryState
import com.example.data.QuestionCategory
import com.example.ui.theme.CatComparison
import com.example.ui.theme.CatDefinition
import com.example.ui.theme.CatEssay
import com.example.ui.theme.CatFillBlank
import com.example.ui.theme.CatMcq
import com.example.ui.theme.CatProblem
import com.example.ui.theme.CatTrueFalse
import com.example.ui.theme.DiffEasy
import com.example.ui.theme.DiffHard
import com.example.ui.theme.DiffMedium

fun categoryColor(category: QuestionCategory): Color = when (category) {
    QuestionCategory.MCQ -> CatMcq
    QuestionCategory.TRUE_FALSE -> CatTrueFalse
    QuestionCategory.ESSAY -> CatEssay
    QuestionCategory.DEFINITION -> CatDefinition
    QuestionCategory.FILL_BLANK -> CatFillBlank
    QuestionCategory.COMPARISON -> CatComparison
    QuestionCategory.PROBLEM -> CatProblem
}

fun categoryIcon(category: QuestionCategory): ImageVector = when (category) {
    QuestionCategory.MCQ -> Icons.Rounded.ListAlt
    QuestionCategory.TRUE_FALSE -> Icons.Rounded.FactCheck
    QuestionCategory.ESSAY -> Icons.Rounded.Description
    QuestionCategory.DEFINITION -> Icons.Rounded.MenuBook
    QuestionCategory.FILL_BLANK -> Icons.Rounded.EditNote
    QuestionCategory.COMPARISON -> Icons.Rounded.CompareArrows
    QuestionCategory.PROBLEM -> Icons.Rounded.Calculate
}

fun difficultyColor(level: DifficultyLevel): Color = when (level) {
    DifficultyLevel.EASY -> DiffEasy
    DifficultyLevel.MEDIUM -> DiffMedium
    DifficultyLevel.HARD -> DiffHard
}

fun masteryColor(state: MasteryState): Color = when (state) {
    MasteryState.MASTERED -> DiffEasy
    MasteryState.REVIEW -> DiffMedium
    MasteryState.NEW -> Color(0xFF6B7B78)
}

@Composable
fun CategoryBadge(
    category: QuestionCategory,
    modifier: Modifier = Modifier
) {
    val color = categoryColor(category)
    Surface(
        color = color.copy(alpha = 0.13f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = category.shortLabelAr,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DifficultyBadge(
    difficulty: DifficultyLevel,
    modifier: Modifier = Modifier
) {
    val color = difficultyColor(difficulty)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.11f))
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = difficulty.labelAr,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun MasteryPill(
    mastery: MasteryState,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val color = masteryColor(mastery)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = color.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            modifier = modifier
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = mastery.labelAr,
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .background(color.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = mastery.labelAr,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StatTile(
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824L -> String.format("%.1f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> "${bytes / 1024} KB"
        else -> "$bytes B"
    }
}
