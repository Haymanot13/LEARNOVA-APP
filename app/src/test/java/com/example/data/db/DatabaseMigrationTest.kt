package com.example.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationTest {

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    @Test
    fun testMigration5To6() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbFile = context.getDatabasePath("test_migration_direct.db")
        dbFile.delete()

        val sqliteDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqliteDb.version = 5
        sqliteDb.close()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name("test_migration_direct.db")
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {}
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    if (oldVersion == 5 && newVersion == 6) {
                        LearnovaDatabase.MIGRATION_5_6.migrate(db)
                    }
                }
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val writable = helper.writableDatabase

        val cursor = writable.query("SELECT name FROM sqlite_master WHERE type='table' AND name='answered_questions'")
        assertTrue(cursor.moveToFirst())
        cursor.close()
        helper.close()
        dbFile.delete()
    }
}
