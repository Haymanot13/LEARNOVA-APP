package com.example.focus.intelligence

enum class PostFocusActionType {
    GENERATE_QUIZ,
    REVIEW_FLASHCARDS,
    READ_DOCUMENT,
    TAKE_BREAK
}

data class PostFocusAction(
    val type: PostFocusActionType,
    val title: String,
    val description: String,
    val targetTopicName: String,
    val targetWorkspaceId: String
)

data class FocusRecommendation(
    val recommendedWorkspaceId: String,
    val recommendedTopicName: String,
    val recommendedDurationMinutes: Int,
    val weaknessScore: Double?,
    val explanation: String,
    val suggestedPostFocusAction: PostFocusAction?
)
