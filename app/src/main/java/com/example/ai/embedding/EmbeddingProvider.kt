package com.example.ai.embedding

interface EmbeddingProvider {
    suspend fun generateEmbedding(text: String): FloatArray
    suspend fun generateEmbeddings(texts: List<String>): List<FloatArray>
    fun getModelIdentifier(): String
    fun getEmbeddingDimension(): Int
}
