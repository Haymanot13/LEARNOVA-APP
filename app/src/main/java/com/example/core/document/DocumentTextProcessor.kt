package com.example.core.document

import java.text.Normalizer

object DocumentTextProcessor {
    fun normalize(text: String): String {
        val unicodeNormalized = Normalizer.normalize(text, Normalizer.Form.NFC)
        val lines = unicodeNormalized.lines().map { it.trim() }
        return lines.joinToString("\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
