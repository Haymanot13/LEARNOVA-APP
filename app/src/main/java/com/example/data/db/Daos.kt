package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspaces ORDER BY isPinned DESC, id ASC")
    fun getAllWorkspaces(): Flow<List<WorkspaceEntity>>

    @Query("SELECT * FROM workspaces ORDER BY isPinned DESC, id ASC")
    suspend fun getAllWorkspacesSync(): List<WorkspaceEntity>

    @Query("SELECT * FROM workspaces WHERE id = :id LIMIT 1")
    suspend fun getWorkspaceById(id: String): WorkspaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkspace(workspace: WorkspaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkspaces(workspaces: List<WorkspaceEntity>)

    @Query("UPDATE workspaces SET documentCount = documentCount + 1, lastStudied = :lastStudied WHERE id = :id")
    suspend fun incrementDocumentCount(id: String, lastStudied: String)

    @Query("DELETE FROM workspaces WHERE id = :id")
    suspend fun deleteWorkspace(id: String)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE workspaceId = :workspaceId ORDER BY chapterNumber ASC, createdAt DESC")
    fun getDocumentsByWorkspace(workspaceId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocuments(documents: List<DocumentEntity>)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: String)

    @Query("UPDATE documents SET workspaceId = :newWorkspaceId WHERE workspaceId = :oldWorkspaceId")
    suspend fun moveDocumentsToWorkspace(oldWorkspaceId: String, newWorkspaceId: String)

    @Query("UPDATE documents SET workspaceId = :newWorkspaceId WHERE id = :documentId")
    suspend fun updateDocumentWorkspace(documentId: String, newWorkspaceId: String)

    @Query("UPDATE documents SET fileCategory = :category WHERE id = :documentId")
    suspend fun updateDocumentCategory(documentId: String, category: String)

    @Query("UPDATE documents SET title = :newTitle WHERE id = :documentId")
    suspend fun updateDocumentTitle(documentId: String, newTitle: String)

    @Query("SELECT COUNT(*) FROM documents WHERE workspaceId = :workspaceId")
    suspend fun getDocumentCountForWorkspace(workspaceId: String): Int
}

@Dao
interface DocumentChunkDao {
    @Query("SELECT * FROM document_chunks WHERE workspaceId = :workspaceId")
    suspend fun getChunksByWorkspace(workspaceId: String): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks WHERE documentId = :documentId ORDER BY pageNumber ASC, slideNumber ASC, id ASC")
    suspend fun getChunksForDocument(documentId: String): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks WHERE text LIKE '%' || :query || '%' AND workspaceId = :workspaceId")
    suspend fun searchChunks(workspaceId: String, query: String): List<DocumentChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("DELETE FROM document_chunks WHERE documentId = :documentId")
    suspend fun deleteChunksForDocument(documentId: String)

    @Query("UPDATE document_chunks SET workspaceId = :newWorkspaceId WHERE documentId = :documentId")
    suspend fun updateChunkWorkspaces(documentId: String, newWorkspaceId: String)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE workspaceId = :workspaceId ORDER BY timestamp ASC")
    fun getMessages(workspaceId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE workspaceId = :workspaceId")
    suspend fun clearHistory(workspaceId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllHistory()
}

@Dao
interface QuizDao {
    @Query("SELECT * FROM quizzes WHERE workspaceId = :workspaceId ORDER BY createdAt DESC")
    fun getQuizzes(workspaceId: String): Flow<List<QuizEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: QuizEntity)
}

@Dao
interface CachedMaterialDao {
    @Query("SELECT * FROM cached_materials WHERE isPublished = 1 ORDER BY createdAt DESC")
    fun observePublished(): Flow<List<CachedMaterialEntity>>

    @Query("SELECT * FROM cached_materials WHERE materialId = :materialId LIMIT 1")
    suspend fun get(materialId: String): CachedMaterialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(materials: List<CachedMaterialEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(material: CachedMaterialEntity)
}

@Dao
interface MaterialDownloadDao {
    @Query("SELECT * FROM material_downloads WHERE ownerUid = :ownerUid ORDER BY updatedAt DESC")
    fun observeForUser(ownerUid: String): Flow<List<MaterialDownloadEntity>>

    @Query("SELECT * FROM material_downloads WHERE ownerUid = :ownerUid AND materialId = :materialId LIMIT 1")
    suspend fun get(ownerUid: String, materialId: String): MaterialDownloadEntity?

    @Query("SELECT * FROM material_downloads WHERE ownerUid = :ownerUid AND status = 'COMPLETE'")
    suspend fun getCompletedForUser(ownerUid: String): List<MaterialDownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(download: MaterialDownloadEntity)

    @Query("DELETE FROM material_downloads WHERE ownerUid = :ownerUid AND materialId = :materialId")
    suspend fun delete(ownerUid: String, materialId: String)
}

@Dao
interface StudentMaterialStateDao {
    @Query("SELECT * FROM student_material_state WHERE ownerUid = :ownerUid")
    fun observeForUser(ownerUid: String): Flow<List<StudentMaterialStateEntity>>

    @Query("SELECT * FROM student_material_state WHERE ownerUid = :ownerUid AND materialId = :materialId LIMIT 1")
    suspend fun get(ownerUid: String, materialId: String): StudentMaterialStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: StudentMaterialStateEntity)
}

@Dao
interface PendingMaterialSyncDao {
    @Query("SELECT * FROM pending_material_sync WHERE ownerUid = :ownerUid ORDER BY updatedAt ASC")
    fun observePending(ownerUid: String): Flow<List<PendingMaterialSyncEntity>>

