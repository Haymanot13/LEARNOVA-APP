package com.example

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.core.TopicWeaknessEngine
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
import com.example.data.db.WorkspaceDao
import com.example.data.db.WorkspaceEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = LearnovaApplication::class)
class TopicWeaknessTest {

    @Test
    fun testTopicNormalization() {
        assertEquals("General", TopicWeaknessEngine.normalizeTopic("   "))
        assertEquals("General", TopicWeaknessEngine.normalizeTopic("Passage"))
        assertEquals("General", TopicWeaknessEngine.normalizeTopic("PASSAGE"))
        assertEquals("AVL Trees", TopicWeaknessEngine.normalizeTopic("  AVL Trees  "))
    }

    @Test
    fun testWeaknessScoringZeroAttempts() {
        val weakness = TopicWeaknessEngine.calculateWeakness(emptyList())
        assertEquals(1.0, weakness, 0.0001)
    }

    @Test
    fun testWeaknessScoringThreeWrongAnswers() {
        // 3 wrong answers: false, false, false
        // weights: w0=1.0, w1=1.5, w2=2.25
        // weighted error sum = 1.0*1 + 1.5*1 + 2.25*1 = 4.75
        // prior = 0.5, weight = 2.0 -> prior term = 1.0
        // numerator = 4.75 + 1.0 = 5.75
        // denominator = 4.75 + 2.0 = 6.75
        // weakness = 5.75 / 6.75 ≈ 0.85185
        val weakness = TopicWeaknessEngine.calculateWeakness(listOf(false, false, false))
        val expectedNumerator = 5.75
        val expectedDenominator = 6.75
        val expectedWeakness = expectedNumerator / expectedDenominator
        assertEquals(expectedWeakness, weakness, 0.0001)
    }

    @Test
    fun testMigration5To6() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "v5_to_v6_test.db"
        context.deleteDatabase(dbName)

        val v5Db = Room.databaseBuilder(context, LegacyDatabaseV5::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        v5Db.workspaceDao().insertWorkspace(
            WorkspaceEntity(
                id = "ws1",
                title = "Test",
                courseCode = "CS101",
                category = "Test",
                description = "Desc",
                documentCount = 1,
                flashcardCount = 1,
                quizCount = 1,
                lastStudied = "Today",
                isPinned = true
            )
        )
        v5Db.close()

        val v6Db = Room.databaseBuilder(context, LearnovaDatabase::class.java, dbName)
            .addMigrations(
                LearnovaDatabase.MIGRATION_1_2,
                LearnovaDatabase.MIGRATION_2_3,
                LearnovaDatabase.MIGRATION_1_3,
                LearnovaDatabase.MIGRATION_1_4,
                LearnovaDatabase.MIGRATION_3_4,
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
                LearnovaDatabase.MIGRATION_5_7,
                LearnovaDatabase.MIGRATION_6_7,
                LearnovaDatabase.MIGRATION_1_7
            )
            .allowMainThreadQueries()
            .build()

        val count = v6Db.topicAttemptDao().getAttemptsForWorkspace("user1", "ws1").size
        assertEquals(0, count)
        v6Db.close()
    }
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
        DocumentEmbeddingEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class LegacyDatabaseV5 : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
}
