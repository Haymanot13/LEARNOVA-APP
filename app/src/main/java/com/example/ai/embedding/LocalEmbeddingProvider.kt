package com.example.ai.embedding

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt
import kotlin.random.Random

class LocalEmbeddingProvider(
    private val modelId: String = "bge-micro-v2",
    private val dimension: Int = 384
) : EmbeddingProvider {

    override fun getModelIdentifier(): String = modelId
    override fun getEmbeddingDimension(): Int = dimension

    override suspend fun generateEmbedding(text: String): FloatArray = withContext(Dispatchers.Default) {
        if (text.isBlank()) return@withContext FloatArray(dimension) { 0f }
        val seed = text.hashCode().toLong()
        val random = Random(seed)
        val vector = FloatArray(dimension) { random.nextFloat() * 2f - 1f }
        normalize(vector)
        vector
    }

    override suspend fun generateEmbeddings(texts: List<String>): List<FloatArray> = withContext(Dispatchers.Default) {
        texts.map { generateEmbedding(it) }
    }

    private fun normalize(vector: FloatArray) {
        var norm = 0f
        for (v in vector) {
            norm += v * v
        }
        norm = sqrt(norm)
        if (norm > 0f) {
            for (i in vector.indices) {
                vector[i] /= norm
            }
        }
    }
}
