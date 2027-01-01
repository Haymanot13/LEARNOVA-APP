package com.example.model

enum class InferenceMode(val label: String, val badge: String, val description: String) {
    NOTES_ONLY(
        "Notes only",
        "From your notes",
        "Works offline. Answers are retrieved passages from your documents. No language model is used."
    ),
    ON_DEVICE(
        "On-device AI",
        "On-device model",
        "Uses a language model on this phone after a real model file is downloaded and loaded."
    ),
    CLOUD(
        "Online AI",
        "Cloud model",
        "Sends the question and the cited passages to Gemini only after you allow it."
    )
}

data class Workspace(
    val id: String,
    val title: String,
    val courseCode: String,
    val category: String,
    val description: String,
    val documentCount: Int,
    val flashcardCount: Int,
    val quizCount: Int,
    val lastStudied: String,
    val lastStudiedPage: String = "",
    val isPinned: Boolean = true,
    val sourceCoordinates: List<String> = emptyList(),
    val academicYear: String = "2026",
    val semester: String = "Semester II"
)

data class Document(
    val id: String,
    val workspaceId: String,
    val title: String,
    val fileName: String,
    val fileType: String,
    val pageCount: Int,
    val fileSizeFormatted: String,
    val isVectorized: Boolean,
    val createdAt: String,
    val excerpt: String = "",
    val localFilePath: String = "",
    val fileSizeBytes: Long = 0L,
    val chapterNumber: Int = 1,
    val fileCategory: String = "Unsorted"
)

data class DocumentChunk(
    val id: String,
    val documentId: String,
    val workspaceId: String,
    val documentTitle: String,
    val pageNumber: Int,
    val slideNumber: Int,
    val heading: String,
    val text: String,
    val tokenCount: Int
)

data class Citation(
    val id: String,
    val documentTitle: String,
    val slideNumber: Int,
    val pageNumber: Int,
    val excerpt: String
)

data class ChatMessage(
    val id: String,
    val workspaceId: String,
    val sender: MessageSender,
    val content: String,
    val timestamp: String,
    val modelName: String = "Notes Only",
    val isZeroEgress: Boolean = true,
    val citations: List<Citation> = emptyList()
)

enum class MessageSender {
    USER, ASSISTANT, SYSTEM
}

data class Quiz(
    val id: String,
    val workspaceId: String,
    val title: String,
    val topic: String,
    val difficulty: String,
    val questionCount: Int,
    val questions: List<QuizQuestion>,
    val createdAt: String,
    val lastScorePercent: Int? = null,
    val durationFormatted: String = "14m 20s"
)

data class QuizQuestion(
    val id: String,
    val questionIndex: Int,
    val questionType: String,
    val questionText: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val slideCitation: String,
    val subtreeDiagram: String? = null,
    val userSelectedIndex: Int? = null,
    val documentId: String = "",
    val chunkId: String = "",
    val topicName: String = ""
)

data class QuizAttempt(
    val quizId: String,
    val score: Int,
    val total: Int,
    val timeSpentFormatted: String,
    val pacingFormatted: String,
    val citationsValidPercent: Int,
    val answers: Map<Int, Int>
)

enum class ModelStatus {
    INSTALLED_READY,
    DOWNLOADING,
    AVAILABLE_TO_DOWNLOAD,
    INCOMPATIBLE
}

data class ModelCatalogItem(
    val id: String,
    val name: String,
    val publisher: String,
    val repo: String,
    val tag: String,
    val weightSizeFormatted: String,
    val ramFootprintFormatted: String,
    val status: ModelStatus,
    val downloadProgressPercent: Int = 0,
    val downloadSpeedFormatted: String = "",
    val description: String,
    val compatibleChips: String,
    val capabilities: List<String>,
    val requiresMinRamGb: Float = 1.8f
)

data class ExportOptions(
    val targetArtifactTitle: String,
    val format: String,
    val includeGroundedCitations: Boolean = true,
    val includeAnswerKey: Boolean = true,
    val includeLatexMath: Boolean = true,
    val includeUniversityCover: Boolean = true,
    val includeSpacedRepetitionTags: Boolean = false,
    val targetFileName: String = "Learnova_Study_Guide.pdf"
)

data class CloudProviderConfig(
    val providerName: String = "gemini-3.8-flash",
    val apiKey: String = "",
    val customEndpoint: String = "",
    val isConnected: Boolean = true
)
