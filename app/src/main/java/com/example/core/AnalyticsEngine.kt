package com.example.core

data class TopicPerformance(
    val topic: String,
    val correctCount: Int,
    val totalCount: Int,
    val classification: TopicClassification,
    val recommendation: String
) {
    val accuracyPercent: Int get() = if (totalCount == 0) 0 else (correctCount * 100) / totalCount
}

enum class TopicClassification(val label: String) {
    STRONG("Strong"),
    IMPROVING("Improving"),
    NEEDS_PRACTICE("Needs Practice")
}

object AnalyticsEngine {
    fun analyzeTopics(topicStats: List<TopicStat>): List<TopicPerformance> {
        return topicStats.map { stat ->
            val percent = stat.percent
            val classification = when {
                percent >= 80 -> TopicClassification.STRONG
                percent >= 60 -> TopicClassification.IMPROVING
                else -> TopicClassification.NEEDS_PRACTICE
            }
            val recommendation = when (classification) {
                TopicClassification.STRONG -> "Mastered! Maintain spaced repetition review."
                TopicClassification.IMPROVING -> "Good progress. Review lecture notes to reinforce."
                TopicClassification.NEEDS_PRACTICE -> "Needs practice. Generate a targeted quiz or ask AI Tutor."
            }
            TopicPerformance(
                topic = stat.topic,
                correctCount = stat.correct,
                totalCount = stat.total,
                classification = classification,
                recommendation = recommendation
            )
        }.sortedBy { it.accuracyPercent }
    }
}
