package com.example.domain.repository

import com.example.model.Citation
import kotlinx.coroutines.flow.Flow

interface AiRepository {
    suspend fun queryTutor(prompt: String, workspaceId: String, chunks: List<com.example.model.DocumentChunk>): Pair<String, List<Citation>>
    fun streamTutorResponse(prompt: String, workspaceId: String, chunks: List<com.example.model.DocumentChunk>): Flow<String>
}
