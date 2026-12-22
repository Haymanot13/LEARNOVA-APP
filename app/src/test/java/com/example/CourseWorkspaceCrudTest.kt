package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.LearnovaRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CourseWorkspaceCrudTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun testCourseWorkspaceCreateReadUpdateDelete() = runBlocking {
        val repo = LearnovaRepository(context)

        // Create
        val created = repo.createWorkspace(
            title = "Machine Learning & Neural Networks",
            courseCode = "CS-410",
            category = "Core Module",
            description = "Deep learning, CNNs, and transformers."
        )
        assertNotNull(created)
        assertEquals("CS-410", created.courseCode)

        // Read
        val list = repo.workspaces.first()
        assertTrue(list.any { it.id == created.id })

        // Update
        repo.updateWorkspace(
            workspaceId = created.id,
            title = "Advanced Machine Learning",
            courseCode = "CS-410",
            category = "Elective",
            description = "Updated course description."
        )
        val updatedList = repo.workspaces.first()
        val updated = updatedList.firstOrNull { it.id == created.id }
        assertNotNull(updated)
        assertEquals("Advanced Machine Learning", updated?.title)

        // Delete
        repo.deleteWorkspace(created.id)
        val finalList = repo.workspaces.first()
        assertTrue(finalList.none { it.id == created.id })
    }
}
