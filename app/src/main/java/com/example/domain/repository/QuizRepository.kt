package com.example.domain.repository

import com.example.model.Quiz
import kotlinx.coroutines.flow.Flow

interface QuizRepository {
    fun getQuizzesForWorkspace(workspaceId: String): Flow<List<Quiz>>
    suspend fun getQuizById(quizId: String): Quiz?
    suspend fun saveQuiz(quiz: Quiz)
    suspend fun updateQuizScore(quizId: String, scorePercent: Int)
}
