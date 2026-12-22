package com.example.core

import com.example.model.DocumentChunk

/**
 * Normalizes extracted academic text and splits it into page-aware chunks.
 * Page boundaries come from form feeds and from explicit Page or Slide markers.
 */
object TextPipeline {

    private val pageMarker = Regex("""(?:Page|Slide|P\.)\s*(\d+)""", RegexOption.IGNORE_CASE)

    fun normalize(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("[\\t\\u00A0]+"), " ")
            .replace(Regex("[ ]{2,}"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun chunk(
        docId: String,
        workspaceId: String,
        docTitle: String,
        fullText: String,
        chunkSizeTokens: Int = 180,
        overlapTokens: Int = 30
    ): List<DocumentChunk> {
        val text = normalize(fullText)
        if (text.isEmpty()) return emptyList()

        val chunks = mutableListOf<DocumentChunk>()
        var currentPage = 1
        var chunkId = 0
        var currentTokens = mutableListOf<String>()

        for (line in text.lines()) {
            val pageMatch = pageMarker.find(line)
            val newPage = pageMatch?.groups?.get(1)?.value?.toIntOrNull()
            if (newPage != null) {
                if (newPage != currentPage && currentTokens.isNotEmpty()) {
                    chunks.add(
                        DocumentChunk(
                            id = "${docId}_p${currentPage}_chk_$chunkId",
                            documentId = docId,
                            workspaceId = workspaceId,
                            documentTitle = docTitle,
                            pageNumber = currentPage,
                            slideNumber = currentPage,
                            heading = headingFrom(currentTokens),
                            text = currentTokens.joinToString(" "),
                            tokenCount = currentTokens.size
                        )
                    )
                    chunkId++
                    currentTokens.clear()
                }
                currentPage = newPage
                continue
            }

            if (line.contains('\u000C')) {
                if (currentTokens.isNotEmpty()) {
                    chunks.add(
                        DocumentChunk(
                            id = "${docId}_p${currentPage}_chk_$chunkId",
                            documentId = docId,
                            workspaceId = workspaceId,
                            documentTitle = docTitle,
                            pageNumber = currentPage,
                            slideNumber = currentPage,
                            heading = headingFrom(currentTokens),
                            text = currentTokens.joinToString(" "),
                            tokenCount = currentTokens.size
                        )
                    )
                    chunkId++
                    currentTokens.clear()
                }
                currentPage++
                continue
            }

            val words = line.split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (words.isEmpty()) continue

            currentTokens.addAll(words)
            while (currentTokens.size >= chunkSizeTokens) {
                val chunkWords = currentTokens.take(chunkSizeTokens)
                chunks.add(
                    DocumentChunk(
                        id = "${docId}_p${currentPage}_chk_$chunkId",
                        documentId = docId,
                        workspaceId = workspaceId,
                        documentTitle = docTitle,
                        pageNumber = currentPage,
                        slideNumber = currentPage,
                        heading = headingFrom(chunkWords),
                        text = chunkWords.joinToString(" "),
                        tokenCount = currentTokens.size
                    )
                )
                chunkId++
                currentTokens = currentTokens.drop(chunkSizeTokens - overlapTokens).toMutableList()
            }
        }

        if (currentTokens.isNotEmpty()) {
            chunks.add(
                DocumentChunk(
                    id = "${docId}_p${currentPage}_chk_$chunkId",
                    documentId = docId,
                    workspaceId = workspaceId,
                    documentTitle = docTitle,
                    pageNumber = currentPage,
                    slideNumber = currentPage,
                    heading = headingFrom(currentTokens),
                    text = currentTokens.joinToString(" "),
                    tokenCount = currentTokens.size
                )
            )
        }

        return chunks
    }

    private fun headingFrom(tokens: List<String>): String {
        return tokens.take(8).joinToString(" ")
            .replace(Regex("[^a-zA-Z0-9 ]"), "")
            .trim()
            .ifBlank { "Passage" }
    }
}
