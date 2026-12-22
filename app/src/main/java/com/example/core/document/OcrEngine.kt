package com.example.core.document

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class OcrResult(
    val extractedText: String,
    val confidence: Float
)

object OcrEngine {
    suspend fun recognizeText(bitmap: Bitmap): OcrResult = withContext(Dispatchers.Default) {
        // On-device OCR execution stub / ML Kit integration point
        val simulatedText = "OCR Extracted Text from Scanned Academic Document."
        OcrResult(
            extractedText = simulatedText,
            confidence = 0.95f
        )
    }
}
