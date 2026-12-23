package com.example.core

data class TopicWeaknessItem(
    val documentId: String,
    val documentTitle: String,
    val topicName: String,
    val weakness: Double,
    val attemptCount: Int,
    val lastAttemptTimestamp: Long
)

object TopicWeaknessEngine {
    private const val LAMBDA = 1.5
    private const val PRIOR_PROB = 0.5
    private const val PRIOR_WEIGHT = 2.0

    fun normalizeTopic(heading: String): String {
        val trimmed = heading.trim()
        if (trimmed.isBlank() || trimmed.equals("Passage", ignoreCase = true)) {
            return "General"
        }
        return trimmed
    }

    fun calculateWeakness(isCorrectList: List<Boolean>): Double {
        if (isCorrectList.isEmpty()) return 1.0
        val n = isCorrectList.size
        var weightedErrorSum = 0.0
        var totalWeight = 0.0

        for (i in 0 until n) {
            val weight = Math.pow(LAMBDA, i.toDouble())
            val error = if (isCorrectList[i]) 0.0 else 1.0
            weightedErrorSum += weight * error
            totalWeight += weight
        }

        val numerator = weightedErrorSum + (PRIOR_WEIGHT * PRIOR_PROB)
        val denominator = totalWeight + PRIOR_WEIGHT
        return (numerator / denominator).coerceIn(0.0, 1.0)
    }
}
