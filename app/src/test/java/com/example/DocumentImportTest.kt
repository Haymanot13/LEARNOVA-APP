package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.document.DocumentMetadataExtractor
import com.example.core.document.DocumentTextProcessor
import com.example.data.repository.AttachmentInfo
import com.example.data.repository.AttachmentReadResult
import com.example.data.repository.AttachmentTextReader
import com.example.data.repository.LearnovaRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentImportTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun testDocumentMetadataAndTextProcessingPipeline() {
        val rawText = "   Lecture 03: Database Transactions and ACID Properties.   \r\n\r\nAtomicity, Consistency, Isolation, Durability.   "
        val normalized = DocumentTextProcessor.normalize(rawText)
        val metadata = DocumentMetadataExtractor.extract("CS301_Lecture03", normalized)

        assertEquals("CS301_Lecture03", metadata.title)
        assertEquals(11, metadata.wordCount)
        assertNotNull(metadata.category)
    }

    @Test
    fun testLargeFileValidationSupportOver10MB() {
        val size15Mb = 15L * 1024L * 1024L
        val uri = Uri.parse("content://media/external/file/1024")
        val info = AttachmentInfo(uri, "large_lecture_slides.pdf", "PDF", "application/pdf", size15Mb)

        val validationError = AttachmentTextReader.validateMetadata(info, context)
        assertNull("Files larger than 10MB (e.g. 15MB) must be allowed if storage is available", validationError)
    }

    @Test
    fun testCompleteUploadProcessStorageDatabaseAndAppRestart() = runBlocking {
        val repo = LearnovaRepository(context)

        // 1. Create Course Workspace
        val workspace = repo.createWorkspace(
            title = "Distributed Systems & Cloud Architecture",
            courseCode = "CS-501",
            category = "Advanced",
            description = "Consensus protocols, Raft, Paxos, and Distributed Transactions."
        )

        // 2. Create a simulated lecture file on disk (> 10 MB simulated)
        val tempInputFile = File(context.cacheDir, "sample_lecture_raft.txt")
        val lectureContent = StringBuilder()
        lectureContent.append("Lecture 05: Raft Consensus Algorithm in Distributed Systems.\n")
        lectureContent.append("Leader Election, Log Replication, and Safety Guarantees.\n")
        repeat(1000) { i ->
            lectureContent.append("Section $i: Detailed state machine replication protocols and quorum configurations.\n")
        }
        FileOutputStream(tempInputFile).use { out ->
            out.write(lectureContent.toString().toByteArray(Charsets.UTF_8))
        }

        val fileUri = Uri.fromFile(tempInputFile)

        // 3. Perform Attachment Reading & Storage Copy
        val readResult = AttachmentTextReader.read(context, fileUri, docIdHint = "doc_raft_05")
        assertTrue("File read must succeed", readResult is AttachmentReadResult.Success)
        val success = readResult as AttachmentReadResult.Success

        assertEquals("TXT", success.fileType)
        assertTrue("Extracted content must contain Raft Consensus", success.content.contains("Raft Consensus"))

        // 4. Import Document into Repository & Database
        val importedDoc = repo.importDocument(
            workspaceId = workspace.id,
            title = success.title,
            content = success.content,
            fileType = success.fileType,
            fileName = success.fileName,
            localFilePath = success.localFilePath,
            fileSizeBytes = success.sizeBytes
        )

        assertNotNull("Imported document must not be null", importedDoc)
        assertEquals(workspace.id, importedDoc.workspaceId)
        assertTrue("Local file path must point to app-managed storage", importedDoc.localFilePath.isNotBlank())

        // Verify File Exists in App-Managed Internal Storage
        val storedFile = File(importedDoc.localFilePath)
        assertTrue("Imported file must exist in app-managed storage", storedFile.exists())
        assertTrue("Imported file must have non-zero size", storedFile.length() > 0)

        // Verify Database Record in Room
        val docsInWs = repo.getDocuments(workspace.id).first()
        assertTrue("Document must be returned from Room database query", docsInWs.any { it.id == importedDoc.id })

        // Verify Chunks Indexed for RAG & Reader Viewport
        val chunks = repo.getDocumentChunks(importedDoc.id)
        assertTrue("Document text must be chunked and indexed into Room", chunks.isNotEmpty())
        assertTrue("First chunk text must contain Raft content", chunks.first().text.contains("Raft"))

        // 5. Test Persistence Across App Restart (re-instantiating repository)
        val repoAfterRestart = LearnovaRepository(context)
        val docsAfterRestart = repoAfterRestart.getDocuments(workspace.id).first()
        val docAfterRestart = docsAfterRestart.firstOrNull { it.id == importedDoc.id }

        assertNotNull("Document must remain available after app restart", docAfterRestart)
        assertEquals(importedDoc.fileName, docAfterRestart?.fileName)
        assertTrue("File in app storage must remain available after restart", File(docAfterRestart!!.localFilePath).exists())

        val chunksAfterRestart = repoAfterRestart.getDocumentChunks(importedDoc.id)
        assertTrue("Vector chunks must remain available after app restart", chunksAfterRestart.isNotEmpty())
    }
}
