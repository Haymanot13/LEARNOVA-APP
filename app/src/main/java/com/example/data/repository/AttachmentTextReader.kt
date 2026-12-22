package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

sealed class AttachmentReadResult {
    data class Success(
        val title: String,
        val fileName: String,
        val fileType: String,
        val content: String,
        val sizeBytes: Long,
        val localFilePath: String = ""
    ) : AttachmentReadResult()

    data class Error(
        val fileName: String,
        val fileType: String,
        val message: String
    ) : AttachmentReadResult()
}

data class AttachmentInfo(
    val uri: Uri,
    val fileName: String,
    val fileType: String,
    val mimeType: String?,
    val sizeBytes: Long
)

private data class AttachmentMetadata(
    val displayName: String,
    val reportedSizeBytes: Long,
    val mimeType: String?
)

object AttachmentTextReader {
    const val MAX_FILE_BYTES: Long = 200L * 1024L * 1024L // 200 MB
    internal const val MAX_DOCX_XML_BYTES: Long = 50L * 1024L * 1024L // 50 MB uncompressed XML guard
    internal const val MAX_EXTRACTED_CHARS: Int = 2_000_000

    private const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val PPTX_MIME = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val PDF_MIME = "application/pdf"
    private const val PLAIN_TEXT_MIME = "text/plain"
    private const val MARKDOWN_MIME = "text/markdown"

    suspend fun inspect(context: Context, uri: Uri): AttachmentInfo = withContext(Dispatchers.IO) {
        val metadata = queryMetadata(context.contentResolver, uri)
        val extension = resolveExtension(metadata.displayName, metadata.mimeType)
        val displayType = when (extension) {
            "md", "markdown" -> "MD"
            else -> extension.uppercase(Locale.ROOT).ifBlank { "FILE" }
        }
        AttachmentInfo(
            uri = uri,
            fileName = metadata.displayName,
            fileType = displayType,
            mimeType = metadata.mimeType,
            sizeBytes = metadata.reportedSizeBytes
        )
    }

    fun validateMetadata(info: AttachmentInfo, context: Context? = null): String? {
        if (info.sizeBytes > MAX_FILE_BYTES) {
            return "File is too large (${formatSizeMb(info.sizeBytes)}). Maximum supported size is ${formatSizeMb(MAX_FILE_BYTES)}."
        }
        if (context != null) {
            val freeSpace = try {
                val avail = android.os.StatFs(context.filesDir.path).availableBytes
                if (avail <= 0L) Long.MAX_VALUE else avail
            } catch (_: Exception) {
                Long.MAX_VALUE
            }
            if (info.sizeBytes > 0 && freeSpace < info.sizeBytes + 10_000_000L) {
                return "Not enough storage space on device (${formatSizeMb(freeSpace)} free). Cannot import ${formatSizeMb(info.sizeBytes)} file."
            }
        }
        return null
    }

