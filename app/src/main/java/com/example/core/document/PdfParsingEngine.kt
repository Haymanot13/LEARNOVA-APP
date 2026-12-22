package com.example.core.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt
import kotlin.math.sqrt
import java.util.zip.InflaterInputStream

data class ParsedPdfPage(
    val pageNumber: Int,
    val text: String,
    val isScanned: Boolean
)

data class ParsedPdfDocument(
    val title: String,
    val pageCount: Int,
    val pages: List<ParsedPdfPage>,
    val fullText: String
)

object PdfParsingEngine {
    private const val MIN_SEARCHABLE_TEXT_CHARS = 40
    private const val OCR_MAX_SCALE = 2.5f
    private const val OCR_MAX_PIXELS = 9_000_000.0

    suspend fun parsePdf(context: Context, uri: Uri, titleHint: String): ParsedPdfDocument = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "temp_pdf_${System.currentTimeMillis()}.pdf")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalArgumentException("Could not open input stream for URI: $uri")

            val pdfBytes = tempFile.readBytes()
            val pages = mutableListOf<ParsedPdfPage>()
            val fullTextBuilder = StringBuilder()

            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount
                    val extractedPageTexts = extractPdfTextByStreams(pdfBytes, pageCount)

                    for (pageIndex in 0 until pageCount) {
                        val rawPageText = extractedPageTexts.getOrNull(pageIndex)?.trim().orEmpty()
                        val isScanned = rawPageText.length < MIN_SEARCHABLE_TEXT_CHARS
                        val pageText = if (isScanned) {
                            try {
                                recognizePage(renderer, pageIndex)
                                    .ifBlank { rawPageText }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                rawPageText
                            }
                        } else {
                            rawPageText
                        }

                        pages.add(
                            ParsedPdfPage(
                                pageNumber = pageIndex + 1,
                                text = pageText,
                                isScanned = isScanned
                            )
                        )
                        if (pageText.isNotBlank()) {
                            fullTextBuilder.append("\n\n--- Page ${pageIndex + 1} ---\n$pageText")
                        }
                    }

                    ParsedPdfDocument(
                        title = titleHint,
                        pageCount = pageCount,
                        pages = pages,
                        fullText = fullTextBuilder.toString().trim()
                    )
                }
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private suspend fun recognizePage(renderer: PdfRenderer, pageIndex: Int): String {
        val page = renderer.openPage(pageIndex)
        try {
            val sourceWidth = page.width
            val sourceHeight = page.height
            val pixelScale = minOf(
                OCR_MAX_SCALE,
                sqrt(OCR_MAX_PIXELS / (sourceWidth.toDouble() * sourceHeight.toDouble())).toFloat()
            )
            val bitmap = Bitmap.createBitmap(
                (sourceWidth * pixelScale).roundToInt().coerceAtLeast(1),
                (sourceHeight * pixelScale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            try {
                val transform = Matrix().apply { setScale(pixelScale, pixelScale) }
                page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return OcrEngine.recognizeText(bitmap).extractedText
            } finally {
                bitmap.recycle()
            }
        } finally {
            page.close()
        }
    }

    private fun extractPdfTextByStreams(pdfBytes: ByteArray, expectedPageCount: Int): List<String> {
        val streamsText = mutableListOf<String>()
        var index = 0
        val streamMarker = "stream".toByteArray(Charsets.ISO_8859_1)
        val endStreamMarker = "endstream".toByteArray(Charsets.ISO_8859_1)

        while (index < pdfBytes.size) {
            val startPos = indexOf(pdfBytes, streamMarker, index)
            if (startPos == -1) break
            var contentStart = startPos + streamMarker.size
            if (contentStart < pdfBytes.size && pdfBytes[contentStart] == '\r'.code.toByte()) contentStart++
            if (contentStart < pdfBytes.size && pdfBytes[contentStart] == '\n'.code.toByte()) contentStart++

            val endPos = indexOf(pdfBytes, endStreamMarker, contentStart)
            if (endPos == -1) break

            var contentEnd = endPos
            if (contentEnd > contentStart && pdfBytes[contentEnd - 1] == '\n'.code.toByte()) contentEnd--
            if (contentEnd > contentStart && pdfBytes[contentEnd - 1] == '\r'.code.toByte()) contentEnd--

            if (contentEnd > contentStart) {
                val rawStream = pdfBytes.copyOfRange(contentStart, contentEnd)
                val decompressed = decompressFlateStream(rawStream) ?: rawStream
                val extractedText = parseBtEtTextBlocks(decompressed)
                if (extractedText.isNotBlank()) {
                    streamsText.add(extractedText)
                }
            }
            index = endPos + endStreamMarker.size
        }

        if (streamsText.isEmpty()) return emptyList()

        if (streamsText.size == expectedPageCount) {
            return streamsText
        }

        // Group stream chunks into per-page buckets
        val perPage = mutableListOf<String>()
        val chunkSize = (streamsText.size / expectedPageCount.coerceAtLeast(1)).coerceAtLeast(1)
        for (i in 0 until expectedPageCount) {
            val fromIndex = (i * chunkSize).coerceAtMost(streamsText.size)
            val toIndex = if (i == expectedPageCount - 1) streamsText.size else ((i + 1) * chunkSize).coerceAtMost(streamsText.size)
            if (fromIndex < toIndex) {
                perPage.add(streamsText.subList(fromIndex, toIndex).joinToString("\n"))
            } else {
                perPage.add("")
            }
        }
        return perPage
    }

    private fun decompressFlateStream(bytes: ByteArray): ByteArray? {
        return try {
            val bis = ByteArrayInputStream(bytes)
            val iis = InflaterInputStream(bis)
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var len: Int
            while (iis.read(buf).also { len = it } > 0) {
                bos.write(buf, 0, len)
            }
            iis.close()
            bos.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBtEtTextBlocks(bytes: ByteArray): String {
        val streamString = String(bytes, Charsets.ISO_8859_1)
        val sb = StringBuilder()
        var pos = 0
        while (pos < streamString.length) {
            val btPos = streamString.indexOf("BT", pos)
            if (btPos == -1) break
            val etPos = streamString.indexOf("ET", btPos)
            if (etPos == -1) break

            val block = streamString.substring(btPos + 2, etPos)
            extractStringsFromBlock(block, sb)
            pos = etPos + 2
        }
        return sb.toString()
    }

    private fun extractStringsFromBlock(block: String, sb: StringBuilder) {
        var i = 0
        while (i < block.length) {
            val ch = block[i]
            if (ch == '(') {
                i++
                val start = i
                var escape = false
                var depth = 1
                while (i < block.length && depth > 0) {
                    val c = block[i]
                    if (escape) {
                        escape = false
                    } else if (c == '\\') {
                        escape = true
                    } else if (c == '(') {
                        depth++
                    } else if (c == ')') {
                        depth--
                    }
                    i++
                }
                val rawStr = block.substring(start, if (depth == 0) i - 1 else i)
                val unescaped = unescapePdfString(rawStr)
                if (unescaped.isNotBlank()) {
                    sb.append(unescaped).append(" ")
                }
            } else if (ch == '<') {
                val endHex = block.indexOf('>', i)
                if (endHex != -1) {
                    val hexStr = block.substring(i + 1, endHex).replace("\\s".toRegex(), "")
                    if (hexStr.length % 2 == 0 && hexStr.all { it in "0123456789ABCDEFabcdef" }) {
                        val decoded = hexStr.chunked(2).mapNotNull {
                            it.toIntOrNull(16)?.toChar()
                        }.joinToString("")
                        if (decoded.isNotBlank()) {
                            sb.append(decoded).append(" ")
                        }
                    }
                    i = endHex + 1
                } else {
                    i++
                }
            } else {
                i++
            }
        }
        if (sb.isNotEmpty() && !sb.endsWith("\n")) {
            sb.append("\n")
        }
    }

    private fun unescapePdfString(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val next = s[i + 1]) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    '(', ')', '\\' -> out.append(next)
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    private fun indexOf(array: ByteArray, target: ByteArray, start: Int): Int {
        if (target.isEmpty()) return 0
        outer@ for (i in start..array.size - target.size) {
            for (j in target.indices) {
                if (array[i + j] != target[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
