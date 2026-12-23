@file:Suppress("unused")

package com.example.core

import com.example.model.DocumentChunk
import com.example.model.QuizQuestion
import kotlin.math.roundToInt

enum class ReviewGrade { AGAIN, HARD, GOOD, EASY }

data class Sm2Card(
    val ease: Double = 2.5,
    val repetitions: Int = 0,
    val intervalDays: Int = 0,
)

/**
 * Classic SM-2. Again maps to quality 1 (lapse). Hard, Good, and Easy map to 3, 4, and 5.
 * Intervals are whole days. Ease never drops below 1.3.
 */
object SM2Scheduler {
    fun review(card: Sm2Card, grade: ReviewGrade, todayEpochDay: Long): Pair<Sm2Card, Long> {
        val quality = when (grade) {
            ReviewGrade.AGAIN -> 1
            ReviewGrade.HARD -> 3
            ReviewGrade.GOOD -> 4
            ReviewGrade.EASY -> 5
        }
        val next = if (quality < 3) {
            card.copy(repetitions = 0, intervalDays = 1)
        } else {
            val interval = when (card.repetitions) {
                0 -> 1
                1 -> 6
                else -> (card.intervalDays * card.ease).roundToInt().coerceAtLeast(1)
            }
            val easeDelta = 0.1 - ((5 - quality) * (0.08 + ((5 - quality) * 0.02)))
            card.copy(
                repetitions = card.repetitions + 1,
                intervalDays = interval,
                ease = (card.ease + easeDelta).coerceAtLeast(1.3)
            )
        }
        return next to (todayEpochDay + next.intervalDays)
    }
}

object StreakCalculator {
    fun currentStreak(studyEpochDays: Set<Long>, todayEpochDay: Long): Int {
        var cursor = if (todayEpochDay in studyEpochDays) todayEpochDay else todayEpochDay - 1
        if (cursor !in studyEpochDays) return 0
        var streak = 0
        while (cursor in studyEpochDays) {
            streak++
            cursor--
        }
        return streak
    }
}

data class TopicStat(
    val topic: String,
    val correct: Int,
    val total: Int,
) {
    val percent: Int get() = if (total == 0) 0 else (correct * 100) / total
}

object QuizScoringEngine {
    fun score(correctIndexByQuestion: List<Int>, selectedIndexByQuestion: Map<Int, Int>): Pair<Int, Int> {
        var correct = 0
        for ((index, answer) in correctIndexByQuestion.withIndex()) {
            if (selectedIndexByQuestion[index] == answer) correct++
        }
        val percent = if (correctIndexByQuestion.isEmpty()) 0 else (correct * 100) / correctIndexByQuestion.size
        return correct to percent
    }
}

object WeakTopicAnalyzer {
    fun weakTopics(stats: List<TopicStat>, minimumQuestions: Int = 2, thresholdPercent: Int = 60): List<String> {
        return stats
            .filter { it.total >= minimumQuestions && it.percent < thresholdPercent }
            .sortedBy { it.percent }
            .map { stat ->
                "Your performance in ${stat.topic} is ${stat.percent}% across ${stat.total} questions. Review this chapter."
            }
    }
}

object QuizGenerator {

    fun generate(
        chunks: List<DocumentChunk>,
        count: Int,
        difficulty: String,
        questionTypes: List<String> = listOf("Multiple Choice", "True or false", "Scenario-based", "Application and problem-solving")
    ): List<QuizQuestion> {
        val validChunks = chunks.filter { it.text.length > 30 }
        val allSentences = validChunks.flatMap { chunk ->
            sentencesOf(chunk.text).map { sentence -> chunk to sentence }
        }.filter { (_, s) -> s.length in 25..300 }

        val wanted = count.coerceIn(1, 20)
        val questions = mutableListOf<QuizQuestion>()
        val pool = if (difficulty.equals("Hard", ignoreCase = true)) {
            allSentences.sortedByDescending { it.second.length }
        } else {
            allSentences.shuffled()
        }

        val targetSentences = pool.map { it.second }.distinct()

        for (i in 0 until wanted) {
            val (chunk, sentence) = if (pool.isNotEmpty()) pool[i % pool.size] else DocumentChunk("c", "d", "w", "Notes", 1, 1, "Topic", "Core concept.", 5) to "Core concept."

            val distractors = targetSentences.filter { it != sentence && it.length > 20 }.shuffled().take(3)
            val fullOptions = (distractors + sentence).shuffled()
            val correctIdx = fullOptions.indexOf(sentence)

            val qType = questionTypes[i % questionTypes.size]

            val questionText = when (qType) {
                "Multiple Choice" -> "According to '${chunk.documentTitle}' (Page/Slide ${chunk.pageNumber}), which statement correctly explains ${chunk.heading.ifBlank { "this core principle" }}?"
                "Scenario Analysis" -> "In analyzing the lecture scenario described on page ${chunk.pageNumber} under '${chunk.heading.ifBlank { chunk.documentTitle }}', which conclusion is valid?"
                "Concept Understanding" -> "What is the primary significance of the following principle from your notes: \"${sentence.take(70)}...\"?"
                else -> "When applying the concepts from '${chunk.documentTitle}' (Slide ${chunk.pageNumber}), how does the concept described function in practice?"
            }

            val finalOptions = if (fullOptions.size >= 4) fullOptions else listOf(sentence, "Alternative theoretical model", "Deprecated approach", "Independent concept")
            val finalCorrect = if (correctIdx >= 0) correctIdx else 0

            questions.add(
                QuizQuestion(
                    id = "q_${i}_${System.currentTimeMillis()}",
                    questionIndex = i,
                    questionType = qType,
                    questionText = questionText,
                    options = finalOptions,
                    correctIndex = finalCorrect,
                    explanation = "Explanation: $sentence (Grounded in ${chunk.documentTitle}, Page/Slide ${chunk.pageNumber}).",
                    slideCitation = "${chunk.documentTitle} p.${chunk.pageNumber}",
                    documentId = chunk.documentId,
                    chunkId = chunk.id,
                    topicName = TopicWeaknessEngine.normalizeTopic(chunk.heading)
                )
            )
        }
        return questions
    }

    private fun sentencesOf(text: String): List<String> {
        return text.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length > 20 }
    }
}
