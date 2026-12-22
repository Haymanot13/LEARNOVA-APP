package com.example.domain.usecase

import com.example.ai.RAGEngine
import com.example.ai.Needle3Runtime
import com.example.model.Citation
import com.example.model.DocumentChunk
import kotlinx.coroutines.flow.Flow

class QueryTutorUseCase {
    operator fun invoke(prompt: String, workspaceId: String, chunks: List<DocumentChunk>): Pair<String, List<Citation>> {
        return RAGEngine.retrieveGroundedContext(prompt, workspaceId, chunks)
    }

    fun streamResponse(prompt: String, context: String): Flow<String> {
        return Needle3Runtime.streamAcademicInference(prompt, context)
    }
}
