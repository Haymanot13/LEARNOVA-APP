package com.example.domain.usecase

import com.example.core.QuizGenerator
import com.example.model.DocumentChunk
import com.example.model.Quiz
import java.util.UUID

class GenerateQuizUseCase {
    operator fun invoke(
        workspaceId: String,
        title: String,
        topic: String,
        difficulty: String,
        chunks: List<DocumentChunk>,
        count: Int = 3
    ): Quiz {
        val questions = QuizGenerator.generate(chunks, count, difficulty)
        return Quiz(
            id = "quiz_${UUID.randomUUID()}",
            workspaceId = workspaceId,
            title = title,
            topic = topic,
            difficulty = difficulty,
            questionCount = questions.size,
            questions = questions,
            createdAt = "Just now"
        )
    }
}
