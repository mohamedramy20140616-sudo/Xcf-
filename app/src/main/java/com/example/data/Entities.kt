package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "study_projects")
data class StudyProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subject: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val customInstruction: String = "",
    val selectedCategoriesCsv: String = QuestionCategory.entries.joinToString(",") { it.code }
)

@Entity(
    tableName = "study_files",
    foreignKeys = [
        ForeignKey(
            entity = StudyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class StudyFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val fileName: String,
    val fileType: String,
    val localPath: String,
    val sizeBytes: Long,
    val pageOrPartCount: Int,
    val totalChunks: Int,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_chunks",
    foreignKeys = [
        ForeignKey(
            entity = StudyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StudyFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("fileId"), Index("status")]
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val fileId: Long,
    val fileName: String,
    val fileType: String,
    val localPath: String,
    val chunkIndex: Int,
    val pageStart: Int,
    val pageEnd: Int,
    val textContent: String = "",
    val summaryNote: String = "",
    val detectedTopic: String = "",
    val status: String = ChunkStatus.PENDING.code,
    val extractedCount: Int = 0,
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "questions",
    foreignKeys = [
        ForeignKey(
            entity = StudyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StudyFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("projectId"),
        Index("fileId"),
        Index("category"),
        Index("topic"),
        Index("difficulty"),
        Index(value = ["projectId", "normalizedHash"], unique = true)
    ]
)
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val fileId: Long,
    val chunkId: Long,
    val sourceFileName: String,
    val pageRange: String,
    val topic: String,
    val category: String,
    val difficulty: String,
    val questionText: String,
    val optionsJson: String = "[]",
    val correctAnswer: String,
    val explanation: String = "",
    val isBookmarked: Boolean = false,
    val masteryState: String = MasteryState.NEW.code,
    val normalizedHash: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = StudyProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val isUser: Boolean,
    val text: String,
    val citations: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class ProjectCardData(
    val id: Long,
    val title: String,
    val subject: String,
    val updatedAt: Long,
    val fileCount: Int,
    val totalChunks: Int,
    val doneChunks: Int,
    val failedChunks: Int,
    val questionCount: Int,
    val totalPagesOrParts: Int
)
