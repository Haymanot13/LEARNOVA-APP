package com.example

import com.example.ai.ModelManager
import com.example.ai.Needle3Runtime
import com.example.ai.RAGEngine
import com.example.model.DocumentChunk
import com.example.model.ModelStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnovaUnitTest {

    @Test
    fun testRAGChunkingAndExtraction() {
        val fullText = """
            Slide 14: AVL Trees: Double Rotations
            A Left-Right rotation consists of a single left rotation around the left child
            followed by a single right rotation around the node itself.
            This restores the AVL invariant in O(1) constant time.
        """.trimIndent()

        val chunks = RAGEngine.chunkDocumentText(
            docId = "test-doc-1",
            workspaceId = "cs-301",
            docTitle = "CS2040_W04_Slides.pdf",
            fullText = fullText,
            chunkSizeTokens = 15,
            overlapTokens = 5
        )

        assertTrue(chunks.isNotEmpty())
        assertEquals("cs-301", chunks.first().workspaceId)
        assertEquals(14, chunks.first().slideNumber)
    }

    @Test
    fun testRAGWorkspaceIsolation() {
        val chunks = listOf(
            DocumentChunk("c1", "d1", "cs-301", "AVL Slides", 14, 14, "AVL", "AVL tree rotation balance factor", 10),
            DocumentChunk("c2", "d2", "rm-502", "Thesis Notes", 1, 1, "Qualitative", "Qualitative methodology", 10)
        )

        // Querying CS-301 should never retrieve RM-502 chunks
        val (retrievedText, citations) = RAGEngine.retrieveGroundedContext(
            query = "rotation balance",
            workspaceId = "cs-301",
            chunks = chunks
        )

        assertTrue(retrievedText.contains("AVL"))
        assertTrue(!retrievedText.contains("Qualitative"))
        assertEquals(1, citations.size)
        assertEquals("AVL Slides", citations.first().documentTitle)
    }

    @Test
    fun testNeedle3DeviceAudit() {
        // Test with 4GB RAM simulation
        val fourGbBytes = 4L * 1024L * 1024L * 1024L
        val audit = Needle3Runtime.auditDevice(fourGbBytes)

        assertNotNull(audit.compatibilityGrade)
        assertNotNull(audit.recommendation)
    }

    @Test
    fun testModelCatalogIntegrity() {
        val catalog = ModelManager.defaultCatalog()
        val needle3 = catalog.firstOrNull { it.id == "needle3-default" }

        assertNotNull("Needle3 must be in default catalog", needle3)
        assertEquals(ModelStatus.AVAILABLE_TO_DOWNLOAD, needle3?.status)
        assertEquals("Cactus Compute • Hugging Face", needle3?.publisher)
        assertTrue(needle3?.capabilities?.contains("Offline Chat") == true)
    }

    @Test
    fun testBM25RetrieverSearch() {
        val chunks = listOf(
            DocumentChunk("c1", "d1", "cs-301", "AVL Slides", 14, 14, "AVL", "Left-Right double rotation rebalances AVL tree", 10),
            DocumentChunk("c2", "d1", "cs-301", "AVL Slides", 15, 15, "AVL", "Deletion in AVL tree requires cascading rotations", 10)
        )

        val results = com.example.core.Bm25Retriever.search("rebalances", chunks)
        assertTrue(results.isNotEmpty())
        assertEquals("c1", results.first().chunk.id)
    }

    @Test
    fun testQuizGeneratorFromChunks() {
        val fullText = """
            Slide 1: Self Balancing Search Trees.
            An AVL tree requires rebalancing whenever a node balance factor deviates from normal limits.
            A Left Right double rotation occurs when an insertion happens in the right subtree of the left child.
        """.trimIndent()

        val chunks = RAGEngine.chunkDocumentText("doc1", "cs-301", "Slides.pdf", fullText, 15, 5)
        val questions = com.example.core.QuizGenerator.generate(chunks, 3, "Intermediate")

        assertTrue(questions.isNotEmpty())
        assertNotNull(questions.first().questionText)
        assertTrue(questions.first().options.isNotEmpty())
    }

    @Test
    fun testPageAwareChunkingMultiPage() {
        val multiPageText = """
            Page 1
            Introduction to Quantum Computing and Qubits superposition principles.
            Page 2
            Entanglement and Bell states theorem derivation.
            Page 3
            Quantum error correction surface codes and fault tolerance.
        """.trimIndent()

        val chunks = com.example.core.TextPipeline.chunk("doc-mp", "cs-301", "Quantum.pdf", multiPageText, 10, 2)
        assertTrue(chunks.isNotEmpty())
        val page1Chunks = chunks.filter { it.pageNumber == 1 }
        val page2Chunks = chunks.filter { it.pageNumber == 2 }
        val page3Chunks = chunks.filter { it.pageNumber == 3 }

        assertTrue(page1Chunks.all { it.text.contains("Quantum") || it.text.contains("Introduction") })
        assertTrue(page2Chunks.all { it.text.contains("Entanglement") || it.text.contains("Bell") })
        assertTrue(page3Chunks.all { it.text.contains("error") || it.text.contains("surface") })
    }

    @Test
    fun testRAGAbstentionForAbsentQuestion() {
        val chunks = listOf(
            DocumentChunk("c1", "d1", "cs-301", "Physics.pdf", 1, 1, "Mechanics", "Newton laws of motion and gravity.", 10)
        )

        val (retrievedText, citations) = RAGEngine.retrieveGroundedContext(
            query = "What is the capital of France?",
            workspaceId = "cs-301",
            chunks = chunks
        )

        assertTrue(retrievedText.isEmpty())
        assertTrue(citations.isEmpty())
    }

    @Test
    fun testAITutorChapterUnderstandingAndFormulas() {
        val chapterText = """
            Chapter 3: Graph Algorithms and Shortest Paths.
            Definition: Dijkstra algorithm computes single-source shortest paths for graphs with non-negative edge weights.
            Formula: min distance calculation formula
            Example: Consider nodes A, B, and C with edge weights 4 and 2.
        """.trimIndent()

        val chunks = RAGEngine.chunkDocumentText("doc-graph", "cs-401", "Graphs.pdf", chapterText, 20, 5)
        val (retrievedContext, citations) = RAGEngine.retrieveGroundedContext(
            query = "Explain Dijkstra formula and edge weights",
            workspaceId = "cs-401",
            chunks = chunks
        )

        assertTrue(retrievedContext.isNotBlank())
        assertTrue(retrievedContext.contains("Dijkstra"))
        assertTrue(retrievedContext.contains("Formula"))
        assertTrue(citations.isNotEmpty())
    }

    @Test
    fun testTimeParametersRetrievesSlide20Top3() {
        val fullText = """
            Slide 1: Introduction to Operating Systems and resource management.
            Slide 2: Process scheduling queues and CPU allocation.
            Slide 20: Slide 20: The three types of time parameters in scheduling are response time, turnaround time, and waiting time.
            Slide 21: Deadlock detection and prevention algorithms.
        """.trimIndent()

        val chunks = RAGEngine.chunkDocumentText(
            docId = "doc-os",
            workspaceId = "cs-210",
            docTitle = "OS_Lectures.pdf",
            fullText = fullText,
            chunkSizeTokens = 30,
            overlapTokens = 5
        )

        val ranked = com.example.core.Bm25Retriever.search("list 3 type of time parameters", chunks, topK = 5)
        println("Top 5 slides and scores for 'list 3 type of time parameters':")
        ranked.forEachIndexed { index, rc ->
            println("  Rank ${index + 1}: Slide ${rc.chunk.slideNumber}, score=${rc.score}, text='${rc.chunk.text}'")
        }

        val top3SlideNumbers = ranked.take(3).map { it.chunk.slideNumber }
        assertTrue("Slide 20 must be in top 3 retrieved slides", top3SlideNumbers.contains(20))
    }

    @Test
    fun testStemmingNoFalseMatches() {
        val stemmedTimber = com.example.core.Bm25Retriever.stem("timber")
        val stemmedTimid = com.example.core.Bm25Retriever.stem("timid")
        val stemmedTiming = com.example.core.Bm25Retriever.stem("timing")
        val stemmedTime = com.example.core.Bm25Retriever.stem("time")

        assertEquals("timber", stemmedTimber)
        assertEquals("timid", stemmedTimid)
        assertEquals("time", stemmedTiming)
        assertEquals("time", stemmedTime)
    }
}
