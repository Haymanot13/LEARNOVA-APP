package com.example.ai.api

/**
 * Architectural contract for on-device vector embedding generation (e.g., BGE-Micro).
 */
interface EmbeddingProvider {
    suspend fun initialize(): Boolean
    suspend fun embed(text: String): FloatArray
    suspend fun embedBatch(texts: List<String>): List<FloatArray>
    suspend fun release()
}
