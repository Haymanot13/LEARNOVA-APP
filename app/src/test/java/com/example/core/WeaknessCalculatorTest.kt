package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeaknessCalculatorTest {

    @Test
    fun untestedTopicsDefaultToOne() {
        val results = WeaknessCalculator.calculateWeakness(
            answers = emptyList(),
            allKnownTopics = setOf("Algebra", "Calculus")
        )

        assertEquals(2, results.size)
        assertTrue(results.all { it.weakness == 1.0 })
        assertTrue(results.all { it.attemptCount == 0 })
    }

    @Test
    fun singleCorrectAnswerGivesZeroPointTwentyFive() {
        val answers = listOf(
            WeaknessCalculator.AnswerRecord(topic = "Math", isCorrect = true, timestamp = 1000L, pageNumber = 1)
        )
        val results = WeaknessCalculator.calculateWeakness(answers)
        val math = results.find { it.topicName == "Math" }

        assert(math != null)
        assertEquals(0.25, math!!.weakness, 0.001)
        assertEquals(1, math.attemptCount)
    }

    @Test
    fun singleIncorrectAnswerGivesZeroPointSeventyFive() {
        val answers = listOf(
            WeaknessCalculator.AnswerRecord(topic = "Physics", isCorrect = false, timestamp = 1000L, pageNumber = 2)
        )
        val results = WeaknessCalculator.calculateWeakness(answers)
        val physics = results.find { it.topicName == "Physics" }

        assert(physics != null)
        assertEquals(0.75, physics!!.weakness, 0.001)
        assertEquals(1, physics.attemptCount)
    }

    @Test
    fun allCorrectHistoryStaysWithinAchievableRange() {
        val now = 10000L
        val answers = (0..9).map { i ->
            WeaknessCalculator.AnswerRecord(topic = "MasteredTopic", isCorrect = true, timestamp = now - i * 100, pageNumber = 1)
        }
        val results = WeaknessCalculator.calculateWeakness(answers)
        val topic = results.find { it.topicName == "MasteredTopic" }

        assert(topic != null)
        assertTrue(topic!!.weakness >= 0.083 && topic.weakness <= 0.917)
    }

    @Test
    fun allWrongHistoryStaysWithinAchievableRange() {
        val now = 10000L
        val answers = (0..9).map { i ->
            WeaknessCalculator.AnswerRecord(topic = "WeakTopic", isCorrect = false, timestamp = now - i * 100, pageNumber = 1)
        }
        val results = WeaknessCalculator.calculateWeakness(answers)
        val topic = results.find { it.topicName == "WeakTopic" }

        assert(topic != null)
        assertTrue(topic!!.weakness >= 0.083 && topic.weakness <= 0.917)
    }

    @Test
    fun recentAttemptsHaveMoreWeight() {
        val now = 10000L
        val answers = listOf(
            WeaknessCalculator.AnswerRecord("TopicA", false, now, 1),
            WeaknessCalculator.AnswerRecord("TopicA", true, now - 1000, 1),
            WeaknessCalculator.AnswerRecord("TopicB", true, now, 2),
            WeaknessCalculator.AnswerRecord("TopicB", false, now - 1000, 2)
        )

        val results = WeaknessCalculator.calculateWeakness(answers)
        val weakA = results.find { it.topicName == "TopicA" }!!.weakness
        val weakB = results.find { it.topicName == "TopicB" }!!.weakness

        assertTrue(weakA > weakB)
    }

    @Test
    fun handlesBlankOrPassageAsGeneral() {
        val answers = listOf(
            WeaknessCalculator.AnswerRecord(topic = "Passage", isCorrect = false, timestamp = 1000L, pageNumber = 0),
            WeaknessCalculator.AnswerRecord(topic = "", isCorrect = true, timestamp = 2000L, pageNumber = -5)
        )
        val results = WeaknessCalculator.calculateWeakness(answers)
        assertEquals(1, results.size)
        assertEquals("General", results.first().topicName)
        assertEquals(1, results.first().primaryPageNumber)
    }
}
