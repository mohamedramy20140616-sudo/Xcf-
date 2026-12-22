package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.Flow

class StudyRepository(
    context: Context,
    private val dao: StudyDao,
    val importer: DocumentImporter = DocumentImporter(context.applicationContext)
) {
    fun observeProjectCards(): Flow<List<ProjectCardData>> = dao.observeProjectCards()
    fun observeGlobalStats(): Flow<GlobalStats> = dao.observeGlobalStats()
    fun observeProject(projectId: Long): Flow<StudyProjectEntity?> = dao.observeProject(projectId)
    fun observeFilesForProject(projectId: Long): Flow<List<StudyFileEntity>> = dao.observeFilesForProject(projectId)
    fun observeChunksForProject(projectId: Long): Flow<List<DocumentChunkEntity>> = dao.observeChunksForProject(projectId)
    fun observeAllQuestions(): Flow<List<QuestionEntity>> = dao.observeAllQuestions()
    fun observeQuestionsForProject(projectId: Long): Flow<List<QuestionEntity>> = dao.observeQuestionsForProject(projectId)
    fun observeTopicStats(projectId: Long): Flow<List<TopicStat>> = dao.observeTopicStats(projectId)
    fun observeCategoryStats(projectId: Long): Flow<List<CategoryStat>> = dao.observeCategoryStats(projectId)
    fun observeChatMessages(projectId: Long): Flow<List<ChatMessageEntity>> = dao.observeChatMessages(projectId)

    suspend fun getProjectById(projectId: Long): StudyProjectEntity? = dao.getProjectById(projectId)
    suspend fun getPendingChunks(projectId: Long): List<DocumentChunkEntity> = dao.getPendingChunks(projectId)
    suspend fun getAllChunksForProject(projectId: Long): List<DocumentChunkEntity> = dao.getAllChunksForProject(projectId)
    suspend fun getQuestionsForProjectSync(projectId: Long): List<QuestionEntity> = dao.getQuestionsForProjectSync(projectId)

    suspend fun createProject(title: String, subject: String): Long {
        return dao.insertProject(
            StudyProjectEntity(
                title = title.trim(),
                subject = subject.trim()
            )
        )
    }

    suspend fun updateProjectConfig(
        projectId: Long,
        instruction: String,
        categories: List<QuestionCategory>
    ) {
        val csv = if (categories.isEmpty()) {
            QuestionCategory.entries.joinToString(",") { it.code }
        } else {
            categories.joinToString(",") { it.code }
        }
        dao.updateProjectConfig(projectId, instruction.trim(), csv)
    }

    suspend fun deleteProject(projectId: Long) = dao.deleteProjectById(projectId)
    suspend fun deleteFile(fileId: Long) = dao.deleteFileById(fileId)
    suspend fun deleteQuestion(questionId: Long) = dao.deleteQuestionById(questionId)

    suspend fun importFiles(
        projectId: Long,
        uris: List<Uri>,
        granularity: ExtractionGranularity
    ): Int {
        var totalImportedChunks = 0
        for (uri in uris) {
            val result = importer.importUri(projectId, uri, granularity) { entity ->
                dao.insertFile(entity)
            }
            dao.insertChunks(result.chunks)
            totalImportedChunks += result.chunks.size
        }
        dao.touchProject(projectId)
        return totalImportedChunks
    }

    suspend fun importPastedText(projectId: Long, title: String, text: String): Int {
        val result = importer.importPastedText(projectId, title, text) { entity ->
            dao.insertFile(entity)
        }
        dao.insertChunks(result.chunks)
        dao.touchProject(projectId)
        return result.chunks.size
    }

    suspend fun countChunks(projectId: Long): Int = dao.countChunksForProject(projectId)
    suspend fun countDoneChunks(projectId: Long): Int = dao.countDoneChunksForProject(projectId)
    suspend fun countFailedChunks(projectId: Long): Int = dao.countFailedChunksForProject(projectId)

    suspend fun updateChunkStatus(chunkId: Long, status: ChunkStatus, error: String? = null) {
        dao.updateChunkStatus(chunkId, status.code, error)
    }

    suspend fun markChunkDone(chunkId: Long, topic: String, summaryNote: String, extractedCount: Int) {
        dao.markChunkDone(chunkId, topic, summaryNote, extractedCount)
    }

    suspend fun resetFailedChunks(projectId: Long) = dao.resetFailedChunks(projectId)
    suspend fun resetAllChunksForReextract(projectId: Long) = dao.resetAllChunksForReextract(projectId)

    suspend fun insertQuestions(questions: List<QuestionEntity>): Int {
        if (questions.isEmpty()) return 0
        val insertedIds = dao.insertQuestionsIgnoreDuplicates(questions)
        return insertedIds.count { it > 0L }
    }

    suspend fun setBookmarked(questionId: Long, bookmarked: Boolean) = dao.setBookmarked(questionId, bookmarked)
    suspend fun setMastery(questionId: Long, mastery: MasteryState) = dao.setMastery(questionId, mastery.code)

    suspend fun addChatMessage(projectId: Long, isUser: Boolean, text: String, citations: String = ""): Long {
        return dao.insertChatMessage(
            ChatMessageEntity(
                projectId = projectId,
                isUser = isUser,
                text = text,
                citations = citations
            )
        )
    }

    suspend fun clearChat(projectId: Long) = dao.clearChatForProject(projectId)
}
