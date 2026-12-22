package com.example.core.document

import java.util.Locale

enum class DocumentCategory {
    LECTURE_NOTES,
    TEXTBOOK,
    RESEARCH_PAPER,
    ASSIGNMENT,
    EXAMINATION,
    UNCLASSIFIED
}

data class DocumentMetadata(
    val title: String,
    val category: DocumentCategory,
    val wordCount: Int,
    val estimatedReadingTimeMinutes: Int
)

object DocumentMetadataExtractor {
    fun extract(titleHint: String, fullText: String): DocumentMetadata {
        val lowerText = fullText.lowercase(Locale.ROOT)
        val category = when {
            lowerText.contains("lecture") || lowerText.contains("slides") || lowerText.contains("week") -> DocumentCategory.LECTURE_NOTES
            lowerText.contains("chapter") || lowerText.contains("textbook") -> DocumentCategory.TEXTBOOK
            lowerText.contains("abstract") || lowerText.contains("doi") || lowerText.contains("research") -> DocumentCategory.RESEARCH_PAPER
            lowerText.contains("assignment") || lowerText.contains("homework") -> DocumentCategory.ASSIGNMENT
            lowerText.contains("exam") || lowerText.contains("quiz") || lowerText.contains("midterm") -> DocumentCategory.EXAMINATION
            else -> DocumentCategory.UNCLASSIFIED
        }

        val wordCount = fullText.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        val readingTime = (wordCount / 200).coerceAtLeast(1)

        return DocumentMetadata(
            title = titleHint,
            category = category,
            wordCount = wordCount,
            estimatedReadingTimeMinutes = readingTime
        )
    }
}