    @Query("SELECT * FROM pending_material_sync WHERE ownerUid = :ownerUid ORDER BY updatedAt ASC")
    suspend fun getPending(ownerUid: String): List<PendingMaterialSyncEntity>

    @Query("SELECT * FROM pending_material_sync WHERE ownerUid = :ownerUid AND materialId = :materialId LIMIT 1")
    suspend fun get(ownerUid: String, materialId: String): PendingMaterialSyncEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pending: PendingMaterialSyncEntity)

    @Query("DELETE FROM pending_material_sync WHERE ownerUid = :ownerUid AND materialId = :materialId AND updatedAt = :updatedAt")
    suspend fun deleteIfUnchanged(ownerUid: String, materialId: String, updatedAt: Long)

    @Query("UPDATE pending_material_sync SET retryCount = retryCount + 1 WHERE ownerUid = :ownerUid AND materialId = :materialId")
    suspend fun incrementRetry(ownerUid: String, materialId: String)
}

@Dao
interface DocumentEmbeddingDao {
    @Query("SELECT * FROM document_embeddings WHERE workspaceId = :workspaceId AND modelIdentifier = :modelIdentifier")
    suspend fun getEmbeddingsByWorkspace(workspaceId: String, modelIdentifier: String): List<DocumentEmbeddingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmbeddings(embeddings: List<DocumentEmbeddingEntity>)

    @Query("DELETE FROM document_embeddings WHERE documentId = :documentId")
    suspend fun deleteEmbeddingsForDocument(documentId: String)

    @Query("UPDATE document_embeddings SET workspaceId = :newWorkspaceId WHERE documentId = :documentId")
    suspend fun updateEmbeddingWorkspaces(documentId: String, newWorkspaceId: String)
}

@Dao
interface TopicAttemptDao {
    @Query("SELECT * FROM topic_attempts WHERE ownerUid = :ownerUid AND workspaceId = :workspaceId")
    suspend fun getAttemptsForWorkspace(ownerUid: String, workspaceId: String): List<TopicAttemptEntity>

    @Query("SELECT * FROM topic_attempts WHERE ownerUid = :ownerUid AND workspaceId = :workspaceId AND documentId = :documentId AND topicName = :topicName ORDER BY timestamp ASC")
    suspend fun getAttemptsForTopic(ownerUid: String, workspaceId: String, documentId: String, topicName: String): List<TopicAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempt(attempt: TopicAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttempts(attempts: List<TopicAttemptEntity>)

    @Query("UPDATE topic_attempts SET workspaceId = :newWorkspaceId WHERE documentId = :documentId")
    suspend fun updateTopicAttemptWorkspaces(documentId: String, newWorkspaceId: String)
}

data class WorkspaceFocusTotalRow(
    val workspaceId: String,
    val totalFocusedSeconds: Int,
    val sessionCount: Int
)

@Dao
interface StudySessionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSession(session: StudySessionEntity): Long

    @Query("SELECT * FROM study_sessions WHERE ownerUid = :ownerUid ORDER BY endedAtMillis DESC LIMIT :limit")
    fun observeRecentSessions(ownerUid: String, limit: Int = 50): Flow<List<StudySessionEntity>>

    @Query(
        """
        SELECT * FROM study_sessions
        WHERE ownerUid = :ownerUid AND mode = 'FOCUS' AND status = 'COMPLETED'
        ORDER BY endedAtMillis DESC
        """
    )
    fun observeCompletedFocusSessions(ownerUid: String): Flow<List<StudySessionEntity>>

    @Query(
        """
        SELECT * FROM study_sessions
        WHERE ownerUid = :ownerUid AND mode = 'FOCUS' AND endedAtMillis >= :sinceMillis
        ORDER BY endedAtMillis DESC
        """
    )
    fun observeFocusSessionsSince(ownerUid: String, sinceMillis: Long): Flow<List<StudySessionEntity>>

    @Query(
        """
        SELECT workspaceId,
               COALESCE(SUM(actualDurationSeconds), 0) AS totalFocusedSeconds,
               COUNT(*) AS sessionCount
        FROM study_sessions
        WHERE ownerUid = :ownerUid AND mode = 'FOCUS'
        GROUP BY workspaceId
        """
    )
    fun observeWorkspaceFocusTotals(ownerUid: String): Flow<List<WorkspaceFocusTotalRow>>

    @Query("SELECT * FROM study_sessions WHERE ownerUid = :ownerUid AND id = :sessionId LIMIT 1")
    suspend fun getSessionById(ownerUid: String, sessionId: String): StudySessionEntity?

    @Query("SELECT * FROM study_sessions WHERE ownerUid = :ownerUid ORDER BY endedAtMillis DESC")
    suspend fun getAllSessionsForUser(ownerUid: String): List<StudySessionEntity>

    @Query(
        """
        SELECT COALESCE(SUM(actualDurationSeconds), 0)
        FROM study_sessions
        WHERE ownerUid = :ownerUid AND workspaceId = :workspaceId AND mode = 'FOCUS'
        """
    )
    suspend fun getTotalFocusedSecondsForWorkspace(ownerUid: String, workspaceId: String): Int

    @Query("DELETE FROM study_sessions WHERE ownerUid = :ownerUid AND id = :sessionId")
    suspend fun deleteSession(ownerUid: String, sessionId: String)
}


