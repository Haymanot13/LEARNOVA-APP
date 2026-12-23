package com.example.focus

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.data.preferences.FocusPreferencesDataStore
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.TimerStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow<Preferences>(emptyPreferences())
    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        return state.updateAndGet { current -> transform(current) }
    }
}

class FocusPreferencesDataStoreTest {

    @Test
    fun settingsAndSnapshotsAreScopedPerUser() = runTest {
        val store = FocusPreferencesDataStore(InMemoryPreferencesDataStore())

        // Defaults
        assertEquals(FocusSettings(), store.getSettings("user-a"))
        assertNull(store.getSnapshot("user-a"))

        // Save user-a settings & snapshot
        val customA = FocusSettings(
            focusDurationMinutes = 50,
            shortBreakMinutes = 10,
            longBreakMinutes = 20,
            sessionsBeforeLongBreak = 3,
            dailyGoalMinutes = 180,
            autoStartBreaks = true,
            autoStartFocus = false
        )
        store.saveSettings("user-a", customA)
        val snapA = ActiveTimerSnapshot(
            ownerUid = "user-a",
            sessionId = "sess-a",
            phase = FocusPhase.FOCUS,
            status = TimerStatus.RUNNING,
            workspaceId = "ws-1",
            topicName = "OS Scheduling",
            plannedDurationSeconds = 3000,
            startedAtEpochMillis = 1000L,
            endEpochMillis = 3_001_000L,
            endElapsedRealtimeMillis = 3_000_500L,
            savedAtEpochMillis = 1000L,
            savedAtElapsedRealtimeMillis = 500L,
            remainingMillisWhenPaused = 3_000_000L,
            accumulatedActiveMillis = 0L,
            activeSegmentStartEpochMillis = 1000L,
            activeSegmentStartElapsedRealtimeMillis = 500L,
            completedFocusCycles = 1,
            sessionRecorded = false
        )
        store.saveSnapshot(snapA)

        // User-b sees clean defaults and no snapshot
        assertEquals(FocusSettings(), store.getSettings("user-b"))
        assertNull(store.getSnapshot("user-b"))

        // User-a restores exact values
        assertEquals(customA, store.getSettings("user-a"))
        assertEquals(snapA, store.getSnapshot("user-a"))

        // Clear user-a snapshot does not alter settings
        store.clearSnapshot("user-a")
        assertNull(store.getSnapshot("user-a"))
        assertEquals(customA, store.getSettings("user-a"))
    }
}
