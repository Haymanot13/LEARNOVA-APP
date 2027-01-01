package com.example

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.ChatMessageEntity
import com.example.data.db.DocumentChunkEntity
import com.example.data.db.DocumentEntity
import com.example.data.db.LearnovaDatabase
import com.example.data.db.QuizEntity
import com.example.data.db.WorkspaceDao
import com.example.data.db.WorkspaceEntity
import com.example.data.material.MaterialFileValidator
import com.example.data.offline.OfflineSyncPolicy
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineLearningTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var legacyDatabase: LegacyDatabaseV1? = null
    private var migratedDatabase: LearnovaDatabase? = null

    @After
    fun cleanup() {
        legacyDatabase?.close()
        migratedDatabase?.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun validatorAcceptsSupportedDocumentExtensions() {
        listOf("lecture.pdf", "slides.ppt", "slides.pptx", "notes.doc", "notes.docx").forEach { fileName ->
            assertNull(fileName, MaterialFileValidator.validate(fileName, MaterialFileValidator.mimeType(fileName), 1024L))
        }
    }

    @Test
    fun validatorRejectsUnsupportedMismatchedAndOversizedFiles() {
        assertNotNull(MaterialFileValidator.validate("archive.zip", "application/zip", 1024L))
        assertNotNull(MaterialFileValidator.validate("lecture.pdf", "text/plain", 1024L))
        assertNotNull(MaterialFileValidator.validate("lecture.pdf", "application/pdf", MaterialFileValidator.MAX_FILE_BYTES + 1))
    }

    @Test
    fun storagePathMustBeScopedToMaterial() {
        assertTrue(MaterialFileValidator.safeStoragePath("abc123", "materials/abc123/file.pdf"))
        assertFalse(MaterialFileValidator.safeStoragePath("abc123", "materials/other/file.pdf"))
        assertFalse(MaterialFileValidator.safeStoragePath("abc123", "materials/abc123/../private.pdf"))
    }

    @Test
    fun newerServerStateWinsAndNewerLocalStateCanSync() {
        assertTrue(OfflineSyncPolicy.shouldApplyLocal(200L, 100L))
        assertTrue(OfflineSyncPolicy.shouldApplyLocal(200L, 200L))
        assertFalse(OfflineSyncPolicy.shouldApplyLocal(100L, 200L))
    }

    @Test
    fun migrationPreservesExistingWorkspaceRows() = runBlocking {
        context.deleteDatabase(DATABASE_NAME)
        legacyDatabase = Room.databaseBuilder(context, LegacyDatabaseV1::class.java, DATABASE_NAME)
            .allowMainThreadQueries()
            .build()
        val existing = WorkspaceEntity(
            id = "keep-me",
            title = "Existing workspace",
            courseCode = "CS-101",
            category = "Core",
            description = "Must remain after the migration",
            documentCount = 2,
            flashcardCount = 3,
            quizCount = 1,
            lastStudied = "Yesterday",
            isPinned = true
        )
        legacyDatabase!!.workspaceDao().insertWorkspace(existing)
        legacyDatabase!!.close()
        legacyDatabase = null

        migratedDatabase = Room.databaseBuilder(context, LearnovaDatabase::class.java, DATABASE_NAME)
            .addMigrations(
                LearnovaDatabase.MIGRATION_1_2,
                LearnovaDatabase.MIGRATION_2_3,
                LearnovaDatabase.MIGRATION_1_3,
                LearnovaDatabase.MIGRATION_3_4,
                LearnovaDatabase.MIGRATION_1_4,
                LearnovaDatabase.MIGRATION_4_5,
                LearnovaDatabase.MIGRATION_1_5,
                LearnovaDatabase.MIGRATION_5_6,
                LearnovaDatabase.MIGRATION_1_6,
                LearnovaDatabase.MIGRATION_6_7,
                LearnovaDatabase.MIGRATION_1_7,
                LearnovaDatabase.MIGRATION_2_7,
                LearnovaDatabase.MIGRATION_3_7,
                LearnovaDatabase.MIGRATION_4_7,
                LearnovaDatabase.MIGRATION_5_7
                LearnovaDatabase.MIGRATION_1_7
            )
            .allowMainThreadQueries()
            .build()
        val afterMigration = migratedDatabase!!.workspaceDao().getWorkspaceById("keep-me")
        assertEquals(existing, afterMigration)
        assertNotNull(migratedDatabase!!.materialDownloadDao())
    }

    companion object {
        private const val DATABASE_NAME = "offline_migration_test.db"
    }
}

@Database(
    entities = [
        WorkspaceEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        ChatMessageEntity::class,
        QuizEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LegacyDatabaseV1 : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
}
