package com.example.focus

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.LearnovaApplication
import com.example.data.db.CachedMaterialEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.DocumentChunkEntity
import com.example.data.db.DocumentEmbeddingEntity
import com.example.data.db.DocumentEntity
import com.example.data.db.LearnovaDatabase
import com.example.data.db.MaterialDownloadEntity
import com.example.data.db.PendingMaterialSyncEntity
import com.example.data.db.QuizEntity
import com.example.data.db.StudentMaterialStateEntity
import com.example.data.db.StudySessionEntity
import com.example.data.db.TopicAttemptDao
import com.example.data.db.TopicAttemptEntity
import com.example.data.db.WorkspaceDao
import com.example.data.db.WorkspaceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = LearnovaApplication::class)
class FocusSessionMigrationAndDaoTest {

    private var openDb: RoomDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        openDb = null
    }

    @Test
    fun migration6To7PreservesExistingDataIndexesAndAllowsInsert() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "focus_v6_to_v7_test.db"
        context.deleteDatabase(dbName)

        val v6Db = Room.databaseBuilder(context, LegacyDatabaseV6::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        openDb = v6Db

        val ws = WorkspaceEntity(
            id = "ws-keep",
            title = "Algorithms",
            courseCode = "CS-301",
            category = "Core",
            description = "Algorithms course",
            documentCount = 1,
            flashcardCount = 0,
            quizCount = 1,
            lastStudied = "Today",
            isPinned = true
        )
        v6Db.workspaceDao().insertWorkspace(ws)
        v6Db.topicAttemptDao().insertAttempt(
            TopicAttemptEntity(
                id = "att-1",
                ownerUid = "user-a",
                workspaceId = "ws-keep",
                documentId = "doc-1",
                topicName = "Graphs",
                isCorrect = true,
                timestamp = 1_000L
            )
        )
        v6Db.close()
        openDb = null

        val v7Db = buildV7(context, dbName)
        openDb = v7Db

        assertEquals(ws, v7Db.workspaceDao().getWorkspaceById("ws-keep"))
        assertEquals(1, v7Db.topicAttemptDao().getAttemptsForWorkspace("user-a", "ws-keep").size)
        assertStudySessionIndexesExist(v7Db)

        val inserted = v7Db.studySessionDao().insertSession(
            sampleSession(id = "sess-1", ownerUid = "user-a", workspaceId = "ws-keep")
        )
        assertTrue(inserted > 0L)
        assertEquals(1, v7Db.studySessionDao().getAllSessionsForUser("user-a").size)
    }

    @Test
    fun migration2To7PreservesWorkspaceCreatesIndexesAndAllowsInsert() = runBlocking {
        verifyLegacySqliteMigrationToV7(version = 2, dbName = "focus_v2_to_v7_test.db")
    }

    @Test
    fun migration3To7PreservesWorkspaceCreatesIndexesAndAllowsInsert() = runBlocking {
        verifyLegacySqliteMigrationToV7(version = 3, dbName = "focus_v3_to_v7_test.db")
    }

    @Test
    fun migration4To7PreservesWorkspaceCreatesIndexesAndAllowsInsert() = runBlocking {
        verifyLegacySqliteMigrationToV7(version = 4, dbName = "focus_v4_to_v7_test.db")
    }

    private suspend fun verifyLegacySqliteMigrationToV7(version: Int, dbName: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL(
            """
            CREATE TABLE workspaces (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                courseCode TEXT NOT NULL,
                category TEXT NOT NULL,
                description TEXT NOT NULL,
                documentCount INTEGER NOT NULL,
                flashcardCount INTEGER NOT NULL,
                quizCount INTEGER NOT NULL,
                lastStudied TEXT NOT NULL,
                isPinned INTEGER NOT NULL
            )
            """.trimIndent()
        )
        val docsColumns = if (version >= 4) {
            """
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
            fileSizeBytes INTEGER NOT NULL DEFAULT 0
            """.trimIndent()
        } else {
            """
            id TEXT NOT NULL PRIMARY KEY,
            workspaceId TEXT NOT NULL,
            title TEXT NOT NULL,
            fileName TEXT NOT NULL,
            fileType TEXT NOT NULL,
            pageCount INTEGER NOT NULL,
            fileSizeFormatted TEXT NOT NULL,
            isVectorized INTEGER NOT NULL,
            createdAt TEXT NOT NULL,
            excerpt TEXT NOT NULL
            """.trimIndent()
        }
        rawDb.execSQL("CREATE TABLE documents ($docsColumns)")
        rawDb.execSQL(
            """
            CREATE TABLE document_chunks (
                id TEXT NOT NULL PRIMARY KEY,
                documentId TEXT NOT NULL,
                workspaceId TEXT NOT NULL,
                documentTitle TEXT NOT NULL,
                pageNumber INTEGER NOT NULL,
                slideNumber INTEGER NOT NULL,
                heading TEXT NOT NULL,
                text TEXT NOT NULL,
                tokenCount INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE chat_messages (
                id TEXT NOT NULL PRIMARY KEY,
                workspaceId TEXT NOT NULL,
                sender TEXT NOT NULL,
                content TEXT NOT NULL,
                timestamp TEXT NOT NULL,
                modelName TEXT NOT NULL,
                isZeroEgress INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE quizzes (
                id TEXT NOT NULL PRIMARY KEY,
                workspaceId TEXT NOT NULL,
                title TEXT NOT NULL,
                topic TEXT NOT NULL,
                difficulty TEXT NOT NULL,
                questionCount INTEGER NOT NULL,
                createdAt TEXT NOT NULL,
                lastScorePercent INTEGER
            )
            """.trimIndent()
        )
        // Tables added in v1->v2
        rawDb.execSQL(
            """
            CREATE TABLE cached_materials (
                materialId TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                description TEXT NOT NULL,
                departmentId TEXT NOT NULL,
                departmentName TEXT NOT NULL,
                courseId TEXT NOT NULL,
                courseName TEXT NOT NULL,
                academicYear TEXT NOT NULL,
                semester TEXT NOT NULL,
                fileName TEXT NOT NULL,
                fileType TEXT NOT NULL,
                fileSize INTEGER NOT NULL,
                storagePath TEXT NOT NULL,
                uploadedBy TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                isPublished INTEGER NOT NULL,
                cachedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE material_downloads (
                ownerUid TEXT NOT NULL,
                materialId TEXT NOT NULL,
                status TEXT NOT NULL,
                localFilePath TEXT,
                bytesDownloaded INTEGER NOT NULL,
                totalBytes INTEGER NOT NULL,
                downloadedAt INTEGER,
                updatedAt INTEGER NOT NULL,
                errorMessage TEXT,
                PRIMARY KEY(ownerUid, materialId)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE student_material_state (
                ownerUid TEXT NOT NULL,
                materialId TEXT NOT NULL,
                isFavorite INTEGER NOT NULL,
                lastPage INTEGER NOT NULL,
                readingProgress REAL NOT NULL,
                localUpdatedAt INTEGER NOT NULL,
                serverUpdatedAt INTEGER NOT NULL,
                PRIMARY KEY(ownerUid, materialId)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE pending_material_sync (
                ownerUid TEXT NOT NULL,
                materialId TEXT NOT NULL,
                isFavorite INTEGER NOT NULL,
                lastPage INTEGER NOT NULL,
                readingProgress REAL NOT NULL,
                updatedAt INTEGER NOT NULL,
                retryCount INTEGER NOT NULL,
                PRIMARY KEY(ownerUid, materialId)
            )
            """.trimIndent()
        )
        if (version >= 3) {
            rawDb.execSQL(
                """
                CREATE TABLE document_embeddings (
                    chunkId TEXT NOT NULL,
                    documentId TEXT NOT NULL,
                    workspaceId TEXT NOT NULL,
                    modelIdentifier TEXT NOT NULL,
                    dimensions INTEGER NOT NULL,
                    embeddingVector BLOB NOT NULL,
                    PRIMARY KEY(chunkId, modelIdentifier)
                )
                """.trimIndent()
            )
        }
        rawDb.execSQL(
            """
            INSERT INTO workspaces (id, title, courseCode, category, description, documentCount, flashcardCount, quizCount, lastStudied, isPinned)
            VALUES ('ws-v$version', 'Legacy Course v$version', 'CS-$version', 'Core', 'Desc', 0, 0, 0, 'Today', 1)
            """.trimIndent()
        )
        rawDb.version = version
        rawDb.close()

        val v7Db = buildV7(context, dbName)
        openDb = v7Db

        val preserved = v7Db.workspaceDao().getWorkspaceById("ws-v$version")
        assertEquals("Legacy Course v$version", preserved?.title)
        assertStudySessionIndexesExist(v7Db)

        val inserted = v7Db.studySessionDao().insertSession(
            sampleSession(id = "sess-from-v$version", ownerUid = "user-v$version", workspaceId = "ws-v$version")
        )
        assertTrue(inserted > 0L)
        assertEquals(1, v7Db.studySessionDao().getAllSessionsForUser("user-v$version").size)
        v7Db.close()
        openDb = null
    }

    private fun assertStudySessionIndexesExist(db: LearnovaDatabase) {
        val indexNames = mutableSetOf<String>()
        db.openHelper.readableDatabase.query("PRAGMA index_list('study_sessions')").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx != -1) {
                    indexNames.add(cursor.getString(nameIdx))
                }
            }
        }
        assertTrue(
            "Expected index_study_sessions_ownerUid_startedAtMillis in $indexNames",
            indexNames.contains("index_study_sessions_ownerUid_startedAtMillis")
        )
        assertTrue(
            "Expected index_study_sessions_ownerUid_workspaceId in $indexNames",
            indexNames.contains("index_study_sessions_ownerUid_workspaceId")
        )
    }

    @Test
    fun duplicateSessionIdIsIgnoredAndUsersAreIsolated() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LearnovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        openDb = db
        val dao = db.studySessionDao()

        val firstInsert = dao.insertSession(
            sampleSession(id = "dup-uuid", ownerUid = "user-a", workspaceId = "ws-1", actualSeconds = 1500)
        )
        val duplicateInsert = dao.insertSession(
            sampleSession(id = "dup-uuid", ownerUid = "user-a", workspaceId = "ws-1", actualSeconds = 999)
        )
        val userBSession = dao.insertSession(
            sampleSession(id = "user-b-uuid", ownerUid = "user-b", workspaceId = "ws-2", actualSeconds = 600)
        )

        assertTrue(firstInsert > 0L)
        assertEquals(-1L, duplicateInsert)
        assertTrue(userBSession > 0L)

        val userASessions = dao.observeRecentSessions("user-a").first()
        val userBSessions = dao.observeRecentSessions("user-b").first()
        assertEquals(1, userASessions.size)
        assertEquals(1500, userASessions.single().actualDurationSeconds)
        assertEquals(1, userBSessions.size)
        assertEquals("user-b-uuid", userBSessions.single().id)

        // Delete with wrong owner does nothing
        dao.deleteSession("user-b", "dup-uuid")
        assertEquals(1, dao.getAllSessionsForUser("user-a").size)
        assertNull(dao.getSessionById("user-b", "dup-uuid"))

        // Aggregated totals remain isolated
        val totalsA = dao.observeWorkspaceFocusTotals("user-a").first()
        assertEquals(1, totalsA.size)
        assertEquals(1500, totalsA.single().totalFocusedSeconds)
        assertEquals(600, dao.getTotalFocusedSecondsForWorkspace("user-b", "ws-2"))
    }

    @Test
    fun focusSessionsSinceFiltersByModeAndEndTimestamp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LearnovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        openDb = db
        val dao = db.studySessionDao()

        dao.insertSession(sampleSession("old", "u1", "ws1", startedAt = 1_000L, endedAt = 2_000L))
        // Started before boundary, ended after boundary -> must be included to align with streak date
        dao.insertSession(sampleSession("cross-midnight", "u1", "ws1", startedAt = 4_000L, endedAt = 6_000L))
        dao.insertSession(sampleSession("new", "u1", "ws1", startedAt = 10_000L, endedAt = 11_000L))
        dao.insertSession(
            sampleSession("brk", "u1", "ws1", mode = "SHORT_BREAK", startedAt = 12_000L, endedAt = 12_300L)
        )

        val sinceFive = dao.observeFocusSessionsSince("u1", 5_000L).first()
        assertEquals(listOf("new", "cross-midnight"), sinceFive.map { it.id })
    }

    private fun buildV7(context: Context, dbName: String): LearnovaDatabase =
        Room.databaseBuilder(context, LearnovaDatabase::class.java, dbName)
            .addMigrations(
                LearnovaDatabase.MIGRATION_1_2,
                LearnovaDatabase.MIGRATION_2_3,
                LearnovaDatabase.MIGRATION_1_3,
                LearnovaDatabase.MIGRATION_3_4,
                LearnovaDatabase.MIGRATION_4_5,
                LearnovaDatabase.MIGRATION_1_5,
                LearnovaDatabase.MIGRATION_5_6,
                LearnovaDatabase.MIGRATION_1_6,
                LearnovaDatabase.MIGRATION_2_6,
                LearnovaDatabase.MIGRATION_3_6,
                LearnovaDatabase.MIGRATION_4_6,
                LearnovaDatabase.MIGRATION_6_7,
                LearnovaDatabase.MIGRATION_1_7,
                LearnovaDatabase.MIGRATION_2_7,
                LearnovaDatabase.MIGRATION_3_7,
                LearnovaDatabase.MIGRATION_4_7,
                LearnovaDatabase.MIGRATION_5_7
            )
            .allowMainThreadQueries()
            .build()

    private fun sampleSession(
        id: String,
        ownerUid: String,
        workspaceId: String,
        mode: String = "FOCUS",
        actualSeconds: Int = 1500,
        startedAt: Long = 10_000L,
        endedAt: Long = 11_500L,
        status: String = "COMPLETED"
    ) = StudySessionEntity(
        id = id,
        ownerUid = ownerUid,
        workspaceId = workspaceId,
        topicName = "Dynamic Programming",
        mode = mode,
        plannedDurationSeconds = 1500,
        actualDurationSeconds = actualSeconds,
        startedAtMillis = startedAt,
        endedAtMillis = endedAt,
        status = status,
        cycleIndex = 1,
        notes = ""
    )
}

@Database(
    entities = [
        WorkspaceEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        ChatMessageEntity::class,
        QuizEntity::class,
        CachedMaterialEntity::class,
        MaterialDownloadEntity::class,
        StudentMaterialStateEntity::class,
        PendingMaterialSyncEntity::class,
        DocumentEmbeddingEntity::class,
        TopicAttemptEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class LegacyDatabaseV6 : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun topicAttemptDao(): TopicAttemptDao
}
