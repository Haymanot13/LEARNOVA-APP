package com.example

import com.example.ai.Needle3Runtime
import com.example.ai.RAGEngine
import com.example.core.Bm25Retriever
import com.example.model.DocumentChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AITutorRoutingAndGeneralKnowledgeTest {

    private val sampleChunks = listOf(
        DocumentChunk(
            id = "chk_ch1",
            documentId = "doc_cs101",
            workspaceId = "ws_test",
            documentTitle = "CS101_Lecture_Notes.pdf",
            pageNumber = 1,
            slideNumber = 1,
            heading = "Chapter 1 Introduction to Computing",
            text = "Chapter 1: Basic concepts of computer hardware and software architecture.",
            tokenCount = 20
        ),
        DocumentChunk(
            id = "chk_ch2",
            documentId = "doc_cs101",
            workspaceId = "ws_test",
            documentTitle = "CS101_Lecture_Notes.pdf",
            pageNumber = 2,
            slideNumber = 2,
            heading = "Chapter 2 Memory Hierarchy and RAM vs ROM",
            text = "Chapter 2: Memory hierarchy. RAM is volatile random access memory used for running processes. ROM is non-volatile read-only memory holding boot instructions.",
            tokenCount = 35
        )
    )

    // Requirement 7 - Test 1: What is a computer?
    @Test
    fun testScenario1_WhatIsAComputer_GeneralKnowledgeResponse() {
        val (retrievedContext, citations) = RAGEngine.retrieveGroundedContext(
            query = "What is a computer?",
            workspaceId = "ws_empty",
            chunks = emptyList()
        )

        assertTrue(retrievedContext.isEmpty())
        assertTrue(citations.isEmpty())

        val localAnswer = Needle3Runtime.generateGeneralAcademicAnswer("What is a computer?")
        assertTrue(localAnswer.contains("electronic device", ignoreCase = true))
        assertTrue(localAnswer.contains("Input", ignoreCase = true))
        assertTrue(localAnswer.contains("Processing", ignoreCase = true))
        assertTrue(localAnswer.contains("Output", ignoreCase = true))
        assertFalse("Answer should never state that the answer is not present in the slide", localAnswer.contains("not present in the slide", ignoreCase = true))
    }

    // Requirement 7 - Test 2: Explain artificial intelligence
    @Test
    fun testScenario2_ExplainArtificialIntelligence() {
        val answer = Needle3Runtime.generateGeneralAcademicAnswer("Explain artificial intelligence")

        assertTrue(answer.contains("artificial intelligence", ignoreCase = true) || answer.contains("Concept Overview", ignoreCase = true))
        assertFalse(answer.contains("not present in the slide", ignoreCase = true))
    }

    // Requirement 7 - Test 3: What is Kotlin?
    @Test
    fun testScenario3_WhatIsKotlin() {
        val answer = Needle3Runtime.generateGeneralAcademicAnswer("What is Kotlin?")

        assertTrue(answer.contains("Kotlin", ignoreCase = true))
        assertFalse(answer.contains("not present in the slide", ignoreCase = true))
    }

    // Requirement 7 - Test 4: Explain Chapter 2 of my uploaded course PDF
    @Test
    fun testScenario4_ExplainChapter2OfUploadedPDF() {
        val (retrievedContext, citations) = RAGEngine.retrieveGroundedContext(
            query = "Explain Chapter 2 of my uploaded course PDF",
            workspaceId = "ws_test",
            chunks = sampleChunks,
            targetDocumentIds = listOf("doc_cs101")
        )

        assertTrue(retrievedContext.isNotBlank())
        assertTrue(retrievedContext.contains("Chapter 2", ignoreCase = true) || retrievedContext.contains("Memory", ignoreCase = true))
        assertTrue(citations.isNotEmpty())
        assertEquals("CS101_Lecture_Notes.pdf", citations.first().documentTitle)
    }

    // Requirement 7 - Test 5: Offline AI behavior
    @Test
    fun testScenario5_OfflineAIBehavior() {
        val answer = Needle3Runtime.generateGeneralAcademicAnswer("What is the difference between RAM and ROM?")

        assertTrue(answer.contains("RAM", ignoreCase = true))
        assertTrue(answer.contains("ROM", ignoreCase = true))
        assertTrue(answer.contains("Volatile", ignoreCase = true) || answer.contains("temporary", ignoreCase = true))
        assertTrue(answer.contains("Non-volatile", ignoreCase = true) || answer.contains("permanent", ignoreCase = true))
    }

    @Test
    fun testOrdinalTokenizationInBM25() {
        val tokens = Bm25Retriever.tokenize("second chapter")
        assertTrue("Tokens should include expanded digit '2'", tokens.contains("2"))
        assertTrue("Tokens should include 'chapter'", tokens.contains("chapter"))
    }
}
