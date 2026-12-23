package com.example.core

import com.example.model.DocumentChunk
import kotlin.math.ln

/**
 * BM25 ranking over locally stored chunks. Scores are relative ranks, not probabilities.
 */
data class RankedChunk(
    val chunk: DocumentChunk,
    val score: Double
)

object Bm25Retriever {

    private val stopWords = setOf(
        "the", "and", "for", "are", "but", "not", "you", "your", "with", "this", "that",
        "from", "have", "has", "was", "were", "what", "when", "where", "which", "how",
        "why", "can", "does", "did", "about", "into", "than", "then", "them", "they",
        "their", "will", "just", "only", "also", "explain", "please", "tell",
        "of", "to", "in", "on", "at", "by", "an", "a"
    )

    fun stem(word: String): String {
        val w = when {
            word == "timing" || word == "timed" || word == "times" || word == "tim" -> "time"
            word.endsWith("ies") && word.length > 4 -> word.substring(0, word.length - 3) + "y"
            word.endsWith("ing") && word.length > 4 -> word.substring(0, word.length - 3)
            word.endsWith("ed") && word.length > 3 -> word.substring(0, word.length - 2)
            word.endsWith("es") && word.length > 3 -> word.substring(0, word.length - 2)
            word.endsWith("s") && word.length > 3 && !word.endsWith("ss") -> word.substring(0, word.length - 1)
            else -> word
        }
        return if (w == "tim") "time" else w
    }

    fun tokenize(text: String): List<String> {
        val baseTokens = text.lowercase()
            .split(Regex("""[^a-zA-Z0-9]+"""))
            .filter { it.length > 1 && it !in stopWords }
            .map { stem(it) }

        val expanded = mutableListOf<String>()
        for (t in baseTokens) {
            expanded.add(t)
            when (t) {
                "first", "1st" -> expanded.add("1")
                "second", "2nd" -> expanded.add("2")
                "third", "3rd" -> expanded.add("3")
                "fourth", "4th" -> expanded.add("4")
                "fifth", "5th" -> expanded.add("5")
                "sixth", "6th" -> expanded.add("6")
                "seventh", "7th" -> expanded.add("7")
                "eighth", "8th" -> expanded.add("8")
                "ninth", "9th" -> expanded.add("9")
                "tenth", "10th" -> expanded.add("10")
            }
        }
        return expanded
    }

    fun search(
        query: String,
        chunks: List<DocumentChunk>,
        topK: Int = 4,
        k1: Double = 1.2,
        b: Double = 0.75
    ): List<RankedChunk> {
        if (chunks.isEmpty() || topK <= 0) return emptyList()
        val queryTerms = tokenize(query).distinct()
        if (queryTerms.isEmpty()) return emptyList()

        val docs = chunks.map { chunk ->
            val searchableText = "${chunk.documentTitle} Chapter ${chunk.pageNumber} Slide ${chunk.slideNumber} ${chunk.heading} ${chunk.text}"
            tokenize(searchableText)
        }
        val avgDocLen = docs.map { it.size }.average().takeIf { it > 0 } ?: 1.0
        val docFreq = HashMap<String, Int>()
        for (doc in docs) {
            for (term in doc.toSet()) {
                docFreq[term] = (docFreq[term] ?: 0) + 1
            }
        }
        val n = chunks.size.toDouble()

        val ranked = chunks.mapIndexedNotNull { index, chunk ->
            val tokens = docs[index]
            if (tokens.isEmpty()) return@mapIndexedNotNull null
            val tf = HashMap<String, Int>()
            for (token in tokens) tf[token] = (tf[token] ?: 0) + 1
            var score = 0.0
            for (term in queryTerms) {
                val freq = tf[term] ?: 0
                if (freq == 0) continue
                val df = docFreq[term] ?: 0
                val idf = ln((n - df + 0.5) / (df + 0.5) + 1.0)
                val denom = freq + k1 * (1 - b + b * tokens.size / avgDocLen)
                score += idf * (freq * (k1 + 1)) / denom
            }
            if (score <= 0.0) null else RankedChunk(chunk, score)
        }
        return ranked.sortedByDescending { it.score }.take(topK)
    }
}
