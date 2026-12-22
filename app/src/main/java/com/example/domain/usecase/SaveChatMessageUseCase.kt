package com.example.domain.usecase

import com.example.domain.repository.ChatRepository
import com.example.model.ChatMessage

class SaveChatMessageUseCase(private val chatRepository: ChatRepository) {
    suspend operator fun invoke(message: ChatMessage) {
        chatRepository.saveMessage(message)
    }
}
