package com.example.domain.repository

import com.example.model.Document
import com.example.model.DocumentChunk
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun getDocumentsForWorkspace(workspaceId: String): Flow<List<Document>>
    suspend fun getChunksForWorkspace(workspaceId: String): List<DocumentChunk>
    suspend fun insertDocument(document: Document, chunks: List<DocumentChunk>)
    suspend fun deleteDocument(documentId: String)
}
