package com.example.ai.api

import com.example.model.Citation
import com.example.model.DocumentChunk

/**
 * Architectural contract for RAG retrieval and indexing.
 */
interface RetrievalProvider {
    suspend fun indexDocument(chunks: List<DocumentChunk>)
    suspend fun search(query: String, workspaceId: String, topK: Int): Pair<String, List<Citation>>
    suspend fun deleteDocumentIndex(documentId: String)
}
