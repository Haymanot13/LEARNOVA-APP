package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workspaces")
data class WorkspaceEntity(
    @PrimaryKey val id: String,
    val title: String,
    val courseCode: String,
    val category: String,
    val description: String,
    val documentCount: Int,
    val flashcardCount: Int,
    val quizCount: Int,
    val lastStudied: String,
    val isPinned: Boolean,
    val academicYear: String = "2026",
    val semester: String = "Semester II"
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val workspaceId: String,
    val title: String,
    val fileName: String,
    val fileType: String,
    val pageCount: Int,
    val fileSizeFormatted: String,
    val isVectorized: Boolean,
    val createdAt: String,
    val excerpt: String,
    val localFilePath: String = "",
    val fileSizeBytes: Long = 0L,
    val chapterNumber: Int = 1,
    val isBookmarked: Boolean = false
)

@Entity(tableName = "document_chunks")
data class DocumentChunkEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val workspaceId: String,
    val documentTitle: String,
    val pageNumber: Int,
    val slideNumber: Int,
    val heading: String,
    val text: String,
    val tokenCount: Int
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val workspaceId: String,
    val sender: String,
    val content: String,
    val timestamp: String,
    val modelName: String,
    val isZeroEgress: Boolean
)

@Entity(tableName = "quizzes")
data class QuizEntity(
    @PrimaryKey val id: String,
    val workspaceId: String,
    val title: String,
    val topic: String,
    val difficulty: String,
    val questionCount: Int,
    val createdAt: String,
    val lastScorePercent: Int?
)

@Entity(tableName = "cached_materials")
data class CachedMaterialEntity(
    @PrimaryKey val materialId: String,
    val title: String,
    val description: String,
    val departmentId: String,
    val departmentName: String,
    val courseId: String,
    val courseName: String,
    val academicYear: String,
    val semester: String,
    val fileName: String,
    val fileType: String,
    val fileSize: Long,
    val storagePath: String,
    val uploadedBy: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isPublished: Boolean,
    val cachedAt: Long
)

@Entity(tableName = "material_downloads", primaryKeys = ["ownerUid", "materialId"])
data class MaterialDownloadEntity(
    val ownerUid: String,
    val materialId: String,
    val status: String,
    val localFilePath: String?,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val downloadedAt: Long?,
    val updatedAt: Long,
    val errorMessage: String?
)

@Entity(tableName = "student_material_state", primaryKeys = ["ownerUid", "materialId"])
data class StudentMaterialStateEntity(
    val ownerUid: String,
    val materialId: String,
    val isFavorite: Boolean,
    val lastPage: Int,
    val readingProgress: Float,
    val localUpdatedAt: Long,
    val serverUpdatedAt: Long
)

@Entity(tableName = "pending_material_sync", primaryKeys = ["ownerUid", "materialId"])
data class PendingMaterialSyncEntity(
    val ownerUid: String,
    val materialId: String,
    val isFavorite: Boolean,
    val lastPage: Int,
    val readingProgress: Float,
    val updatedAt: Long,
    val retryCount: Int
)

@Entity(tableName = "document_embeddings", primaryKeys = ["chunkId", "modelIdentifier"])
data class DocumentEmbeddingEntity(
    val chunkId: String,
    val documentId: String,
    val workspaceId: String,
    val modelIdentifier: String,
    val dimensions: Int,
    val embeddingVector: ByteArray
)

@Entity(tableName = "answered_questions")
data class AnsweredQuestionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val workspaceId: String,
    val topic: String,
    val pageNumber: Int,
    val isCorrect: Boolean,
    val timestamp: Long,
    val questionText: String
)

@Entity(tableName = "topic_attempts", primaryKeys = ["id"])
data class TopicAttemptEntity(
    val id: String,
    val ownerUid: String,
    val workspaceId: String,
    val documentId: String,
    val topicName: String,
    val isCorrect: Boolean,
    val timestamp: Long
)

@Entity(
    tableName = "study_sessions",
    indices = [
        Index(value = ["ownerUid", "startedAtMillis"]),
        Index(value = ["ownerUid", "workspaceId"])
    ]
)
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val workspaceId: String,
    val topicName: String,
    val mode: String,
    val plannedDurationSeconds: Int,
    val actualDurationSeconds: Int,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val status: String,
    val cycleIndex: Int,
    val notes: String = ""
)
