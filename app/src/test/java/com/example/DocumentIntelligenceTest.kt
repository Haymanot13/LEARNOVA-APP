package com.example

import com.example.core.document.DocumentCategory
import com.example.core.document.DocumentMetadataExtractor
import com.example.core.document.DocumentTextProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentIntelligenceTest {

    @Test
    fun testTextNormalization() {
        val raw = "Lecture 01   \r\n\r\n\r\nIntroduction to Algorithms."
        val normalized = DocumentTextProcessor.normalize(raw)
        assertEquals("Lecture 01\n\nIntroduction to Algorithms.", normalized)
    }

    @Test
    fun testMetadataExtractionCategoryLectureNotes() {
        val text = "Lecture notes covering week 1 slides on asymptotic notation and sorting algorithms."
        val metadata = DocumentMetadataExtractor.extract("CS2040 W01", text)
        assertEquals(DocumentCategory.LECTURE_NOTES, metadata.category)
        assertEquals("CS2040 W01", metadata.title)
        assertTrue(metadata.wordCount > 0)
    }

    @Test
    fun testMetadataExtractionCategoryResearchPaper() {
        val text = "Abstract: This research paper investigates quantum entanglement DOI 10.1103."
        val metadata = DocumentMetadataExtractor.extract("Quantum Paper", text)
        assertEquals(DocumentCategory.RESEARCH_PAPER, metadata.category)
    }
}
