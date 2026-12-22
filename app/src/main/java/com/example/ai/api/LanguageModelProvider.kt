package com.example.ai.api

import kotlinx.coroutines.flow.Flow

/**
 * Architectural contract for on-device or cloud language model inference providers.
 */
interface LanguageModelProvider {
    suspend fun initialize(): Boolean
    suspend fun generate(prompt: String, context: String): String
    fun stream(prompt: String, context: String): Flow<String>
    suspend fun cancel()
    suspend fun release()
    fun getModelInfo(): Map<String, Any>
}
