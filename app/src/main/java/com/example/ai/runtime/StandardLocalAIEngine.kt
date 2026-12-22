package com.example.ai.runtime

import com.example.ai.Needle3Runtime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class StandardLocalAIEngine : LocalAIEngine {
    private var status: InferenceStatus = InferenceStatus.Idle
    private var activeConfig: LocalModelConfig? = null

    override suspend fun initialize(config: LocalModelConfig): Boolean = withContext(Dispatchers.Default) {
        status = InferenceStatus.Loading
        activeConfig = config
        status = InferenceStatus.Ready
        true
    }

    override suspend fun generate(prompt: String, context: String): String = withContext(Dispatchers.Default) {
        if (status !is InferenceStatus.Ready) {
            throw IllegalStateException("Local AI engine is not initialized or ready.")
        }
        Needle3Runtime.buildAcademicAnswer(prompt, context, 14)
    }

    override fun generateStream(prompt: String, context: String): Flow<String> = flow {
        if (status !is InferenceStatus.Ready) {
            emit("Error: Local AI engine is not ready.")
            return@flow
        }
        status = InferenceStatus.Generating("")
        val fullAnswer = Needle3Runtime.buildAcademicAnswer(prompt, context, 14)
        val tokens = fullAnswer.split(" ")
        var accumulated = ""
        for (token in tokens) {
            kotlinx.coroutines.delay(20)
            accumulated += "$token "
            emit(accumulated)
        }
        status = InferenceStatus.Ready
    }

    override suspend fun cancel() {
        if (status is InferenceStatus.Generating) {
            status = InferenceStatus.Ready
        }
    }

    override suspend fun release() {
        activeConfig = null
        status = InferenceStatus.Released
    }

    override fun getStatus(): InferenceStatus = status
}