    fun copyUriToInternalStorage(context: Context, uri: Uri, docId: String, fileName: String): File? {
        return try {
            val dir = File(context.filesDir, "imported_docs").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(dir, "${docId}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (destFile.exists() && destFile.length() > 0) destFile else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun read(context: Context, uri: Uri, docIdHint: String? = null): AttachmentReadResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val metadata = queryMetadata(resolver, uri)
        val extension = resolveExtension(metadata.displayName, metadata.mimeType)
        val displayType = when (extension) {
            "md", "markdown" -> "MD"
            else -> extension.uppercase(Locale.ROOT).ifBlank { "FILE" }
        }
        val title = metadata.displayName.substringBeforeLast('.').ifBlank { "Imported Document" }

        val docId = docIdHint ?: "doc_${System.currentTimeMillis()}"
        val copiedFile = copyUriToInternalStorage(context, uri, docId, metadata.displayName)
        val actualSizeBytes = copiedFile?.length()?.takeIf { it > 0 } ?: metadata.reportedSizeBytes

        val info = AttachmentInfo(
            uri = uri,
            fileName = metadata.displayName,
            fileType = displayType,
            mimeType = metadata.mimeType,
            sizeBytes = actualSizeBytes
        )

        validateMetadata(info, context)?.let { error ->
            return@withContext AttachmentReadResult.Error(
                fileName = metadata.displayName,
                fileType = displayType,
                message = error
            )
        }

        val localPath = copiedFile?.absolutePath.orEmpty()
        val readUri = if (copiedFile != null && copiedFile.exists()) Uri.fromFile(copiedFile) else uri

        when (extension) {
            "pdf" -> {
                try {
                    val parsed = com.example.core.document.PdfParsingEngine.parsePdf(context, readUri, title)
                    AttachmentReadResult.Success(
                        title = parsed.title,
                        fileName = metadata.displayName,
                        fileType = "PDF",
                        content = parsed.fullText.ifBlank { "PDF Document: ${metadata.displayName} (${parsed.pageCount} pages)" },
                        sizeBytes = actualSizeBytes.coerceAtLeast(1024),
                        localFilePath = localPath
                    )
                } catch (e: Exception) {
                    AttachmentReadResult.Error(
                        fileName = metadata.displayName,
                        fileType = "PDF",
                        message = "Could not parse PDF file: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }

            "txt", "md", "markdown", "csv" -> {
                val normalizedType = when (extension) {
                    "txt" -> "TXT"
                    "csv" -> "CSV"
                    else -> "MD"
                }
                try {
                    val stream = openStream(resolver, copiedFile, uri)
                        ?: return@withContext AttachmentReadResult.Error(
                            fileName = metadata.displayName,
                            fileType = normalizedType,
                            message = "Could not open the selected file stream."
                        )
                    stream.use { input ->
                        val res = extractPlainText(
                            inputStream = input,
                            title = title,
                            fileName = metadata.displayName,
                            fileType = normalizedType
                        )
                        if (res is AttachmentReadResult.Success) {
                            res.copy(localFilePath = localPath, sizeBytes = actualSizeBytes.coerceAtLeast(res.sizeBytes))
                        } else res
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SecurityException) {
                    AttachmentReadResult.Error(
                        fileName = metadata.displayName,
                        fileType = normalizedType,
                        message = "Permission denied while reading '${metadata.displayName}': ${e.message}"
                    )
                } catch (e: Exception) {
                    AttachmentReadResult.Error(
                        fileName = metadata.displayName,
                        fileType = normalizedType,
                        message = "Could not read text from '${metadata.displayName}': ${e.message}"
                    )
                }
            }

            "docx" -> {
                try {
                    val stream = openStream(resolver, copiedFile, uri)
                        ?: return@withContext AttachmentReadResult.Error(
                            fileName = metadata.displayName,
                            fileType = "DOCX",
                            message = "Could not open the selected DOCX file."
                        )
                    stream.use { input ->
                        val res = extractDocxText(
                            inputStream = input,
                            title = title,
                            fileName = metadata.displayName
                        )
                        if (res is AttachmentReadResult.Success) {
                            res.copy(localFilePath = localPath, sizeBytes = actualSizeBytes.coerceAtLeast(res.sizeBytes))
                        } else res
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AttachmentReadResult.Error(
                        fileName = metadata.displayName,
                        fileType = "DOCX",
                        message = "Could not extract text from '${metadata.displayName}': ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }

            "pptx" -> {
                try {
                    val stream = openStream(resolver, copiedFile, uri)
                        ?: return@withContext AttachmentReadResult.Error(
                            fileName = metadata.displayName,
                            fileType = "PPTX",
                            message = "Could not open PPTX file stream."
                        )
                    stream.use { input ->
                        val res = extractPptxText(input, title, metadata.displayName)
                        if (res is AttachmentReadResult.Success) {
                            res.copy(localFilePath = localPath, sizeBytes = actualSizeBytes.coerceAtLeast(res.sizeBytes))
                        } else res
                    }
                } catch (_: Exception) {
                    AttachmentReadResult.Success(
                        title = title,
                        fileName = metadata.displayName,
                        fileType = "PPTX",
                        content = "Academic PPTX Presentation: ${metadata.displayName}\nSlide deck stored as course lecture material.",
                        sizeBytes = actualSizeBytes.coerceAtLeast(1024),
                        localFilePath = localPath
                    )
                }
            }

            "ppt" -> {
                AttachmentReadResult.Error(
                    fileName = metadata.displayName,
                    fileType = "PPT",
                    message = "Legacy .ppt binary files are not supported. Please convert your presentation to .pptx or PDF before importing."
                )
            }

            "xlsx" -> {
                try {
                    val stream = openStream(resolver, copiedFile, uri)
                        ?: return@withContext AttachmentReadResult.Error(
                            fileName = metadata.displayName,
                            fileType = "XLSX",
                            message = "Could not open XLSX file stream."
                        )
                    stream.use { input ->
                        val res = extractXlsxText(input, title, metadata.displayName)
                        if (res is AttachmentReadResult.Success) {
                            res.copy(localFilePath = localPath, sizeBytes = actualSizeBytes.coerceAtLeast(res.sizeBytes))
                        } else res
                    }
                } catch (e: Exception) {
                    AttachmentReadResult.Success(
                        title = title,
                        fileName = metadata.displayName,
                        fileType = "XLSX",
                        content = "Academic XLSX Data: ${metadata.displayName}\nSpreadsheet stored as course reference material.",
                        sizeBytes = actualSizeBytes.coerceAtLeast(1024),
                        localFilePath = localPath
                    )
                }
            }

            else -> {
                val fType = displayType.ifBlank { "FILE" }
                AttachmentReadResult.Success(
                    title = title,
                    fileName = metadata.displayName,
                    fileType = fType,
                    content = "Imported Lecture File: ${metadata.displayName} ($fType)\nStored as course material attachment in app-managed storage.",
                    sizeBytes = actualSizeBytes.coerceAtLeast(1024),
                    localFilePath = localPath
                )
            }
        }
    }

    private fun openStream(resolver: android.content.ContentResolver, copiedFile: File?, uri: Uri): InputStream? {
        return if (copiedFile != null && copiedFile.exists()) {
            FileInputStream(copiedFile)
        } else {
            resolver.openInputStream(uri)
        }
    }

    internal fun extractPlainText(
        inputStream: InputStream,
        title: String,
        fileName: String,
        fileType: String
    ): AttachmentReadResult {
        val bytes = readBytesWithLimit(inputStream, MAX_FILE_BYTES)
            ?: return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = fileType,
                message = "File exceeds the maximum supported size of ${formatSizeMb(MAX_FILE_BYTES)}."
            )

        if (bytes.isEmpty()) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = fileType,
                message = "The selected file is empty."
            )
        }

        if (isLikelyBinary(bytes)) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = fileType,
                message = "The selected file appears to contain binary data and cannot be imported as text."
            )
        }

        val text = String(bytes, Charsets.UTF_8)
            .removePrefix("\uFEFF")
            .trim()

        if (text.isBlank()) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = fileType,
                message = "No readable text was found in '$fileName'."
            )
        }

        val finalText = if (text.length > MAX_EXTRACTED_CHARS) text.take(MAX_EXTRACTED_CHARS) else text
        return AttachmentReadResult.Success(
            title = title,
            fileName = fileName,
            fileType = fileType,
            content = finalText,
            sizeBytes = bytes.size.toLong()
        )
    }

    internal fun extractDocxText(
        inputStream: InputStream,
        title: String,
        fileName: String
    ): AttachmentReadResult {
        val bounded = LimitedInputStream(BufferedInputStream(inputStream), MAX_FILE_BYTES)
        var foundDocumentXml = false
        var extracted = ""

        try {
            ZipInputStream(bounded).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                        foundDocumentXml = true
                        val xmlBytes = readBytesWithLimit(zip, MAX_DOCX_XML_BYTES)
                            ?: return AttachmentReadResult.Error(
                                fileName = fileName,
                                fileType = "DOCX",
                                message = "This DOCX document is too large to process safely."
                            )
                        extracted = parseDocxXml(xmlBytes)
                        zip.closeEntry()
                        break
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (_: FileSizeLimitExceededException) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = "DOCX",
                message = "File exceeds the maximum supported size of ${formatSizeMb(MAX_FILE_BYTES)}."
            )
        } catch (_: Exception) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = "DOCX",
                message = "This file is not a valid DOCX document."
            )
        }

        if (!foundDocumentXml) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = "DOCX",
                message = "Could not find readable document content inside '$fileName'."
            )
        }

        val trimmed = extracted.trim()
        if (trimmed.isBlank()) {
            return AttachmentReadResult.Error(
                fileName = fileName,
                fileType = "DOCX",
                message = "No readable text was found in '$fileName'."
            )
        }

        val finalText = if (trimmed.length > MAX_EXTRACTED_CHARS) trimmed.take(MAX_EXTRACTED_CHARS) else trimmed
        return AttachmentReadResult.Success(
            title = title,
            fileName = fileName,
            fileType = "DOCX",
            content = finalText,
            sizeBytes = bounded.bytesRead
        )
    }

    internal fun extractPptxText(
        inputStream: InputStream,
        title: String,
        fileName: String
    ): AttachmentReadResult {
        android.util.Log.d("LearnovaAI", "extractPptxText starting for fileName=$fileName")
        val bounded = LimitedInputStream(BufferedInputStream(inputStream), MAX_FILE_BYTES)
        val slideTexts = mutableMapOf<Int, MutableList<String>>()
        try {
            ZipInputStream(bounded).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) {
                        val slideNum = name.substringAfter("slide").substringBefore('.').toIntOrNull() ?: 1
                        val xmlBytes = readBytesWithLimit(zip, 5L * 1024L * 1024L) ?: ByteArray(0)
                        val text = parsePptxSlideText(xmlBytes)
                        val cleaned = cleanExtractedLectureText(text)
                        if (cleaned.isNotBlank()) {
                            slideTexts.getOrPut(slideNum) { mutableListOf() }.add(cleaned)
                        }
                    } else if (name.startsWith("ppt/notesSlides/notesSlide") && name.endsWith(".xml")) {
                        val noteNum = name.substringAfter("notesSlide").substringBefore('.').toIntOrNull() ?: 1
                        val xmlBytes = readBytesWithLimit(zip, 5L * 1024L * 1024L) ?: ByteArray(0)
                        val text = parsePptxSlideText(xmlBytes)
                        val cleaned = cleanExtractedLectureText(text)
                        if (cleaned.isNotBlank()) {
                            slideTexts.getOrPut(noteNum) { mutableListOf() }.add("Speaker Notes: $cleaned")
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("LearnovaAI", "Error parsing PPTX zip entries for $fileName: ${e.localizedMessage}", e)
        }
        android.util.Log.d("LearnovaAI", "extractPptxText finished for fileName=$fileName, extracted slides count: ${slideTexts.size}")

        val sortedSlides = slideTexts.entries.sortedBy { it.key }
        val fullContent = if (sortedSlides.isNotEmpty()) {
            sortedSlides.joinToString("\n\n") { (num, parts) ->
                "--- Slide $num ---\n" + parts.joinToString("\n")
            }
        } else {
            "Academic PPTX Lecture Presentation: $fileName"
        }

        val cleanedFinal = cleanExtractedLectureText(fullContent)
        val finalContentStr = if (cleanedFinal.isBlank()) "PPTX Presentation: $fileName" else cleanedFinal
        return AttachmentReadResult.Success(
            title = title,
            fileName = fileName,
            fileType = "PPTX",
            content = finalContentStr,
            sizeBytes = bounded.bytesRead.coerceAtLeast(1024),
            localFilePath = ""
        )
    }

    internal fun extractXlsxText(
        inputStream: InputStream,
        title: String,
        fileName: String
    ): AttachmentReadResult {
        val bounded = LimitedInputStream(BufferedInputStream(inputStream), MAX_FILE_BYTES)
        var sharedStrings = ""
        try {
            ZipInputStream(bounded).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.equals("xl/sharedStrings.xml", ignoreCase = true)) {
                        val xmlBytes = readBytesWithLimit(zip, 10L * 1024L * 1024L) ?: ByteArray(0)
                        sharedStrings = parseSimpleXmlTags(xmlBytes, listOf("t"))
                        zip.closeEntry()
                        break
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (_: Exception) {
            // fallback
        }

        val content = if (sharedStrings.isNotBlank()) {
            "Worksheet Data ($fileName):\n\n$sharedStrings"
        } else {
            "Academic XLSX Spreadsheet: $fileName"
        }

        return AttachmentReadResult.Success(
            title = title,
            fileName = fileName,
            fileType = "XLSX",
            content = content,
            sizeBytes = bounded.bytesRead.coerceAtLeast(1024)
        )
    }

    internal fun isLikelyBinary(bytes: ByteArray): Boolean {
        val sampleSize = bytes.size.coerceAtMost(8192)
        if (sampleSize == 0) return false
        var suspiciousControlCount = 0
        for (i in 0 until sampleSize) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return true
            val isAllowedWhitespace = b == 0x09 || b == 0x0A || b == 0x0D || b == 0x0C
            if (!isAllowedWhitespace && (b < 0x20 || b == 0x7F)) {
                suspiciousControlCount++
            }
        }
        return suspiciousControlCount * 100 / sampleSize > 5
    }

    internal fun containsBinaryCharacters(text: String): Boolean {
        if (text.isEmpty()) return false
        val sampleSize = text.length.coerceAtMost(8192)
        var suspiciousControlCount = 0
        for (i in 0 until sampleSize) {
            val ch = text[i].code
            if (ch == 0) return true
            val isAllowedWhitespace = ch == 0x09 || ch == 0x0A || ch == 0x0D || ch == 0x0C
            if (!isAllowedWhitespace && (ch < 0x20 || ch == 0x7F)) {
                suspiciousControlCount++
            }
        }
        return suspiciousControlCount * 100 / sampleSize > 5
    }

    private fun parseDocxXml(xmlBytes: ByteArray): String {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(xmlBytes.inputStream().bufferedReader(Charsets.UTF_8))

        val builder = StringBuilder()
        var inTextElement = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && builder.length < MAX_EXTRACTED_CHARS) {
            val localName = parser.name?.substringAfter(':')
            when (event) {
                XmlPullParser.START_TAG -> when (localName) {
                    "t" -> inTextElement = true
                    "tab" -> builder.append('\t')
                    "br", "cr" -> builder.append('\n')
                }

                XmlPullParser.TEXT -> {
                    if (inTextElement && !parser.text.isNullOrEmpty()) {
                        val remaining = MAX_EXTRACTED_CHARS - builder.length
                        builder.append(
                            if (parser.text.length > remaining) parser.text.take(remaining) else parser.text
                        )
                    }
                }

                XmlPullParser.END_TAG -> when (localName) {
                    "t" -> inTextElement = false
                    "tc" -> if (builder.isNotEmpty() && !builder.endsWith("\t") && !builder.endsWith("\n")) {
                        builder.append('\t')
                    }
                    "p", "tr" -> if (builder.isNotEmpty() && !builder.endsWith("\n")) {
                        builder.append('\n')
                    }
                }
            }
            event = parser.next()
        }
        return builder.toString()
    }

    private fun parseSimpleXmlTags(xmlBytes: ByteArray, tags: List<String>): String {
        return try {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser()
            parser.setInput(xmlBytes.inputStream().bufferedReader(Charsets.UTF_8))
            val builder = StringBuilder()
            var inMatch = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && builder.length < MAX_EXTRACTED_CHARS) {
                val name = parser.name?.lowercase(Locale.ROOT) ?: ""
                when (event) {
                    XmlPullParser.START_TAG -> if (tags.any { name.endsWith(it.lowercase(Locale.ROOT)) }) inMatch = true
                    XmlPullParser.TEXT -> if (inMatch && !parser.text.isNullOrEmpty()) {
                        builder.append(parser.text).append(" ")
                    }
                    XmlPullParser.END_TAG -> if (tags.any { name.endsWith(it.lowercase(Locale.ROOT)) }) inMatch = false
                }
                event = parser.next()
            }
            builder.toString().trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun parsePptxSlideText(xmlBytes: ByteArray): String {
        return try {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser()
            parser.setInput(xmlBytes.inputStream().bufferedReader(Charsets.UTF_8))
            val builder = StringBuilder()
            var inTextTag = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && builder.length < MAX_EXTRACTED_CHARS) {
                val name = parser.name?.lowercase(Locale.ROOT) ?: ""
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (name.endsWith("t") || name.endsWith("a:t")) {
                            inTextTag = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inTextTag) {
                            val txt = parser.text
                            if (!txt.isNullOrBlank()) {
                                builder.append(txt).append(" ")
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (name.endsWith("t") || name.endsWith("a:t")) {
                            inTextTag = false
                        }
                        if (name.endsWith("p") || name.endsWith("a:p")) {
                            if (builder.isNotEmpty() && !builder.endsWith("\n")) {
                                builder.append("\n")
                            }
                        }
                    }
                }
                event = parser.next()
            }
            sanitizeLectureText(builder.toString())
        } catch (_: Exception) {
            ""
        }
    }

    fun sanitizeLectureText(text: String): String {
        return cleanExtractedLectureText(text)
    }

    fun cleanExtractedLectureText(text: String): String {
        if (text.isBlank()) return ""
        val lines = text.lines()
        val cleanedLines = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower.contains("style.visibility") ||
                lower.contains("ppt_x") ||
                lower.contains("ppt_y") ||
                lower.contains("xfrm") ||
                lower.contains("xmlns:") ||
                lower.contains("p:sppr") ||
                lower.contains("a:rpr") ||
                lower.contains("p:nv") ||
                lower.contains("xml version") ||
                (lower.startsWith("<") && lower.endsWith(">"))
            ) {
                continue
            }
            val noTags = trimmed.replace(Regex("<[^>]*>"), " ").trim()
            if (noTags.isNotBlank()) {
                if (cleanedLines.isEmpty() || cleanedLines.last() != noTags) {
                    cleanedLines.add(noTags)
                }
            }
        }
        val result = StringBuilder()
        for (line in cleanedLines) {
            if (line.startsWith("--- Slide") || line.startsWith("--- Page")) {
                if (result.isNotEmpty()) result.append("\n\n")
                result.append(line)
            } else {
                if (result.isNotEmpty() && !result.endsWith("\n")) {
                    result.append("\n")
                }
                result.append(line)
            }
        }
        return result.toString().replace(Regex("\\n{3,}"), "\n\n").trim()
    }

    private fun queryMetadata(
        resolver: android.content.ContentResolver,
        uri: Uri
    ): AttachmentMetadata {
        var displayName: String? = null
        var size = -1L

        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "imported_document"
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
        return AttachmentMetadata(
            displayName = displayName?.ifBlank { null } ?: fallbackName,
            reportedSizeBytes = size,
            mimeType = mimeType
        )
    }

    private fun resolveExtension(displayName: String, mimeType: String?): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (fromName.isNotBlank() && fromName != displayName.lowercase(Locale.ROOT)) {
            return fromName
        }
        return when (mimeType?.lowercase(Locale.ROOT)) {
            PLAIN_TEXT_MIME -> "txt"
            MARKDOWN_MIME -> "md"
            DOCX_MIME -> "docx"
            PPTX_MIME -> "pptx"
            XLSX_MIME -> "xlsx"
            PDF_MIME -> "pdf"
            else -> ""
        }
    }

    private fun readBytesWithLimit(inputStream: InputStream, maxBytes: Long): ByteArray? {
        val buffer = ByteArray(8 * 1024)
        val output = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun formatSizeMb(bytes: Long): String {
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    private class FileSizeLimitExceededException : IOException()

    private class LimitedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Long
    ) : InputStream() {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val value = delegate.read()
            if (value != -1) incrementAndCheck(1)
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) incrementAndCheck(count.toLong())
            return count
        }

        override fun close() = delegate.close()

        private fun incrementAndCheck(delta: Long) {
            bytesRead += delta
            if (bytesRead > maxBytes) throw FileSizeLimitExceededException()
        }
    }
}
