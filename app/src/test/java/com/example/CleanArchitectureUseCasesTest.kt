package com.example

import com.example.ai.RAGEngine
import com.example.domain.usecase.GenerateQuizUseCase
import com.example.domain.usecase.QueryTutorUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanArchitectureUseCasesTest {

    @Test
    fun testGenerateQuizUseCase() {
        val fullText = """
            Slide 1: Self Balancing Search Trees.
            An AVL tree requires rebalancing whenever a node balance factor deviates from normal limits.
            A Left Right double rotation occurs when an insertion happens in the right subtree of the left child.
        """.trimIndent()
        val chunks = RAGEngine.chunkDocumentText("d1", "cs-301", "Slides.pdf", fullText, 15, 5)
        val useCase = GenerateQuizUseCase()
        val quiz = useCase.invoke("cs-301", "AVL Quiz", "Data Structures", "Intermediate", chunks, 2)

        assertNotNull(quiz)
        assertEquals("cs-301", quiz.workspaceId)
        assertEquals("AVL Quiz", quiz.title)
        assertTrue(quiz.questions.isNotEmpty())
    }

    @Test
    fun testQueryTutorUseCaseRetrieval() {
        val chunks = listOf(
            com.example.model.DocumentChunk("c1", "d1", "cs-301", "AVL Slides", 14, 14, "AVL", "Left-Right double rotation rebalances AVL tree", 10)
        )
        val useCase = QueryTutorUseCase()
        val (context, citations) = useCase.invoke("rotation", "cs-301", chunks)

        assertTrue(context.contains("Left-Right"))
        assertEquals(1, citations.size)
    }
}
