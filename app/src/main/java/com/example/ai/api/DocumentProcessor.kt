package com.example.ai.api

import java.io.File

/**
 * Architectural contract for academic document text extraction and OCR.
 */
interface DocumentProcessor {
    suspend fun extractText(file: File, fileType: String): String
    suspend fun extractMetadata(file: File): Map<String, Any>
    suspend fun processPages(file: File): List<String>
}
