package com.example

import com.example.ai.embedding.LocalEmbeddingProvider
import com.example.ai.rag.DocumentRetrievalService
import com.example.model.DocumentChunk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RagRetrievalTest {

    @Test
    fun testEmbeddingProviderDimensions() = runTest {
        val provider = LocalEmbeddingProvider("bge-micro-v2", 384)
        assertEquals("bge-micro-v2", provider.getModelIdentifier())
        assertEquals(384, provider.getEmbeddingDimension())

        val vector = provider.generateEmbedding("Test academic query regarding data structures.")
        assertEquals(384, vector.size)
    }

    @Test
    fun testCosineSimilarityExactMatch() = runTest {
        val provider = LocalEmbeddingProvider()
        val service = DocumentRetrievalService(provider)
        val v = provider.generateEmbedding("AVL tree rotation")
        val sim = service.cosineSimilarity(v, v)
        assertTrue(sim > 0.999)
    }

    @Test
    fun testHybridRetrievalAndCitations() = runTest {
        val provider = LocalEmbeddingProvider()
        val service = DocumentRetrievalService(provider)

        val chunks = listOf(
            DocumentChunk("c1", "d1", "cs-301", "AVL Slides", 14, 14, "AVL", "Left-Right double rotation rebalances AVL tree in constant time.", 10),
            DocumentChunk("c2", "d1", "cs-301", "AVL Slides", 15, 15, "AVL", "Red-black trees use color bits for balanced search trees.", 10)
        )

        val embeddings = mutableMapOf<String, FloatArray>()
        for (chunk in chunks) {
            embeddings[chunk.id] = provider.generateEmbedding(chunk.text)
        }

        val results = service.retrieve("AVL tree rotation", "cs-301", chunks, embeddings, topK = 2)
        assertTrue(results.isNotEmpty())
        assertEquals("c1", results.first().chunk.id)
        assertNotNull(results.first().citation)
        assertEquals("AVL Slides", results.first().citation.documentTitle)
    }
}
