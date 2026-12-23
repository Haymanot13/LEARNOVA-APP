package com.example.ai

import com.example.model.Citation
import com.example.model.DocumentChunk
import com.example.core.Bm25Retriever

object RAGEngine {

    /**
     * Splits arbitrary imported text into coherent, overlapping academic chunks
     * preserving page or slide boundaries.
     */
    fun chunkDocumentText(
        docId: String,
        workspaceId: String,
        docTitle: String,
        fullText: String,
        chunkSizeTokens: Int = 180,
        overlapTokens: Int = 30
    ): List<DocumentChunk> {
        val lines = fullText.lines()
        val chunks = mutableListOf<DocumentChunk>()
        var currentTokens = mutableListOf<String>()
        var currentPage = 1
        var chunkId = 0

        for (line in lines) {
            val pageMatch = Regex("""(?:Page|Slide)\s*(\d+)""", RegexOption.IGNORE_CASE).find(line)
            if (pageMatch != null) {
                val newPage = pageMatch.groupValues[1].toIntOrNull()
                if (newPage != null && newPage != currentPage) {
                    if (currentTokens.isNotEmpty()) {
                        val chunkText = currentTokens.joinToString(" ")
                        chunks.add(
                            DocumentChunk(
                                id = "${docId}_chk_$chunkId",
                                documentId = docId,
                                workspaceId = workspaceId,
                                documentTitle = docTitle,
                                pageNumber = currentPage,
                                slideNumber = currentPage,
                                heading = extractHeading(currentTokens),
                                text = chunkText,
                                tokenCount = currentTokens.size
                            )
                        )
                        chunkId++
                        currentTokens.clear()
                    }
                    currentPage = newPage
                }
                val remainingText = line.replace(Regex("""(?:Page|Slide)\s*\d+[:\-]?\s*""", RegexOption.IGNORE_CASE), "")
                val words = remainingText.split(Regex("""\s+""")).filter { it.isNotBlank() }
                currentTokens.addAll(words)
                continue
            }

            val words = line.split(Regex("""\s+""")).filter { it.isNotBlank() }
            currentTokens.addAll(words)

            if (currentTokens.size >= chunkSizeTokens) {
                val chunkText = currentTokens.joinToString(" ")
                chunks.add(
                    DocumentChunk(
                        id = "${docId}_chk_$chunkId",
                        documentId = docId,
                        workspaceId = workspaceId,
                        documentTitle = docTitle,
                        pageNumber = currentPage,
                        slideNumber = currentPage,
                        heading = extractHeading(currentTokens),
                        text = chunkText,
                        tokenCount = currentTokens.size
                    )
                )
                chunkId++
                currentTokens = currentTokens.takeLast(overlapTokens).toMutableList()
            }
        }

        if (currentTokens.isNotEmpty()) {
            chunks.add(
                DocumentChunk(
                    id = "${docId}_chk_$chunkId",
                    documentId = docId,
                    workspaceId = workspaceId,
                    documentTitle = docTitle,
                    pageNumber = currentPage,
                    slideNumber = currentPage,
                    heading = extractHeading(currentTokens),
                    text = currentTokens.joinToString(" "),
                    tokenCount = currentTokens.size
                )
            )
        }

        return chunks
    }

    private fun extractHeading(tokens: List<String>): String {
        return tokens.take(6).joinToString(" ").replace(Regex("[^a-zA-Z0-9 ]"), "")
    }

    /**
     * Executes advanced BM25 retrieval and ranking with strict workspace isolation.
     */
    fun retrieveGroundedContext(
        query: String,
        workspaceId: String,
        chunks: List<DocumentChunk>,
        topK: Int = 3,
        targetDocumentIds: List<String> = emptyList()
    ): Pair<String, List<Citation>> {
        runCatching {
            android.util.Log.d("LearnovaAI", "RAG retrieveGroundedContext: query='$query', workspaceId='$workspaceId', targetDocumentIds=$targetDocumentIds, totalChunks=${chunks.size}")
        }
        var filteredChunks = chunks.filter { it.workspaceId == workspaceId }
        if (targetDocumentIds.isNotEmpty()) {
            filteredChunks = filteredChunks.filter { it.documentId in targetDocumentIds }
        }
        runCatching {
            android.util.Log.d("LearnovaAI", "RAG filteredChunks count: ${filteredChunks.size}")
        }

        val ranked = Bm25Retriever.search(query, filteredChunks, topK = 5)
        runCatching {
            android.util.Log.d("LearnovaAI", "RAG Top 5 ranked slides & scores:")
            ranked.take(5).forEachIndexed { index, rc ->
                android.util.Log.d("LearnovaAI", "  Rank ${index + 1}: Slide ${rc.chunk.slideNumber}, score=${rc.score}, excerpt='${rc.chunk.text.take(80)}'")
            }
        }

        if (ranked.isEmpty()) {
            return Pair("", emptyList())
        }

        val isExplicitCourseQuery = query.contains("slide", ignoreCase = true) ||
                query.contains("chapter", ignoreCase = true) ||
                query.contains("material", ignoreCase = true) ||
                query.contains("note", ignoreCase = true) ||
                query.contains("second", ignoreCase = true) ||
                query.contains("first", ignoreCase = true) ||
                query.contains("third", ignoreCase = true) ||
                query.contains("page", ignoreCase = true)

        val relevantRanked = if (isExplicitCourseQuery && ranked.isNotEmpty()) {
            ranked.filter { it.score > 0.01 }.take(topK).ifEmpty { ranked.take(1) }
        } else {
            ranked.filter { it.score > 0.05 }.take(topK)
        }

        if (relevantRanked.isEmpty()) {
            return Pair("", emptyList())
        }

        val topChunks = relevantRanked.map { it.chunk }.distinctBy { it.text.trim() }
        val citations = topChunks.map { chunk ->
            Citation(
                id = chunk.id,
                documentTitle = chunk.documentTitle,
                slideNumber = chunk.slideNumber,
                pageNumber = chunk.pageNumber,
                excerpt = chunk.text.take(160) + if (chunk.text.length > 160) "..." else ""
            )
        }

        val combinedText = topChunks.joinToString("\n\n") { chunk ->
            chunk.text
        }
        return Pair(combinedText, citations)
    }
}
