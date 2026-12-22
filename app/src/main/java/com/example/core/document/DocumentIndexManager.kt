package com.example.core.document

import android.content.Context
import com.example.data.db.DocumentChunkEntity
import com.example.data.db.LearnovaDatabase
import com.example.ai.RAGEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DocumentIndexManager {
    suspend fun indexParsedDocument(
        context: Context,
        documentId: String,
        workspaceId: String,
        documentTitle: String,
        fullText: String
    ): Int = withContext(Dispatchers.IO) {
        val db = LearnovaDatabase.getDatabase(context)
        val rawChunks = RAGEngine.chunkDocumentText(
            docId = documentId,
            workspaceId = workspaceId,
            docTitle = documentTitle,
            fullText = fullText
        )
        val entities = rawChunks.map { chunk ->
            DocumentChunkEntity(
                id = chunk.id,
                documentId = chunk.documentId,
                workspaceId = chunk.workspaceId,
                documentTitle = chunk.documentTitle,
                pageNumber = chunk.pageNumber,
                slideNumber = chunk.slideNumber,
                heading = chunk.heading,
                text = chunk.text,
                tokenCount = chunk.tokenCount
            )
        }
        db.documentChunkDao().insertChunks(entities)
        entities.size
    }
}
