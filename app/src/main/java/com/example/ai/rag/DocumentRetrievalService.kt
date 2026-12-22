package com.example.ai.rag

import com.example.ai.embedding.EmbeddingProvider
import com.example.core.Bm25Retriever
import com.example.model.Citation
import com.example.model.DocumentChunk
import kotlin.math.sqrt

data class RetrievalResult(
    val chunk: DocumentChunk,
    val score: Double,
    val citation: Citation
)

class DocumentRetrievalService(
    private val embeddingProvider: EmbeddingProvider
) {
    /**
     * Computes cosine similarity between two float vectors.
     */
    fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Double {
        if (v1.size != v2.size || v1.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in v1.indices) {
            dot += v1[i] * v2[i]
            normA += v1[i] * v1[i]
            normB += v2[i] * v2[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 0.0) dot / denom else 0.0
    }

    /**
     * Performs hybrid retrieval combining semantic vector similarity and BM25 keyword scoring.
     */
    suspend fun retrieve(
        query: String,
        workspaceId: String,
        chunks: List<DocumentChunk>,
        chunkEmbeddings: Map<String, FloatArray>,
        topK: Int = 4
    ): List<RetrievalResult> {
        val filtered = chunks.filter { it.workspaceId == workspaceId }
        if (filtered.isEmpty() || query.isBlank()) return emptyList()

        val queryEmbedding = embeddingProvider.generateEmbedding(query)

        val semanticScores = filtered.associate { chunk ->
            val emb = chunkEmbeddings[chunk.id]
            val score = if (emb != null) cosineSimilarity(queryEmbedding, emb) else 0.0
            chunk.id to score
        }

        val bm25Results = Bm25Retriever.search(query, filtered, topK = filtered.size)
        val maxBm25 = bm25Results.maxOfOrNull { it.score }?.takeIf { it > 0.0 } ?: 1.0
        val bm25Scores = bm25Results.associate { it.chunk.id to (it.score / maxBm25) }

        val combined = filtered.map { chunk ->
            val sem = semanticScores[chunk.id] ?: 0.0
            val kw = bm25Scores[chunk.id] ?: 0.0
            val hybridScore = (0.6 * sem) + (0.4 * kw)
            chunk to hybridScore
        }.sortedByDescending { it.second }.take(topK).filter { it.second > 0.0 }

        return combined.map { (chunk, score) ->
            RetrievalResult(
                chunk = chunk,
                score = score,
                citation = Citation(
                    id = chunk.id,
                    documentTitle = chunk.documentTitle,
                    slideNumber = chunk.slideNumber,
                    pageNumber = chunk.pageNumber,
                    excerpt = chunk.text.take(160) + if (chunk.text.length > 160) "..." else ""
                )
            )
        }
    }
}
