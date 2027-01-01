package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        TopicAttemptEntity::class,
StudySessionEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class LearnovaDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun documentDao(): DocumentDao
    abstract fun documentChunkDao(): DocumentChunkDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun quizDao(): QuizDao
    abstract fun cachedMaterialDao(): CachedMaterialDao
    abstract fun materialDownloadDao(): MaterialDownloadDao
    abstract fun studentMaterialStateDao(): StudentMaterialStateDao
    abstract fun pendingMaterialSyncDao(): PendingMaterialSyncDao
    abstract fun documentEmbeddingDao(): DocumentEmbeddingDao
    abstract fun topicAttemptDao(): TopicAttemptDao
abstract fun studySessionDao(): StudySessionDao

    companion object {
        @Volatile
        private var INSTANCE: LearnovaDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_materials (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS material_downloads (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS student_material_state (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_material_sync (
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
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS document_embeddings (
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
        }

        internal val MIGRATION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_materials (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS material_downloads (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS student_material_state (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_material_sync (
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS document_embeddings (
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
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!columnExists(db, "documents", "localFilePath")) {
                    db.execSQL("ALTER TABLE documents ADD COLUMN localFilePath TEXT NOT NULL DEFAULT ''")
                }
                if (!columnExists(db, "documents", "fileSizeBytes")) {
                    db.execSQL("ALTER TABLE documents ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        internal val MIGRATION_1_4 = object : Migration(1, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_3.migrate(db)
                MIGRATION_3_4.migrate(db)
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!columnExists(db, "documents", "chapterNumber")) {
                    db.execSQL("ALTER TABLE documents ADD COLUMN chapterNumber INTEGER NOT NULL DEFAULT 1")
                }
                if (!columnExists(db, "workspaces", "academicYear")) {
                    db.execSQL("ALTER TABLE workspaces ADD COLUMN academicYear TEXT NOT NULL DEFAULT '2026'")
                }
                if (!columnExists(db, "workspaces", "semester")) {
                    db.execSQL("ALTER TABLE workspaces ADD COLUMN semester TEXT NOT NULL DEFAULT 'Semester II'")
                }
            }
        }

        internal val MIGRATION_1_5 = object : Migration(1, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_4.migrate(db)
                MIGRATION_4_5.migrate(db)
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS topic_attempts (
                        id TEXT NOT NULL PRIMARY KEY,
                        ownerUid TEXT NOT NULL,
                        workspaceId TEXT NOT NULL,
                        documentId TEXT NOT NULL,
                        topicName TEXT NOT NULL,
                        isCorrect INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_1_6 = object : Migration(1, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        internal val MIGRATION_2_6 = object : Migration(2, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        internal val MIGRATION_3_6 = object : Migration(3, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        internal val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {

        // Document bookmarks
        if (tableExists(db, "documents") && !columnExists(db, "documents", "isBookmarked")) {
            db.execSQL(
                "ALTER TABLE documents ADD COLUMN isBookmarked INTEGER NOT NULL DEFAULT 0"
            )
        }

        // Study sessions
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS study_sessions (
                    id TEXT NOT NULL PRIMARY KEY,
                    ownerUid TEXT NOT NULL,
                    workspaceId TEXT NOT NULL,
                    topicName TEXT NOT NULL,
                    mode TEXT NOT NULL,
                    plannedDurationSeconds INTEGER NOT NULL,
                    actualDurationSeconds INTEGER NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    endedAtMillis INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    cycleIndex INTEGER NOT NULL,
                    notes TEXT NOT NULL DEFAULT ''
                )
            """.trimIndent()
        )

        db.execSQL("""
            CREATE INDEX IF NOT EXISTS index_study_sessions_ownerUid_startedAtMillis
            ON study_sessions (ownerUid, startedAtMillis)
        """)

        db.execSQL("""
            CREATE INDEX IF NOT EXISTS index_study_sessions_ownerUid_workspaceId
            ON study_sessions (ownerUid, workspaceId)
        """)

        // File organization
        if (tableExists(db, "workspaces") && !columnExists(db, "workspaces", "academicYear")) {
            db.execSQL(
                "ALTER TABLE workspaces ADD COLUMN academicYear TEXT NOT NULL DEFAULT 'Unsorted'"
            )
        }

        if (tableExists(db, "workspaces") && !columnExists(db, "workspaces", "semester")) {
            db.execSQL(
                "ALTER TABLE workspaces ADD COLUMN semester TEXT NOT NULL DEFAULT 'Unsorted'"
            )
        }

    }
}

        internal val MIGRATION_1_7 = object : Migration(1, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        internal val MIGRATION_2_7 = object : Migration(2, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        internal val MIGRATION_3_7 = object : Migration(3, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        internal val MIGRATION_4_7 = object : Migration(4, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        internal val MIGRATION_5_7 = object : Migration(5, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_5_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        private fun columnExists(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            var cursor: android.database.Cursor? = null
            return try {
                cursor = db.query("PRAGMA table_info($table)")
                var found = false
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex != -1 && cursor.getString(nameIndex) == column) {
                        found = true
                        break
                    }
                }
                found
            } catch (_: Exception) {
                false
            } finally {
                cursor?.close()
            }
        }

        private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean {
            var cursor: android.database.Cursor? = null
            return try {
                cursor = db.query(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
                    arrayOf(table)
                )
                cursor.moveToFirst()
            } catch (_: Exception) {
                false
            } finally {
                cursor?.close()
            }
        }

        fun getDatabase(context: Context): LearnovaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LearnovaDatabase::class.java,
                    "learnova_academic_vault.db"
                )
                    .addMigrations(
                        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_1_3, MIGRATION_1_4,
                        MIGRATION_3_4, MIGRATION_4_5, MIGRATION_1_5, MIGRATION_5_6,
                        MIGRATION_1_6, MIGRATION_2_6, MIGRATION_3_6, MIGRATION_4_6,
                        MIGRATION_6_7, MIGRATION_1_7, MIGRATION_2_7, MIGRATION_3_7,
                        MIGRATION_4_7, MIGRATION_5_7
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
