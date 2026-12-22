package com.example.domain.repository

import com.example.model.ChatMessage
import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    fun getMessagesForWorkspace(workspaceId: String): Flow<List<ChatMessage>>
    suspend fun saveMessage(message: ChatMessage)
    suspend fun clearMessages(workspaceId: String)
}
