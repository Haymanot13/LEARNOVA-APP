package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.db.DocumentChunkEntity
import com.example.data.db.DocumentEntity
import com.example.data.db.LearnovaDatabase
import com.example.data.db.WorkspaceEntity
import com.example.data.db.AnsweredQuestionEntity
import com.example.core.WeaknessCalculator
import com.example.core.TopicWeakness
import com.google.firebase.auth.FirebaseAuth
import com.example.model.ChatMessage
import com.example.model.Citation
import com.example.model.CloudProviderConfig
import com.example.model.Document
import com.example.model.DocumentChunk
import com.example.model.InferenceMode
import com.example.model.MessageSender
import com.example.model.Quiz
import com.example.model.QuizAttempt
import com.example.model.QuizQuestion
import com.example.model.Workspace
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.example.core.TopicWeaknessEngine
import com.example.core.TopicWeaknessItem
import com.example.data.db.TopicAttemptEntity
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class LearnovaRepository(context: Context) {

    private val appContext = context.applicationContext

    private val db = LearnovaDatabase.getDatabase(context)
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _inferenceMode = MutableStateFlow(InferenceMode.ON_DEVICE)
    val inferenceMode: StateFlow<InferenceMode> = _inferenceMode.asStateFlow()

    private val _currentWorkspaceId = MutableStateFlow("")
    val currentWorkspaceId: StateFlow<String> = _currentWorkspaceId.asStateFlow()

    private val _cloudProviderConfig = MutableStateFlow(CloudProviderConfig())
    val cloudProviderConfig: StateFlow<CloudProviderConfig> = _cloudProviderConfig.asStateFlow()

    private val prefs = appContext.getSharedPreferences("learnova_ai_prefs", Context.MODE_PRIVATE)

    private val _requiresOnlinePermission = MutableStateFlow(false)
    val requiresOnlinePermission: StateFlow<Boolean> = _requiresOnlinePermission.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _hasGrantedOnlinePermission = MutableStateFlow(
        prefs.getBoolean("has_granted_online_permission", false)
    )
    val hasGrantedOnlinePermission: StateFlow<Boolean> = _hasGrantedOnlinePermission.asStateFlow()

    private var lastPendingUserText: String? = null
    private var lastPendingTargetDocIds: List<String> = emptyList()

    fun grantOnlinePermission(granted: Boolean) {
        prefs.edit().putBoolean("has_granted_online_permission", granted).apply()
        _hasGrantedOnlinePermission.value = granted
        _requiresOnlinePermission.value = false
        if (granted) {
            val pendingText = lastPendingUserText
            val pendingDocs = lastPendingTargetDocIds
            if (!pendingText.isNullOrBlank()) {
                lastPendingUserText = null
                lastPendingTargetDocIds = emptyList()
                sendMessage(pendingText, pendingDocs)
            }
        } else {
            setInferenceMode(InferenceMode.ON_DEVICE)
        }
    }

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _activeQuiz = MutableStateFlow<Quiz?>(null)
    val activeQuiz: StateFlow<Quiz?> = _activeQuiz.asStateFlow()

    private val _lastQuizAttempt = MutableStateFlow<QuizAttempt?>(null)
    val lastQuizAttempt: StateFlow<QuizAttempt?> = _lastQuizAttempt.asStateFlow()

    init {
        scope.launch {
            seedInitialDataIfEmpty()
            val wsList = db.workspaceDao().getAllWorkspacesSync()
            if (wsList.isNotEmpty()) {
                setCurrentWorkspace(wsList.first().id)
            } else {
                createNewChat()
            }
        }
    }

    fun setInferenceMode(mode: InferenceMode) {
        _inferenceMode.value = mode
    }

    fun setCurrentWorkspace(id: String) {
        _currentWorkspaceId.value = id
        loadMessagesForWorkspace(id)
    }

    fun updateCloudConfig(config: CloudProviderConfig) {
        _cloudProviderConfig.value = config
    }

    val workspaces: Flow<List<Workspace>> = db.workspaceDao().getAllWorkspaces().map { list ->
        list.map { it.toDomain() }
    }

    fun getDocuments(workspaceId: String): Flow<List<Document>> {
        return db.documentDao().getDocumentsByWorkspace(workspaceId).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getDocumentChunks(documentId: String): List<DocumentChunk> {
        return db.documentChunkDao().getChunksForDocument(documentId).map { it.toDomain() }
    }

    private var messagesJob: kotlinx.coroutines.Job? = null

    private fun loadMessagesForWorkspace(workspaceId: String) {
        messagesJob?.cancel()
        if (workspaceId.isBlank()) {
            _chatMessages.value = emptyList()
            return
        }
        messagesJob = scope.launch {
            db.chatMessageDao().getMessages(workspaceId).collect { entities ->
                _chatMessages.value = entities.map { it.toChatMessageDomain() }
            }
        }
    }

    suspend fun deleteCurrentChat(workspaceId: String) {
        db.chatMessageDao().clearHistory(workspaceId)
    }

    suspend fun renameChat(workspaceId: String, newTitle: String) {
        val existing = db.workspaceDao().getWorkspaceById(workspaceId)
        if (existing != null) {
            db.workspaceDao().insertWorkspace(existing.copy(title = newTitle))
        }
    }

    suspend fun createNewChat(): String {
        val wsId = "ws_${System.currentTimeMillis()}"
        val defaultWs = WorkspaceEntity(
            id = wsId,
            title = "New AI Chat",
            courseCode = "AI-101",
            category = "AI Tutor",
            description = "New conversation session with AI Tutor",
            documentCount = 0,
            flashcardCount = 0,
            quizCount = 0,
            lastStudied = "Just now",
            isPinned = false
        )
        db.workspaceDao().insertWorkspace(defaultWs)
        setCurrentWorkspace(wsId)
        return wsId
    }

    suspend fun clearAllChatHistory() {
        db.chatMessageDao().clearAllHistory()
        _chatMessages.value = emptyList()
    }

    fun sendMessage(userText: String, targetDocIds: List<String> = emptyList()) {
        val workspaceId = _currentWorkspaceId.value
        android.util.Log.d("LearnovaAI", "1. sendMessage tapped: workspaceId=$workspaceId, mode=${_inferenceMode.value}")
        
        val currentTimestamp = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
        val userMsg = ChatMessage(
            id = "msg_${System.currentTimeMillis()}_u",
            workspaceId = workspaceId,
            sender = MessageSender.USER,
            content = userText,
            timestamp = currentTimestamp
        )

        scope.launch {
            _isGenerating.value = true
            try {
                db.chatMessageDao().insertMessage(userMsg.toEntity())

                val chunkEntities = db.documentChunkDao().getChunksByWorkspace(workspaceId)
                val domainChunks = chunkEntities.map { it.toDomain() }
                val (retrievedContext, retrievedCitations) = com.example.ai.RAGEngine.retrieveGroundedContext(
                    query = userText,
                    workspaceId = workspaceId,
                    chunks = domainChunks,
                    topK = 4,
                    targetDocumentIds = targetDocIds
                )

                android.util.Log.d("LearnovaAI", "4. Retrieved RAG context length: ${retrievedContext.length}, citations count: ${retrievedCitations.size}")

                val answerText: String
                val finalCitations: List<Citation>
                val modelNameUsed: String
                var isZeroEgressVal = true

                val currentMode = _inferenceMode.value
                android.util.Log.d("LearnovaAI", "2. InferenceMode active: $currentMode")

                val previousConversation = _chatMessages.value.takeLast(6).joinToString("\n") {
                    "${it.sender}: ${it.content}"
                }

                when (currentMode) {
                    InferenceMode.NOTES_ONLY -> {
                        if (retrievedContext.isBlank()) {
                            answerText = "Based on your uploaded lecture materials, this topic is not covered in the current notes. Please select the correct chapter or upload the relevant lecture slides."
                            modelNameUsed = "Notes Only RAG (Strict Abstention)"
                            finalCitations = emptyList()
                        } else {
                            answerText = buildStructuredTutorExplanation(userText, retrievedContext, previousConversation)
                            finalCitations = retrievedCitations
                            modelNameUsed = "Notes Only RAG"
                        }
                        isZeroEgressVal = true
                    }
                    InferenceMode.ON_DEVICE -> {
                        if (retrievedContext.isBlank()) {
                            answerText = "Based on your uploaded lecture materials, this topic is not covered in the current notes. Please select the correct chapter or upload the relevant lecture slides."
                            modelNameUsed = "On-Device RAG (Strict Abstention)"
                            finalCitations = emptyList()
                        } else {
                            val engine = com.example.ai.runtime.StandardLocalAIEngine()
                            val ready = runCatching {
                                engine.initialize(com.example.ai.runtime.LocalModelConfig("needle3", "path"))
                            }.getOrDefault(false)

                            if (ready) {
                                val prompt = "User Question: $userText\nPrevious Context: $previousConversation\nLecture Notes:\n$retrievedContext"
                                answerText = runCatching { engine.generate(prompt, retrievedContext) }.getOrElse {
                                    "On-device AI model encountered an error during generation."
                                }
                                finalCitations = retrievedCitations
                                modelNameUsed = "Needle3 On-Device AI"
                            } else {
                                answerText = "On-device AI model weights are not installed or ready. Please download Needle3 in Model Manager or switch to Online AI."
                                modelNameUsed = "On-Device Model Not Ready"
                                finalCitations = emptyList()
                            }
                        }
                        isZeroEgressVal = true
                    }
                    InferenceMode.CLOUD -> {
                        val isOnline = com.example.data.offline.ConnectivityObserver(appContext).isOnline
                        android.util.Log.d("LearnovaAI", "3. Online check: isOnline=$isOnline")
                        if (!isOnline) {
                            answerText = "You are currently offline. Online AI requires an internet connection. Please check your network or switch to On-device / Notes only mode."
                            modelNameUsed = "Offline Notice"
                            finalCitations = emptyList()
                            isZeroEgressVal = true
                        } else if (!_hasGrantedOnlinePermission.value) {
                            android.util.Log.d("LearnovaAI", "3a. Permission check: granted=false (Prompting dialog)")
                            lastPendingUserText = userText
                            lastPendingTargetDocIds = targetDocIds
                            _requiresOnlinePermission.value = true
                            answerText = "Permission required. Please allow Online AI access in the dialog to send your question and slide passages to Gemini."
                            modelNameUsed = "Permission Pending"
                            finalCitations = emptyList()
                            isZeroEgressVal = false
                        } else {
                            android.util.Log.d("LearnovaAI", "3b. Permission check: granted=true. Verifying App Check token...")
                            try {
                                com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getAppCheckToken(false)
                                    .addOnSuccessListener { tokenResult ->
                                        android.util.Log.d("LearnovaAI", "App Check token exchange success (token length=${tokenResult.token.length})")
                                    }
                                    .addOnFailureListener { e ->
                                        android.util.Log.e("LearnovaAI", "App Check token exchange failed: ${e.message}")
                                    }
                            } catch (e: Exception) {
                                android.util.Log.e("LearnovaAI", "App Check inspection exception: ${e.message}")
                            }

                            val rawModelName = "gemini-3.5-flash-lite"
                            val modelName = canonicalizeModelName(rawModelName)
                            android.util.Log.d("LearnovaAI", "4. Cloud model config: rawModelName='$rawModelName', modelName='$modelName'")

                            val prompt = if (retrievedContext.isNotBlank()) {
                                """
Answer the student's question strictly using only the provided lecture slides and their slide numbers. Use simple English. If the answer is not contained in the provided slides, state clearly that the answer is not present in the slides.

Student Question: $userText

Provided Lecture Slides (with slide numbers):
$retrievedContext
                                """.trimIndent()
                            } else {
                                """
Answer the student's academic question in simple English as a helpful AI Tutor.

Student Question: $userText
                                """.trimIndent()
                            }

                            var cloudAnswer: String? = null
                            var cloudErrorMsg: String? = null
                            try {
                                android.util.Log.d("LearnovaAI", "5. Request started: rawModelName='$rawModelName', modelName='$modelName'")
                                val generativeModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(modelName = modelName)
                                val startTime = System.currentTimeMillis()
                                val response = kotlinx.coroutines.withTimeoutOrNull(90_000L) {
                                    generativeModel.generateContent(prompt)
                                }
                                val durationSec = (System.currentTimeMillis() - startTime) / 1000.0
                                if (response == null) {
                                    android.util.Log.e("LearnovaAI", "7. Cloud request timed out after ${durationSec}s")
                                    throw java.util.concurrent.TimeoutException("Gemini API request timed out after 90 seconds.")
                                }
                                cloudAnswer = response.text
                                android.util.Log.d("LearnovaAI", "6. Response received in ${durationSec}s: textLength=${cloudAnswer?.length ?: 0}")
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) {
                                    throw e
                                }
                                android.util.Log.e("LearnovaAI", "7. Cloud request exception (${e.javaClass.name}): ${e.message}", e)
                                val msg = e.message ?: ""
                                cloudErrorMsg = when {
                                    e is java.util.concurrent.TimeoutException || msg.contains("timed out") ->
                                        "The AI is taking too long. Please try again."
                                    msg.contains("404") || msg.contains("not found") || msg.contains("Model") ->
                                        "Online AI model error: The requested model ($modelName) was not found or is not supported."
                                    msg.contains("403") || msg.contains("AppCheck") || msg.contains("Permission denied") || msg.contains("App Check") ->
                                        "Online AI setup or App Check verification failed (403 Permission Denied / unregistered debug token)."
                                    msg.contains("429") || msg.contains("quota") || msg.contains("Rate limit") || msg.contains("RESOURCE_EXHAUSTED") ->
                                        "Online AI rate limit or free tier quota exceeded."
                                    msg.contains("host") || msg.contains("network") || msg.contains("Socket") || e is java.io.IOException ->
                                        "You are currently offline or network request timed out. Please check your internet connection."
                                    else ->
                                        if (com.aistudio.learnova.academic.BuildConfig.DEBUG) {
                                            "Online AI Error [DEBUG]: ${e.javaClass.name}: ${msg}"
                                        } else {
                                            "Online AI error: Please check your setup or switch to on-device mode."
                                        }
                                }
                            }

                            if (!cloudAnswer.isNullOrBlank()) {
                                answerText = cloudAnswer!!
                                finalCitations = retrievedCitations
                                modelNameUsed = "Online AI ($modelName)"
                                isZeroEgressVal = false
                            } else {
                                answerText = cloudErrorMsg ?: "Online AI request failed. Please check your connection or App Check setup."
                                modelNameUsed = "Online AI (Error)"
                                finalCitations = emptyList()
                                isZeroEgressVal = false
                            }
                        }
                    }
                }

                val aiMsg = ChatMessage(
                    id = "msg_${System.currentTimeMillis()}_a",
                    workspaceId = workspaceId,
                    sender = MessageSender.ASSISTANT,
                    content = answerText,
                    timestamp = currentTimestamp,
                    modelName = modelNameUsed,
                    isZeroEgress = isZeroEgressVal,
                    citations = finalCitations
                )
                db.chatMessageDao().insertMessage(aiMsg.toEntity())
                android.util.Log.d("LearnovaAI", "8. Reply saved to Room db for workspaceId=$workspaceId")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    throw e
                }
                android.util.Log.e("LearnovaAI", "Unhandled exception in sendMessage coroutine", e)
            } finally {
                _isGenerating.value = false
            }
        }
    }

    private fun deduplicateSentences(text: String): String {
        val paragraphs = text.split("\n\n")
        val seenSentences = mutableSetOf<String>()
        val cleanedParagraphs = mutableListOf<String>()

        for (paragraph in paragraphs) {
            val sentences = paragraph.split(Regex("(?<=[.!?])\\s+"))
            val uniqueSentences = mutableListOf<String>()
            for (sentence in sentences) {
                val trimmed = sentence.trim()
                if (trimmed.isNotBlank()) {
                    val normalized = trimmed.lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9]"), "")
                    if (normalized.length < 5 || seenSentences.add(normalized)) {
                        uniqueSentences.add(trimmed)
                    }
                }
            }
            if (uniqueSentences.isNotEmpty()) {
                cleanedParagraphs.add(uniqueSentences.joinToString(" "))
            }
        }
        return cleanedParagraphs.joinToString("\n\n")
    }

    private fun cleanMathFormatting(text: String): String {
        val noMathSymbols = text
            .replace(Regex("""\$\$?"""), "")
            .replace(Regex("""\*\*"""), "")
            .replace(Regex("""\\text\{([^}]+)\}"""), "$1")
            .replace(Regex("""\\frac\{([^}]+)\}\{([^}]+)\}"""), "($1) / ($2)")
            .replace(Regex("""\\[a-zA-Z]+"""), "")
        return deduplicateSentences(noMathSymbols)
    }

    private fun buildStructuredTutorExplanation(_question: String, context: String, _history: String): String {
        val cleanedContext = cleanMathFormatting(context)
        val wordLimitContext = cleanedContext.split(Regex("\\s+")).take(120).joinToString(" ")
        return """
$wordLimitContext

(Referenced from lecture slides)
        """.trimIndent()
    }

    suspend fun explainTopic(workspaceId: String, topic: String): String {
        val chunkEntities = db.documentChunkDao().getChunksByWorkspace(workspaceId)
        val domainChunks = chunkEntities.map { it.toDomain() }
        if (domainChunks.isEmpty()) {
            return "No lecture materials found in this course workspace. Please upload lecture notes or PDFs to generate an explanation."
        }
        val (retrievedContext, _) = com.example.ai.RAGEngine.retrieveGroundedContext(topic, workspaceId, domainChunks)
        if (retrievedContext.isBlank()) {
            return "This specific topic was not found in your uploaded notes for this course."
        }
        return buildStructuredTutorExplanation(topic, retrievedContext, "")
    }

    suspend fun summarizeWorkspace(workspaceId: String): String {
        val documents = db.documentDao().getDocumentsByWorkspace(workspaceId).first()
        val chunkEntities = db.documentChunkDao().getChunksByWorkspace(workspaceId)
        if (documents.isEmpty() && chunkEntities.isEmpty()) {
            return "No documents uploaded in this course workspace yet."
        }
        val sb = StringBuilder()
        sb.append("# Course Study Summary\n\n")
        sb.append("**Documents in this course**: ")
        sb.append(documents.joinToString(", ") { doc: DocumentEntity -> doc.title })
        sb.append("\n\n## Key Concepts & Excerpts:\n\n")
        val sampleChunks = chunkEntities.take(8)
        for (chunk in sampleChunks) {
            sb.append("### ").append(chunk.heading.ifBlank { chunk.documentTitle }).append(" (Page/Slide ").append(chunk.pageNumber).append(")\n")
            sb.append(chunk.text.take(300)).append("...\n\n")
        }
        sb.append("### 💡 High-Yield Takeaway\nReview the core definitions and problem-solving steps above to prepare effectively for upcoming assessments.")
        return sb.toString()
    }

    fun sendMessageWithAttachment(
        userText: String,
        attachment: AttachmentReadResult.Success
    ) {
        if (attachment.content.isBlank() || AttachmentTextReader.containsBinaryCharacters(attachment.content)) {
            val workspaceId = _currentWorkspaceId.value
            val errorMsg = ChatMessage(
                id = "msg_${System.currentTimeMillis()}_err",
                workspaceId = workspaceId,
                sender = MessageSender.ASSISTANT,
                content = "Could not process '${attachment.fileName}'. The file appears empty or contains unreadable binary content.",
                timestamp = "09:42 AM",
                modelName = "Notes Only RAG",
                isZeroEgress = true
            )
            _chatMessages.value = _chatMessages.value + errorMsg
            return
        }

        val workspaceId = _currentWorkspaceId.value
        val trimmedText = userText.trim()
        val displayContent = if (trimmedText.isBlank()) {
            "📎 ${attachment.fileName}"
        } else {
            "$trimmedText\n\n📎 ${attachment.fileName}"
        }
        val userMsg = ChatMessage(
            id = "msg_${System.currentTimeMillis()}_u",
            workspaceId = workspaceId,
            sender = MessageSender.USER,
            content = displayContent,
            timestamp = "09:42 AM"
        )

        scope.launch {
            db.chatMessageDao().insertMessage(userMsg.toEntity())
            val importedDoc = importDocument(
                workspaceId = workspaceId,
                title = attachment.title,
                content = attachment.content,
                fileType = attachment.fileType,
                fileName = attachment.fileName
            )

            val chunkEntities = db.documentChunkDao().getChunksByWorkspace(workspaceId)
            val domainChunks = chunkEntities.map { it.toDomain() }

            val (retrievedContext, retrievedCitations) = if (trimmedText.isNotBlank()) {
                com.example.ai.RAGEngine.retrieveGroundedContext(trimmedText, workspaceId, domainChunks, topK = 4, targetDocumentIds = listOf(importedDoc.id))
            } else {
                val docChunks = domainChunks.filter { it.documentId == importedDoc.id }.take(3)
                val citations = docChunks.map { chunk ->
                    Citation(
                        id = chunk.id,
                        documentTitle = chunk.documentTitle,
                        slideNumber = chunk.slideNumber,
                        pageNumber = chunk.pageNumber,
                        excerpt = chunk.text.take(160) + if (chunk.text.length > 160) "..." else ""
                    )
                }
                docChunks.joinToString("\n\n") { it.text } to citations
            }

            val answerText: String
            val finalCitations: List<Citation>
            if (retrievedContext.isNotBlank()) {
                val prefix = if (trimmedText.isNotBlank()) {
                    "Based on your course materials (including ${attachment.fileName}):"
                } else {
                    "Added '${attachment.fileName}' to your workspace notes. Key excerpt:"
                }
                answerText = "$prefix\n\n$retrievedContext"
                finalCitations = retrievedCitations
            } else {
                answerText = "Added '${attachment.fileName}' to your workspace notes, but this specific question was not found in the material."
                finalCitations = emptyList()
            }

            val aiMsg = ChatMessage(
                id = "msg_${System.currentTimeMillis()}_a",
                workspaceId = workspaceId,
                sender = MessageSender.ASSISTANT,
                content = answerText,
                timestamp = "09:42 AM",
                modelName = "Notes Only RAG",
                isZeroEgress = true,
                citations = finalCitations
            )
            db.chatMessageDao().insertMessage(aiMsg.toEntity())
        }
    }

    suspend fun importDocument(
        workspaceId: String,
        title: String,
        content: String,
        fileType: String = "PDF",
        fileName: String = "$title.pdf",
        localFilePath: String = "",
        fileSizeBytes: Long = 0L,
        chapterNumber: Int = 1
    ): Document {
        val targetWsId = workspaceId.ifBlank {
            throw IllegalArgumentException("An existing course must be selected to upload materials.")
        }
        if (_currentWorkspaceId.value.isBlank()) {
            _currentWorkspaceId.value = targetWsId
        }

        val docId = "doc_${System.currentTimeMillis()}"
        android.util.Log.d("LearnovaAI", "2. Database document ID: $docId, fileName: $fileName, course/workspaceId: $targetWsId")
        android.util.Log.d("LearnovaAI", "3. Extracted text preview: ${content.take(300)}")
        val normalized = com.example.core.TextPipeline.normalize(content)
        val fullContent = if (normalized.isBlank()) content else normalized
        val chunks = com.example.ai.RAGEngine.chunkDocumentText(
            docId = docId,
            workspaceId = targetWsId,
            docTitle = fileName,
            fullText = fullContent,
            chunkSizeTokens = 180,
            overlapTokens = 30
        )

        val sizeFormatted = if (fileSizeBytes > 0L) {
            formatBytes(fileSizeBytes)
        } else {
            String.format(java.util.Locale.US, "%.1f KB", (content.length * 2) / 1024.0)
        }

        val docEntity = DocumentEntity(
            id = docId,
            workspaceId = targetWsId,
            title = title,
            fileName = fileName,
            fileType = fileType.uppercase(),
            pageCount = (chunks.maxOfOrNull { it.pageNumber } ?: 1).coerceAtLeast(1),
            fileSizeFormatted = sizeFormatted,
            isVectorized = true,
            createdAt = "Just now",
            excerpt = content.take(160) + if (content.length > 160) "..." else "",
            localFilePath = localFilePath,
            fileSizeBytes = if (fileSizeBytes > 0L) fileSizeBytes else (content.length * 2L),
            chapterNumber = chapterNumber
        )

        val chunkEntities = chunks.map { c ->
            DocumentChunkEntity(
                id = c.id,
                documentId = c.documentId,
                workspaceId = c.workspaceId,
                documentTitle = c.documentTitle,
                pageNumber = c.pageNumber,
                slideNumber = c.slideNumber,
                heading = c.heading,
                text = c.text,
                tokenCount = c.tokenCount
            )
        }

        db.documentDao().insertDocument(docEntity)
        if (chunkEntities.isNotEmpty()) {
            db.documentChunkDao().insertChunks(chunkEntities)
        }
        db.workspaceDao().incrementDocumentCount(targetWsId, "Imported $title • Just now")

        return Document(
            id = docEntity.id,
            workspaceId = docEntity.workspaceId,
            title = docEntity.title,
            fileName = docEntity.fileName,
            fileType = docEntity.fileType,
            pageCount = docEntity.pageCount,
            fileSizeFormatted = docEntity.fileSizeFormatted,
            isVectorized = docEntity.isVectorized,
            createdAt = docEntity.createdAt,
            excerpt = docEntity.excerpt,
            localFilePath = docEntity.localFilePath,
            fileSizeBytes = docEntity.fileSizeBytes,
            chapterNumber = docEntity.chapterNumber
        )
    }

    suspend fun createWorkspace(
        title: String,
        courseCode: String,
        category: String,
        description: String,
        academicYear: String = "2026",
        semester: String = "Semester II"
    ): Workspace {
        val wsId = "ws_${System.currentTimeMillis()}"
        val entity = WorkspaceEntity(
            id = wsId,
            title = title,
            courseCode = courseCode,
            category = category,
            description = description,
            documentCount = 0,
            flashcardCount = 0,
            quizCount = 0,
            lastStudied = "Created just now",
            isPinned = true,
            academicYear = academicYear,
            semester = semester
        )
        db.workspaceDao().insertWorkspace(entity)
        return Workspace(
            id = entity.id,
            title = entity.title,
            courseCode = entity.courseCode,
            category = entity.category,
            description = entity.description,
            documentCount = 0,
            flashcardCount = 0,
            quizCount = 0,
            lastStudied = entity.lastStudied,
            isPinned = entity.isPinned,
            academicYear = entity.academicYear,
            semester = entity.semester
        )
    }

    suspend fun updateWorkspace(
        workspaceId: String,
        title: String,
        courseCode: String,
        category: String,
        description: String,
        academicYear: String = "2026",
        semester: String = "Semester II"
    ) {
        val existing = db.workspaceDao().getWorkspaceById(workspaceId)
        if (existing != null) {
            val updated = existing.copy(
                title = title,
                courseCode = courseCode,
                category = category,
                description = description,
                academicYear = academicYear,
                semester = semester
            )
            db.workspaceDao().insertWorkspace(updated)
        }
    }

    suspend fun deleteWorkspace(workspaceId: String) {
        val allWs = db.workspaceDao().getAllWorkspacesSync().filter { it.id != workspaceId }
        val targetWsId = allWs.firstOrNull()?.id ?: ""
        if (targetWsId.isNotBlank()) {
            db.documentDao().moveDocumentsToWorkspace(workspaceId, targetWsId)
        }
        db.workspaceDao().deleteWorkspace(workspaceId)
    }

    suspend fun deleteDocument(documentId: String) {
        runCatching {
            val doc = db.documentDao().getDocumentById(documentId)
            if (doc != null && doc.localFilePath.isNotBlank()) {
                val file = java.io.File(doc.localFilePath)
                if (file.exists()) file.delete()
            }
        }
        db.documentDao().deleteDocument(documentId)
        db.documentChunkDao().deleteChunksForDocument(documentId)
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun generateQuiz(topic: String, count: Int, difficulty: String): Quiz {
        val wsId = _currentWorkspaceId.value
        var questions: List<QuizQuestion> = emptyList()

        val chunkEntities = runCatching {
            kotlinx.coroutines.runBlocking { db.documentChunkDao().getChunksByWorkspace(wsId) }
        }.getOrNull() ?: emptyList()

        if (chunkEntities.isNotEmpty()) {
            val domainChunks = chunkEntities.map { it.toDomain() }
            questions = com.example.core.QuizGenerator.generate(domainChunks, count, difficulty)
        }

        val quiz = Quiz(
            id = "quiz_${System.currentTimeMillis()}",
            workspaceId = wsId,
            title = if (topic.isBlank()) "Active Recall Practice" else topic,
            topic = topic,
            difficulty = difficulty,
            questionCount = questions.size,
            questions = questions,
            createdAt = "Just now"
        )
        _activeQuiz.value = quiz
        return quiz
    }

    fun setActiveQuiz(quiz: Quiz) {
        _activeQuiz.value = quiz
    }

    fun submitQuizAnswers(quizId: String, selectedAnswers: Map<Int, Int>) {
        val currentQuiz = _activeQuiz.value ?: return
        val wsId = _currentWorkspaceId.value
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: "local_student"
        var correctCount = 0
        val attemptEntities = mutableListOf<TopicAttemptEntity>()
        val currentTime = System.currentTimeMillis()

        for ((idx, selected) in selectedAnswers) {
            val q = currentQuiz.questions.getOrNull(idx)
            if (q != null) {
                val isCorrect = q.correctIndex == selected
                if (isCorrect) correctCount++
                val docId = q.documentId.ifBlank { "legacy_doc" }
                val topicName = TopicWeaknessEngine.normalizeTopic(q.topicName.ifBlank { "General" })
                attemptEntities.add(
                    TopicAttemptEntity(
                        id = "att_${UUID.randomUUID()}",
                        ownerUid = userId,
                        workspaceId = wsId,
                        documentId = docId,
                        topicName = topicName,
                        isCorrect = isCorrect,
                        timestamp = currentTime + idx
                    )
                )
            }
        }

        scope.launch {
            if (attemptEntities.isNotEmpty() && wsId.isNotBlank()) {
                db.topicAttemptDao().insertAttempts(attemptEntities)
            }
        }

        val score = if (currentQuiz.questions.isNotEmpty()) (correctCount * 100) / currentQuiz.questions.size else 80
        val attempt = QuizAttempt(
            quizId = quizId,
            score = correctCount,
            total = currentQuiz.questions.size,
            timeSpentFormatted = "14m 20s",
            pacingFormatted = "1m 26s",
            citationsValidPercent = 100,
            answers = selectedAnswers
        )
        _lastQuizAttempt.value = attempt
        _activeQuiz.value = currentQuiz.copy(lastScorePercent = score)

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            scope.launch {
                val answeredEntities = currentQuiz.questions.mapIndexed { idx, q ->
                    val selected = selectedAnswers[idx] ?: -1
                    val isCorrect = (selected == q.correctIndex)
                    val rawTopic = currentQuiz.topic.ifBlank { currentQuiz.title.ifBlank { "General" } }
                    val cleanTopic = if (rawTopic.equals("Passage", ignoreCase = true)) "General" else rawTopic
                    val pageNum = q.slideCitation.let { citation ->
                        val digits = citation.filter { it.isDigit() }
                        digits.toIntOrNull() ?: 1
                    }

                    AnsweredQuestionEntity(
                        id = "ans_${System.currentTimeMillis()}_${idx}_${java.util.UUID.randomUUID()}",
                        ownerUid = uid,
                        workspaceId = wsId,
                        topic = cleanTopic,
                        pageNumber = pageNum,
                        isCorrect = isCorrect,
                        timestamp = System.currentTimeMillis(),
                        questionText = q.questionText
                    )
                }
                db.answeredQuestionDao().insertAnsweredQuestions(answeredEntities)
            }
        }
    }

    suspend fun getWeakTopics(workspaceId: String): List<TopicWeakness> {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return emptyList()
        val entities = db.answeredQuestionDao().getAnsweredQuestions(uid, workspaceId)
        val records = entities.map { 
            WeaknessCalculator.AnswerRecord(
                topic = it.topic,
                isCorrect = it.isCorrect,
                timestamp = it.timestamp,
                pageNumber = it.pageNumber
            )
        }
        val chunks = db.documentChunkDao().getChunksByWorkspace(workspaceId)
        val knownTopics = chunks.map { 
            val h = it.heading
            if (h.isBlank() || h.equals("Passage", ignoreCase = true)) "General" else h
        }.toSet()
        return WeaknessCalculator.calculateWeakness(records, knownTopics)
    }

    suspend fun getWeakTopicsForCurrentWorkspace(): List<TopicWeaknessItem> {
        val wsId = _currentWorkspaceId.value
        if (wsId.isBlank()) return emptyList()
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: "local_student"

        val docs = db.documentDao().getDocumentsByWorkspace(wsId).first()
        val chunks = db.documentChunkDao().getChunksByWorkspace(wsId)
        val docTitleMap = docs.associate { it.id to it.title }

        val topicKeys = mutableSetOf<Pair<String, String>>()
        for (chunk in chunks) {
            val docId = chunk.documentId.ifBlank { "legacy_doc" }
            val topic = TopicWeaknessEngine.normalizeTopic(chunk.heading)
            topicKeys.add(docId to topic)
        }

        val items = mutableListOf<TopicWeaknessItem>()
        for ((docId, topicName) in topicKeys) {
            val attempts = db.topicAttemptDao().getAttemptsForTopic(userId, wsId, docId, topicName)
            val isCorrectList = attempts.map { it.isCorrect }
            val weakness = TopicWeaknessEngine.calculateWeakness(isCorrectList)
            val docTitle = docTitleMap[docId] ?: "Study Material"
            items.add(
                TopicWeaknessItem(
                    documentId = docId,
                    documentTitle = docTitle,
                    topicName = topicName,
                    weakness = weakness,
                    attemptCount = attempts.size,
                    lastAttemptTimestamp = attempts.lastOrNull()?.timestamp ?: 0L
                )
            )
        }

        return items.sortedByDescending { it.weakness }
    }

    suspend fun getPlannerTopicsForCurrentWorkspace(defaultMinutesPerTopic: Int = 30): List<com.example.planner.PlannerTopic> {
        val weakItems = getWeakTopicsForCurrentWorkspace()
        if (weakItems.isEmpty()) {
            return listOf(com.example.planner.PlannerTopic(name = "General Study", weakness = 1.0, minutesLeft = 60))
        }
        return weakItems.map { item ->
            com.example.planner.PlannerTopic(
                name = "${item.documentTitle}: ${item.topicName}",
                weakness = item.weakness,
                minutesLeft = if (item.attemptCount == 0) defaultMinutesPerTopic else (item.weakness * defaultMinutesPerTopic).toInt().coerceAtLeast(15)
            )
        }
    }

    private suspend fun seedInitialDataIfEmpty() {
        // No automatic demo data seeding for real student accounts
    }

    private fun WorkspaceEntity.toDomain() = Workspace(
        id = id,
        title = title,
        courseCode = courseCode,
        category = category,
        description = description,
        documentCount = documentCount,
        flashcardCount = flashcardCount,
        quizCount = quizCount,
        lastStudied = lastStudied,
        isPinned = isPinned,
        sourceCoordinates = emptyList(),
        academicYear = academicYear,
        semester = semester
    )

    private fun DocumentEntity.toDomain() = Document(
        id = id,
        workspaceId = workspaceId,
        title = title,
        fileName = fileName,
        fileType = fileType,
        pageCount = pageCount,
        fileSizeFormatted = fileSizeFormatted,
        isVectorized = isVectorized,
        createdAt = createdAt,
        excerpt = excerpt,
        localFilePath = localFilePath,
        fileSizeBytes = fileSizeBytes,
        chapterNumber = chapterNumber,
        fileCategory = fileCategory
    )

    suspend fun moveDocument(documentId: String, newWorkspaceId: String) {
        db.withTransaction {
            db.documentDao().updateDocumentWorkspace(documentId, newWorkspaceId)
            db.documentChunkDao().updateChunkWorkspaces(documentId, newWorkspaceId)
            db.documentEmbeddingDao().updateEmbeddingWorkspaces(documentId, newWorkspaceId)
            db.topicAttemptDao().updateTopicAttemptWorkspaces(documentId, newWorkspaceId)
        }
    }

    suspend fun updateDocumentCategory(documentId: String, category: String) {
        db.documentDao().updateDocumentCategory(documentId, category)
    }

    suspend fun updateDocumentTitle(documentId: String, newTitle: String) {
        db.documentDao().updateDocumentTitle(documentId, newTitle)
    }

    suspend fun deleteDocumentCompletely(documentId: String) {
        val doc = db.documentDao().getDocumentById(documentId)
        if (doc != null && doc.localFilePath.isNotBlank()) {
            try {
                val file = java.io.File(doc.localFilePath)
                if (file.exists()) {
                    file.delete()
                }
            } catch (_: Exception) {}
        }
        db.withTransaction {
            db.documentChunkDao().deleteChunksForDocument(documentId)
            db.documentEmbeddingDao().deleteEmbeddingsForDocument(documentId)
            db.documentDao().deleteDocument(documentId)
        }
    }

    fun getLastSelectedYear(ownerUid: String): String {
        return prefs.getString("last_year_$ownerUid", "Unsorted") ?: "Unsorted"
    }

    fun setLastSelectedYear(ownerUid: String, year: String) {
        prefs.edit().putString("last_year_$ownerUid", year).apply()
    }

    fun getLastSelectedSemester(ownerUid: String): String {
        return prefs.getString("last_semester_$ownerUid", "Unsorted") ?: "Unsorted"
    }

    fun setLastSelectedSemester(ownerUid: String, semester: String) {
        prefs.edit().putString("last_semester_$ownerUid", semester).apply()
    }

    private fun DocumentChunkEntity.toDomain() = DocumentChunk(
        id = id,
        documentId = documentId,
        workspaceId = workspaceId,
        documentTitle = documentTitle,
        pageNumber = pageNumber,
        slideNumber = slideNumber,
        heading = heading,
        text = text,
        tokenCount = tokenCount
    )

    private fun com.example.data.db.ChatMessageEntity.toChatMessageDomain() = ChatMessage(
        id = id,
        workspaceId = workspaceId,
        sender = runCatching { MessageSender.valueOf(sender) }.getOrDefault(MessageSender.USER),
        content = content,
        timestamp = timestamp,
        modelName = modelName,
        isZeroEgress = isZeroEgress,
        citations = emptyList()
    )

    private fun ChatMessage.toEntity() = com.example.data.db.ChatMessageEntity(
        id = id,
        workspaceId = workspaceId,
        sender = sender.name,
        content = content,
        timestamp = timestamp,
        modelName = modelName,
        isZeroEgress = isZeroEgress
    )

    private fun canonicalizeModelName(input: String): String {
        val trimmed = input.trim().lowercase()
        return when {
            trimmed.contains("3.5") || trimmed.contains("lite") -> "gemini-3.5-flash-lite"
            trimmed.contains("3.8") -> "gemini-3.8-flash"
            trimmed.contains("2.5") -> "gemini-2.5-flash"
            trimmed.contains("2.0") -> "gemini-2.0-flash"
            trimmed.contains("1.5") -> "gemini-1.5-flash"
            trimmed.startsWith("gemini") -> trimmed.replace(" ", "-")
            else -> "gemini-3.5-flash-lite"
        }
    }
}
