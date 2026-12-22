package com.example.ai.runtime

import kotlinx.coroutines.flow.Flow

data class LocalModelConfig(
    val modelId: String,
    val modelPath: String,
    val maxTokens: Int = 512,
    val temperature: Float = 0.7f
)

sealed class InferenceStatus {
    object Idle : InferenceStatus()
    object Loading : InferenceStatus()
    object Ready : InferenceStatus()
    data class Generating(val partialText: String) : InferenceStatus()
    data class Error(val message: String) : InferenceStatus()
    object Released : InferenceStatus()
}

interface LocalAIEngine {
    suspend fun initialize(config: LocalModelConfig): Boolean
    suspend fun generate(prompt: String, context: String): String
    fun generateStream(prompt: String, context: String): Flow<String>
    suspend fun cancel()
    suspend fun release()
    fun getStatus(): InferenceStatus
}
