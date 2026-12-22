package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyDao {

    @Query(
        """
        SELECT p.id, p.title, p.subject, p.updatedAt,
            (SELECT COUNT(*) FROM study_files f WHERE f.projectId = p.id) AS fileCount,
            (SELECT COUNT(*) FROM document_chunks c WHERE c.projectId = p.id) AS totalChunks,
            (SELECT COUNT(*) FROM document_chunks c WHERE c.projectId = p.id AND c.status = 'DONE') AS doneChunks,
            (SELECT COUNT(*) FROM document_chunks c WHERE c.projectId = p.id AND c.status = 'FAILED') AS failedChunks,
            (SELECT COUNT(*) FROM questions q WHERE q.projectId = p.id) AS questionCount,
            COALESCE((SELECT SUM(f.pageOrPartCount) FROM study_files f WHERE f.projectId = p.id), 0) AS totalPagesOrParts
        FROM study_projects p
        ORDER BY p.updatedAt DESC
        """
    )
    fun observeProjectCards(): Flow<List<ProjectCardData>>

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM study_projects) AS projectCount,
            (SELECT COUNT(*) FROM study_files) AS fileCount,
            (SELECT COUNT(*) FROM questions) AS totalQuestions,
            (SELECT COUNT(*) FROM document_chunks) AS totalChunks,
            (SELECT COUNT(*) FROM document_chunks WHERE status = 'DONE') AS completedChunks
        """
    )
    fun observeGlobalStats(): Flow<GlobalStats>

    @Query("SELECT * FROM study_projects WHERE id = :projectId")
    fun observeProject(projectId: Long): Flow<StudyProjectEntity?>

    @Query("SELECT * FROM study_projects WHERE id = :projectId")
    suspend fun getProjectById(projectId: Long): StudyProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: StudyProjectEntity): Long

    @Query(
        """
        UPDATE study_projects
        SET customInstruction = :instruction,
            selectedCategoriesCsv = :categoriesCsv,
            updatedAt = :updatedAt
        WHERE id = :projectId
        """
    )
    suspend fun updateProjectConfig(
        projectId: Long,
        instruction: String,
        categoriesCsv: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE study_projects SET updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun touchProject(projectId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM study_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: Long)

    // Files
    @Query("SELECT * FROM study_files WHERE projectId = :projectId ORDER BY addedAt DESC")
    fun observeFilesForProject(projectId: Long): Flow<List<StudyFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: StudyFileEntity): Long

    @Query("DELETE FROM study_files WHERE id = :fileId")
    suspend fun deleteFileById(fileId: Long)

    // Chunks
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("SELECT * FROM document_chunks WHERE projectId = :projectId ORDER BY fileId ASC, chunkIndex ASC")
    fun observeChunksForProject(projectId: Long): Flow<List<DocumentChunkEntity>>

    @Query(
        """
        SELECT * FROM document_chunks
        WHERE projectId = :projectId AND status IN ('PENDING', 'FAILED', 'PROCESSING')
        ORDER BY fileId ASC, chunkIndex ASC
        """
    )
    suspend fun getPendingChunks(projectId: Long): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks WHERE projectId = :projectId ORDER BY fileId ASC, chunkIndex ASC")
    suspend fun getAllChunksForProject(projectId: Long): List<DocumentChunkEntity>

    @Query("SELECT COUNT(*) FROM document_chunks WHERE projectId = :projectId")
    suspend fun countChunksForProject(projectId: Long): Int

    @Query("SELECT COUNT(*) FROM document_chunks WHERE projectId = :projectId AND status = 'DONE'")
    suspend fun countDoneChunksForProject(projectId: Long): Int

    @Query("SELECT COUNT(*) FROM document_chunks WHERE projectId = :projectId AND status = 'FAILED'")
    suspend fun countFailedChunksForProject(projectId: Long): Int

    @Query("UPDATE document_chunks SET status = :status, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :chunkId")
    suspend fun updateChunkStatus(
        chunkId: Long,
        status: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE document_chunks
        SET status = 'DONE',
            detectedTopic = :topic,
            summaryNote = :summaryNote,
            extractedCount = :extractedCount,
            errorMessage = NULL,
            updatedAt = :updatedAt
        WHERE id = :chunkId
        """
    )
    suspend fun markChunkDone(
        chunkId: Long,
        topic: String,
        summaryNote: String,
        extractedCount: Int,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE document_chunks SET status = 'PENDING', errorMessage = NULL WHERE projectId = :projectId AND status = 'FAILED'")
    suspend fun resetFailedChunks(projectId: Long)

    @Query("UPDATE document_chunks SET status = 'PENDING', errorMessage = NULL WHERE projectId = :projectId")
    suspend fun resetAllChunksForReextract(projectId: Long)

    // Questions
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionsIgnoreDuplicates(questions: List<QuestionEntity>): List<Long>

    @Query("SELECT * FROM questions ORDER BY createdAt DESC")
    fun observeAllQuestions(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE projectId = :projectId ORDER BY topic ASC, category ASC, createdAt ASC")
    fun observeQuestionsForProject(projectId: Long): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE projectId = :projectId ORDER BY topic ASC, category ASC, createdAt ASC")
    suspend fun getQuestionsForProjectSync(projectId: Long): List<QuestionEntity>

    @Query("SELECT topic, COUNT(*) AS count FROM questions WHERE projectId = :projectId GROUP BY topic ORDER BY count DESC")
    fun observeTopicStats(projectId: Long): Flow<List<TopicStat>>

    @Query("SELECT category, COUNT(*) AS count FROM questions WHERE projectId = :projectId GROUP BY category ORDER BY count DESC")
    fun observeCategoryStats(projectId: Long): Flow<List<CategoryStat>>

    @Query("UPDATE questions SET isBookmarked = :bookmarked WHERE id = :questionId")
    suspend fun setBookmarked(questionId: Long, bookmarked: Boolean)

    @Query("UPDATE questions SET masteryState = :mastery WHERE id = :questionId")
    suspend fun setMastery(questionId: Long, mastery: String)

    @Query("DELETE FROM questions WHERE id = :questionId")
    suspend fun deleteQuestionById(questionId: Long)

    // Chat messages
    @Query("SELECT * FROM chat_messages WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeChatMessages(projectId: Long): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE projectId = :projectId")
    suspend fun clearChatForProject(projectId: Long)
}
