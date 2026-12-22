package com.example.core.document

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.db.DocumentEntity
import com.example.data.db.LearnovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DocumentProcessingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val uriString = inputData.getString(KEY_URI) ?: return@withContext Result.failure()
        val documentId = inputData.getString(KEY_DOC_ID) ?: return@withContext Result.failure()
        val workspaceId = inputData.getString(KEY_WORKSPACE_ID) ?: return@withContext Result.failure()
        val titleHint = inputData.getString(KEY_TITLE) ?: "Imported Document"

        try {
            setProgress(workDataOf(KEY_PROGRESS to 10))
            val uri = Uri.parse(uriString)
            val parsed = PdfParsingEngine.parsePdf(applicationContext, uri, titleHint)

            setProgress(workDataOf(KEY_PROGRESS to 50))
            val normalizedText = DocumentTextProcessor.normalize(parsed.fullText)
            val metadata = DocumentMetadataExtractor.extract(parsed.title, normalizedText)

            setProgress(workDataOf(KEY_PROGRESS to 80))
            val chunkCount = DocumentIndexManager.indexParsedDocument(
                context = applicationContext,
                documentId = documentId,
                workspaceId = workspaceId,
                documentTitle = metadata.title,
                fullText = normalizedText
            )

            val db = LearnovaDatabase.getDatabase(applicationContext)
            val docEntity = DocumentEntity(
                id = documentId,
                workspaceId = workspaceId,
                title = metadata.title,
                fileName = titleHint,
                fileType = "PDF",
                pageCount = parsed.pageCount,
                fileSizeFormatted = "${(normalizedText.length / 1024).coerceAtLeast(1)} KB",
                isVectorized = true,
                createdAt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
                excerpt = normalizedText.take(160)
            )
            db.documentDao().insertDocument(docEntity)
            db.workspaceDao().incrementDocumentCount(workspaceId, SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()))

            setProgress(workDataOf(KEY_PROGRESS to 100))
            Result.success(workDataOf(KEY_CHUNKS_INDEXED to chunkCount))
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Unknown parsing error")))
        }
    }

    companion object {
        const val KEY_URI = "key_uri"
        const val KEY_DOC_ID = "key_doc_id"
        const val KEY_WORKSPACE_ID = "key_workspace_id"
        const val KEY_TITLE = "key_title"
        const val KEY_PROGRESS = "key_progress"
        const val KEY_CHUNKS_INDEXED = "key_chunks_indexed"
        const val KEY_ERROR = "key_error"
    }
}
