package com.example

import android.net.Uri
import com.example.data.repository.AttachmentInfo
import com.example.data.repository.AttachmentReadResult
import com.example.data.repository.AttachmentTextReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttachmentTextReaderTest {

    @Test
    fun extractsUtf8PlainTextAndStripsBom() {
        val raw = "\uFEFFLecture 01: Big-O Notation\nO(n log n) merge sort."
        val result = AttachmentTextReader.extractPlainText(
            inputStream = ByteArrayInputStream(raw.toByteArray(Charsets.UTF_8)),
            title = "Lecture 01",
            fileName = "lecture01.txt",
            fileType = "TXT"
        )
        assertTrue(result is AttachmentReadResult.Success)
        val ok = result as AttachmentReadResult.Success
        assertEquals("TXT", ok.fileType)
        assertEquals("Lecture 01: Big-O Notation\nO(n log n) merge sort.", ok.content)
    }

    @Test
    fun extractsMarkdownContent() {
        val md = "# AVL Trees\n\n- Balance factor in {-1, 0, +1}"
        val result = AttachmentTextReader.extractPlainText(
            inputStream = ByteArrayInputStream(md.toByteArray(Charsets.UTF_8)),
            title = "AVL",
            fileName = "avl.md",
            fileType = "MD"
        )
        assertTrue(result is AttachmentReadResult.Success)
        val ok = result as AttachmentReadResult.Success
        assertEquals("MD", ok.fileType)
        assertTrue(ok.content.contains("Balance factor"))
    }

    @Test
    fun rejectsEmptyPlainTextFile() {
        val result = AttachmentTextReader.extractPlainText(
            inputStream = ByteArrayInputStream(ByteArray(0)),
            title = "Empty",
            fileName = "empty.txt",
            fileType = "TXT"
        )
        assertTrue(result is AttachmentReadResult.Error)
        assertTrue((result as AttachmentReadResult.Error).message.contains("empty", ignoreCase = true))
    }

    @Test
    fun rejectsBinaryBytesDisguisedAsText() {
        val binary = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x00, 0x01, 0x02, 0x03)
        val result = AttachmentTextReader.extractPlainText(
            inputStream = ByteArrayInputStream(binary),
            title = "Fake",
            fileName = "fake.txt",
            fileType = "TXT"
        )
        assertTrue(result is AttachmentReadResult.Error)
        assertTrue((result as AttachmentReadResult.Error).message.contains("binary", ignoreCase = true))
    }

    @Test
    fun acceptsLargeFilesOver10MB() {
        val size15Mb = 15L * 1024L * 1024L
        val dummyUri = Uri.parse("content://example/large_lecture.pdf")
        val info = AttachmentInfo(dummyUri, "large_lecture.pdf", "PDF", "application/pdf", size15Mb)
        assertNull(AttachmentTextReader.validateMetadata(info))
    }

    @Test
    fun rejectsOversizedPlainTextFile() {
        val maxAllowed = AttachmentTextReader.MAX_FILE_BYTES
        val oversizedStream = object : java.io.InputStream() {
            private var readCount = 0L
            private val totalToStream = maxAllowed + 1024L
            override fun read(): Int {
                return if (readCount++ < totalToStream) 'A'.code else -1
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (readCount >= totalToStream) return -1
                val toRead = Math.min(len.toLong(), totalToStream - readCount).toInt()
                java.util.Arrays.fill(b, off, off + toRead, 'A'.code.toByte())
                readCount += toRead
                return toRead
            }
        }
        val result = AttachmentTextReader.extractPlainText(
            inputStream = oversizedStream,
            title = "Big",
            fileName = "big.txt",
            fileType = "TXT"
        )
        assertTrue(result is AttachmentReadResult.Error)
        assertTrue((result as AttachmentReadResult.Error).message.contains("maximum", ignoreCase = true))
    }

    @Test
    fun extractsDocxTextFromWordDocumentXml() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Operating Systems Notes</w:t></w:r></w:p>
                <w:p><w:r><w:t>Mutex</w:t><w:tab/><w:t>Binary lock</w:t><w:br/><w:t>Semaphore</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val docxBytes = buildZip(mapOf("word/document.xml" to xml.toByteArray(Charsets.UTF_8)))

        val result = AttachmentTextReader.extractDocxText(
            inputStream = ByteArrayInputStream(docxBytes),
            title = "OS Notes",
            fileName = "os_notes.docx"
        )
        assertTrue(result is AttachmentReadResult.Success)
        val ok = result as AttachmentReadResult.Success
        assertEquals("DOCX", ok.fileType)
        assertTrue(ok.content.contains("Operating Systems Notes"))
        assertTrue(ok.content.contains("Mutex\tBinary lock\nSemaphore"))
    }

    @Test
    fun testPptxArtifactSanitization() {
        val dirtyText = "Slide 1: Introduction\nstyle.visibility: hidden\nppt_x: 100\nppt_y: 200\nValid bullet point about algorithms."
        val sanitized = AttachmentTextReader.sanitizeLectureText(dirtyText)
        assertTrue(sanitized.contains("Valid bullet point"))
        assertTrue(!sanitized.contains("style.visibility"))
        assertTrue(!sanitized.contains("ppt_x"))
        assertTrue(!sanitized.contains("ppt_y"))
    }

    @Test
    fun testPptxSlideAndNotesExtraction() {
        val slideXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Lecture 04: Dynamic Programming</a:t></a:r></a:p></p:txBody></p:sp></p:spTree>
            </p:sld>
        """.trimIndent()
        val pptxBytes = buildZip(mapOf("ppt/slides/slide1.xml" to slideXml.toByteArray(Charsets.UTF_8)))
        val result = AttachmentTextReader.extractPptxText(
            inputStream = ByteArrayInputStream(ByteArrayInputStream(pptxBytes).readBytes()),
            title = "DP Lecture",
            fileName = "dp.pptx"
        )
        assertTrue(result is AttachmentReadResult.Success)
        val ok = result as AttachmentReadResult.Success
        assertEquals("PPTX", ok.fileType)
        assertTrue(ok.content.contains("Lecture 04: Dynamic Programming"))
    }

    @Test
    fun rejectsZipWithoutWordDocumentXml() {
        val zipBytes = buildZip(mapOf("other/file.txt" to "hello".toByteArray(Charsets.UTF_8)))
        val result = AttachmentTextReader.extractDocxText(
            inputStream = ByteArrayInputStream(zipBytes),
            title = "NotDocx",
            fileName = "not_docx.docx"
        )
        assertTrue(result is AttachmentReadResult.Error)
    }

    @Test
    fun detectsBinaryCharactersInStrings() {
        assertFalse(AttachmentTextReader.containsBinaryCharacters("Normal text\nwith tabs\tand lines."))
        assertTrue(AttachmentTextReader.containsBinaryCharacters("Corrupt\u0000binary\u0001text"))
    }

    @Test
    fun validatesAttachmentMetadataForSupportedFormats() {
        val dummyUri = Uri.parse("content://example/doc")

        assertNull(
            AttachmentTextReader.validateMetadata(
                AttachmentInfo(dummyUri, "notes.txt", "TXT", "text/plain", 1024L)
            )
        )
        assertNull(
            AttachmentTextReader.validateMetadata(
                AttachmentInfo(dummyUri, "lecture.pdf", "PDF", "application/pdf", 1024L)
            )
        )
        assertNull(
            AttachmentTextReader.validateMetadata(
                AttachmentInfo(dummyUri, "slides.docx", "DOCX", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 4096L)
            )
        )
        assertNull(
            AttachmentTextReader.validateMetadata(
                AttachmentInfo(dummyUri, "image.png", "PNG", "image/png", 1024L)
            )
        )

        val sizeError = AttachmentTextReader.validateMetadata(
            AttachmentInfo(dummyUri, "huge.txt", "TXT", "text/plain", AttachmentTextReader.MAX_FILE_BYTES + 1L)
        )
        assertTrue(sizeError != null && sizeError.contains("too large", ignoreCase = true))
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
