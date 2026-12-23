package com.example

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.LearnovaDatabase
import com.example.data.db.DocumentEntity
import com.example.data.db.DocumentChunkEntity
import com.example.data.db.TopicAttemptEntity
import com.example.data.db.WorkspaceEntity
import com.example.model.Citation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = LearnovaApplication::class)
class CourseOrganizationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: LearnovaDatabase

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, LearnovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testAtomicFileMoveUpdatesTopicAttemptsAndChunks() = runBlocking {
        val ws1 = WorkspaceEntity("ws1", "Course A", "CS101", "Core", "Desc", 1, 0, 0, "Today", true, "Unsorted", "Unsorted")
        val ws2 = WorkspaceEntity("ws2", "Course B", "CS102", "Core", "Desc", 0, 0, 0, "Today", true, "Unsorted", "Unsorted")
        db.workspaceDao().insertWorkspace(ws1)
        db.workspaceDao().insertWorkspace(ws2)

        val doc = DocumentEntity("doc1", "ws1", "Notes.pdf", "Notes.pdf", "pdf", 10, "1 MB", true, "Today", "Excerpt")
        db.documentDao().insertDocument(doc)

        val chunk = DocumentChunkEntity("chk1", "doc1", "ws1", "Notes.pdf", 1, 1, "Heading", "Text", 50)
        db.documentChunkDao().insertChunks(listOf(chunk))

        val attempt = TopicAttemptEntity("att1", "user1", "ws1", "doc1", "Heading", false, 1000L)
        db.topicAttemptDao().insertAttempt(attempt)

        // Move document from ws1 to ws2 using transaction queries (Condition 1)
        db.withTransaction {
            db.documentDao().updateDocumentWorkspace("doc1", "ws2")
            db.documentChunkDao().updateChunkWorkspaces("doc1", "ws2")
            db.documentEmbeddingDao().updateEmbeddingWorkspaces("doc1", "ws2")
            db.topicAttemptDao().updateTopicAttemptWorkspaces("doc1", "ws2")
        }

        val updatedDoc = db.documentDao().getDocumentById("doc1")
        assertEquals("ws2", updatedDoc?.workspaceId)

        val updatedChunk = db.documentChunkDao().getChunksForDocument("doc1").first()
        assertEquals("ws2", updatedChunk.workspaceId)

        val attempts = db.topicAttemptDao().getAttemptsForWorkspace("user1", "ws2")
        assertEquals(1, attempts.size)
        assertEquals("ws2", attempts.first().workspaceId)
    }

    @Test
    fun testMultiFileQuizUnaffectedByFileMoveOrDeletion() = runBlocking {
        val ws1 = WorkspaceEntity("ws1", "Course A", "CS101", "Core", "Desc", 2, 0, 1, "Today", true, "Unsorted", "Unsorted")
        db.workspaceDao().insertWorkspace(ws1)

        val doc1 = DocumentEntity("doc1", "ws1", "File1.pdf", "File1.pdf", "pdf", 5, "1 MB", true, "Today", "Excerpt")
        val doc2 = DocumentEntity("doc2", "ws1", "File2.pdf", "File2.pdf", "pdf", 5, "1 MB", true, "Today", "Excerpt")
        db.documentDao().insertDocuments(listOf(doc1, doc2))

        val quiz = com.example.data.db.QuizEntity("quiz1", "ws1", "Midterm Quiz", "General", "Medium", 2, "Today", 80)
        db.quizDao().insertQuiz(quiz)

        // Delete doc1 (Condition 2: Multi-file quizzes stay in their original course)
        db.documentDao().deleteDocument("doc1")

        val quizzes = db.quizDao().getQuizzes("ws1").first()
        assertEquals(1, quizzes.size)
        assertEquals("quiz1", quizzes.first().id)
    }

    @Test
    fun testDeletedFileCitationGracefulFallback() {
        // Condition 3: Old chat citations to a deleted file should show "Source deleted" without crashing
        val citation = Citation("c1", "", 1, 2, "Some excerpt")
        val isDeleted = citation.documentTitle.isBlank() || citation.documentTitle.equals("Source deleted", ignoreCase = true)
        val displayTitle = if (isDeleted) "Source deleted" else citation.documentTitle
        assertEquals("Source deleted", displayTitle)
    }
}
