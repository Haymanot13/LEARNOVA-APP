package com.example.core

import kotlin.math.pow

data class TopicWeakness(
    val topicName: String,
    val weakness: Double, // 0.083 to 0.917 (or 0.0 to 1.0)
    val attemptCount: Int,
    val primaryPageNumber: Int
)

object WeaknessCalculator {
    data class AnswerRecord(
        val topic: String,
        val isCorrect: Boolean,
        val timestamp: Long,
        val pageNumber: Int,
        val documentId: String = ""
    )

    fun calculateWeakness(
        answers: List<AnswerRecord>,
        allKnownTopics: Set<String> = emptySet(),
        defaultWeaknessWhenUntested: Double = 1.0
    ): List<TopicWeakness> {
        val normalizedAnswers = answers.map { ans ->
            val cleanTopic = if (ans.topic.isBlank() || ans.topic.equals("Passage", ignoreCase = true)) "General" else ans.topic
            val cleanPage = if (ans.pageNumber <= 0) 1 else ans.pageNumber
            ans.copy(topic = cleanTopic, pageNumber = cleanPage)
        }

        val grouped = normalizedAnswers.groupBy { it.topic }
        val topicsToProcess = (grouped.keys + allKnownTopics.map {
            if (it.isBlank() || it.equals("Passage", ignoreCase = true)) "General" else it
        }).distinct()

        return topicsToProcess.map { topicName ->
            val topicAnswers = grouped[topicName].orEmpty().sortedByDescending { it.timestamp }
            val attemptCount = topicAnswers.size

            if (attemptCount == 0) {
                TopicWeakness(topicName, defaultWeaknessWhenUntested, 0, 1)
            } else {
                var weightedErrorSum = 0.0
                var weightSum = 0.0

                topicAnswers.forEachIndexed { index, ans ->
                    val weight = 0.8.pow(index.toDouble())
                    val errorValue = if (ans.isCorrect) 0.0 else 1.0
                    weightedErrorSum += errorValue * weight
                    weightSum += weight
                }

                // K = 1, prior = 0.5 smoothing
                val k = 1.0
                val prior = 0.5
                val smoothedWeakness = (weightedErrorSum + k * prior) / (weightSum + k)

                val primaryPage = topicAnswers.firstOrNull()?.pageNumber ?: 1

                TopicWeakness(
                    topicName = topicName,
                    weakness = smoothedWeakness.coerceIn(0.083, 0.917),
                    attemptCount = attemptCount,
                    primaryPageNumber = primaryPage
                )
            }
        }.sortedByDescending { it.weakness }
    }
}
