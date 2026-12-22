package com.example

import com.example.ai.RAGEngine
import com.example.core.QuizGenerator
import com.example.core.SM2Scheduler
import com.example.core.ReviewGrade
import com.example.core.Sm2Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuizAndFlashcardTest {

    @Test
    fun testQuizGenerationFromRealLectureChunks() {
        val fullText = """
            Slide 1: Operating Systems Synchronization.
            A semaphore is a synchronization variable that takes non-negative integer values and supports two atomic operations: wait and signal.
            Mutex provides mutual exclusion to critical sections, ensuring only one thread executes at a time.
        """.trimIndent()

        val chunks = RAGEngine.chunkDocumentText("doc_os", "cs-210", "OS_Slides.pdf", fullText, 20, 5)
        val questions = QuizGenerator.generate(chunks, 3, "Intermediate")

        assertTrue(questions.isNotEmpty())
        assertNotNull(questions.first().questionText)
        assertTrue(questions.first().options.isNotEmpty())
        assertEquals("OS_Slides.pdf p.1", questions.first().slideCitation)
    }

    @Test
    fun testSmartQuizHighQualityQuestionGeneration() {
        val chapterText = """
            Chapter 3: Advanced Database Transactions.
            Isolation levels prevent phenomena such as dirty reads, non-repeatable reads, and phantom reads.
            Two-phase locking (2PL) ensures serializability by acquiring locks before data access and releasing them in a shrinking phase.
        """.trimIndent()

        val chunks = RAGEngine.chunkDocumentText("doc_db", "cs-401", "Transactions.pdf", chapterText, 30, 5)
        val questions = QuizGenerator.generate(chunks, 5, "Medium", listOf("Multiple Choice", "Scenario-based"))

        assertTrue("Generated questions must not be empty", questions.isNotEmpty())
        for (q in questions) {
            assertEquals("Every MCQ/question must have 4 options", 4, q.options.size)
            assertTrue("Correct index must be valid", q.correctIndex in 0..3)
            assertNotNull("Question text must not be null", q.questionText)
            assertNotNull("Explanation must not be null", q.explanation)
        }
    }

    @Test
    fun testSM2FlashcardSchedulingAlgorithm() {
        val card = Sm2Card(ease = 2.5, repetitions = 0, intervalDays = 0)
        val (nextCard, nextDate) = SM2Scheduler.review(card, ReviewGrade.GOOD, 100L)

        assertEquals(1, nextCard.repetitions)
        assertEquals(1, nextCard.intervalDays)
        assertEquals(101L, nextDate)
    }
}
