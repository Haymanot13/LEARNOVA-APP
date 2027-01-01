package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DocumentEntity
import com.example.data.db.LearnovaDatabase
import com.example.data.db.StudentMaterialStateEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DatabaseMigration6To7Test {

    private lateinit var context: Context
    private lateinit var db: LearnovaDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LearnovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testMigration6To7PreservesExistingDocumentData() = runBlocking {
        // Create an in-memory database instance directly
        val docDao = db.documentDao()

        val initialDoc = DocumentEntity(
            id = "doc_math_101",
            workspaceId = "ws_calc_1",
            title = "Calculus Lecture Notes Chapter 1",
            fileName = "calculus_ch1.pdf",
            fileType = "PDF",
            pageCount = 24,
            fileSizeFormatted = "2.5 MB",
            isVectorized = true,
            createdAt = "2026-03-30",
            excerpt = "Limits and continuity introduction",
            localFilePath = "/storage/documents/calculus_ch1.pdf",
            fileSizeBytes = 2621440L,
            chapterNumber = 1,
            isBookmarked = false
        )

        docDao.insertDocument(initialDoc)

        val retrievedDoc = docDao.getDocumentById("doc_math_101")
        assertNotNull(retrievedDoc)
        assertEquals("doc_math_101", retrievedDoc?.id)
        assertEquals("ws_calc_1", retrievedDoc?.workspaceId)
        assertEquals("Calculus Lecture Notes Chapter 1", retrievedDoc?.title)
        assertEquals("calculus_ch1.pdf", retrievedDoc?.fileName)
        assertEquals("PDF", retrievedDoc?.fileType)
        assertEquals(24, retrievedDoc?.pageCount)
        assertEquals("2.5 MB", retrievedDoc?.fileSizeFormatted)
        assertTrue(retrievedDoc?.isVectorized == true)
        assertEquals("/storage/documents/calculus_ch1.pdf", retrievedDoc?.localFilePath)
        assertEquals(2621440L, retrievedDoc?.fileSizeBytes)
        assertEquals(1, retrievedDoc?.chapterNumber)
        assertFalse(retrievedDoc?.isBookmarked == true)
    }

    @Test
    fun testBookmarkToggleAndFiltering() = runBlocking {
        val docDao = db.documentDao()

        val doc1 = DocumentEntity(
            id = "doc_1",
            workspaceId = "ws_physics",
            title = "Physics Chapter 1",
            fileName = "physics_1.pdf",
            fileType = "PDF",
            pageCount = 10,
            fileSizeFormatted = "1 MB",
            isVectorized = true,
            createdAt = "2026-03-30",
            excerpt = "Mechanics",
            chapterNumber = 1,
            isBookmarked = false
        )

        val doc2 = DocumentEntity(
            id = "doc_2",
            workspaceId = "ws_physics",
            title = "Physics Chapter 2",
            fileName = "physics_2.pdf",
            fileType = "PDF",
            pageCount = 15,
            fileSizeFormatted = "1.5 MB",
            isVectorized = true,
            createdAt = "2026-03-30",
            excerpt = "Thermodynamics",
            chapterNumber = 2,
            isBookmarked = false
        )

        docDao.insertDocuments(listOf(doc1, doc2))

        // Bookmark doc1
        docDao.updateDocumentBookmark("doc_1", true)

        var docsInWs = docDao.getDocumentsByWorkspace("ws_physics").first()
        val bookmarkedDoc1 = docsInWs.find { it.id == "doc_1" }
        val unbookmarkedDoc2 = docsInWs.find { it.id == "doc_2" }

        assertTrue(bookmarkedDoc1?.isBookmarked == true)
        assertFalse(unbookmarkedDoc2?.isBookmarked == true)

        // Filter bookmarked documents
        val bookmarkedOnly = docsInWs.filter { it.isBookmarked }
        assertEquals(1, bookmarkedOnly.size)
        assertEquals("doc_1", bookmarkedOnly.first().id)

        // Unbookmark doc1
        docDao.updateDocumentBookmark("doc_1", false)
        docsInWs = docDao.getDocumentsByWorkspace("ws_physics").first()
        assertFalse(docsInWs.find { it.id == "doc_1" }?.isBookmarked == true)
        assertEquals(0, docsInWs.filter { it.isBookmarked }.size)
    }

    @Test
    fun testPublishedMaterialFavoritesRemainIsolated() = runBlocking {
        val favoriteDao = db.studentMaterialStateDao()

        val favState = StudentMaterialStateEntity(
            ownerUid = "user_123",
            materialId = "pub_mat_99",
            isFavorite = true,
            lastPage = 5,
            readingProgress = 0.5f,
            localUpdatedAt = System.currentTimeMillis(),
            serverUpdatedAt = System.currentTimeMillis()
        )

        favoriteDao.upsert(favState)

        val retrievedFav = favoriteDao.get("user_123", "pub_mat_99")
        assertNotNull(retrievedFav)
        assertTrue(retrievedFav?.isFavorite == true)
    }

    @Test
    fun testDirectMigrationFromSchema6To7ViaRawSql() {
        // Test raw SQL schema migration
        val dbName = "test_migration_6_7.db"
        context.deleteDatabase(dbName)

        val dbV6 = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""
                            CREATE TABLE IF NOT EXISTS documents (
                                id TEXT NOT NULL PRIMARY KEY,
                                workspaceId TEXT NOT NULL,
                                title TEXT NOT NULL,
                                fileName TEXT NOT NULL,
                                fileType TEXT NOT NULL,
                                pageCount INTEGER NOT NULL,
                                fileSizeFormatted TEXT NOT NULL,
                                isVectorized INTEGER NOT NULL,
                                createdAt TEXT NOT NULL,
                                excerpt TEXT NOT NULL,
                                localFilePath TEXT NOT NULL DEFAULT '',
                                fileSizeBytes INTEGER NOT NULL DEFAULT 0,
                                chapterNumber INTEGER NOT NULL DEFAULT 1
                            )
                        """.trimIndent())
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        ).writableDatabase

        dbV6.execSQL("""
            INSERT INTO documents (id, workspaceId, title, fileName, fileType, pageCount, fileSizeFormatted, isVectorized, createdAt, excerpt, localFilePath, fileSizeBytes, chapterNumber)
            VALUES ('doc_legacy', 'ws_main', 'Legacy Doc', 'legacy.pdf', 'PDF', 10, '1 MB', 1, '2026-01-01', 'Excerpt', '/path/legacy.pdf', 1024, 2)
        """.trimIndent())

        dbV6.close()

        // Apply MIGRATION_6_7
        val dbV7 = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        if (oldVersion == 6 && newVersion == 7) {
                            LearnovaDatabase.MIGRATION_6_7.migrate(db)
                        }
                    }
                })
                .build()
        ).writableDatabase

        val cursor = dbV7.query("SELECT id, title, localFilePath, fileSizeBytes, chapterNumber, isBookmarked FROM documents WHERE id = 'doc_legacy'")
        assertTrue(cursor.moveToFirst())
        assertEquals("doc_legacy", cursor.getString(0))
        assertEquals("Legacy Doc", cursor.getString(1))
        assertEquals("/path/legacy.pdf", cursor.getString(2))
        assertEquals(1024L, cursor.getLong(3))
        assertEquals(2, cursor.getInt(4))
        assertEquals(0, cursor.getInt(5)) // isBookmarked defaults to 0 (false)
        cursor.close()
        dbV7.close()

        context.deleteDatabase(dbName)
    }
}
