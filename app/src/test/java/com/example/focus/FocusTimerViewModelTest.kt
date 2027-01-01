package com.example.focus

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.LearnovaApplication
import com.example.data.db.LearnovaDatabase
import com.example.data.preferences.FocusPreferencesDataStore
import com.example.data.repository.FocusSessionRepository
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.StudySessionStatus
import com.example.model.TimerStatus
import com.example.ui.viewmodel.FocusTimerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeVmClock(
    var epoch: Long = 1_700_000_000_000L,
    var elapsed: Long = 50_000L
) : FocusClock {
    override fun epochMillis(): Long = epoch
    override fun elapsedRealtimeMillis(): Long = elapsed

    fun advance(millis: Long) {
        epoch += millis
        elapsed += millis
    }
}

private class TestPrefsDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow<Preferences>(emptyPreferences())
    private var nextUpdateGate: Pair<CompletableDeferred<Unit>, CompletableDeferred<Unit>>? = null

    fun holdNextUpdate(): Pair<CompletableDeferred<Unit>, CompletableDeferred<Unit>> {
        return Pair(
            CompletableDeferred<Unit>(),
            CompletableDeferred<Unit>()
        ).also { nextUpdateGate = it }
    }

    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val gate = nextUpdateGate
        nextUpdateGate = null
        if (gate != null) {
            gate.first.complete(Unit)
            gate.second.await()
        }
        return state.updateAndGet { transform(it) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = LearnovaApplication::class)
class FocusTimerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var db: LearnovaDatabase
    private lateinit var repository: FocusSessionRepository
    private lateinit var prefsStore: FocusPreferencesDataStore
    private lateinit var testDataStore: TestPrefsDataStore
    private lateinit var clock: FakeVmClock
    private lateinit var app: Application
    private val createdViewModels = mutableListOf<FocusTimerViewModel>()

    private fun createVm(ownerUid: String, engine: FocusTimerEngine): FocusTimerViewModel {
        createdViewModels.forEach { it.setOwnerUid("") }
        createdViewModels.clear()
        return FocusTimerViewModel(app, ownerUid, repository, prefsStore, engine, clock, db.topicAttemptDao()).also {
            createdViewModels += it
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, LearnovaDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        repository = FocusSessionRepository(db.studySessionDao())
        testDataStore = TestPrefsDataStore()
        prefsStore = FocusPreferencesDataStore(testDataStore)
        clock = FakeVmClock()
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { it.setOwnerUid("") }
        createdViewModels.clear()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun completedSessionIsPersistedOnceAcrossRestoreAndReconcile() = runTest {
        val engine = FocusTimerEngine(clock) { "vm-uuid-1" }
        val vm = createVm("student-a", engine)
        testDispatcher.scheduler.runCurrent()

        vm.updateSettings(FocusSettings(focusDurationMinutes = 1))
        testDispatcher.scheduler.runCurrent()
        vm.selectWorkspace("ws-algo")
        testDispatcher.scheduler.runCurrent()
        vm.updateTopicName("Dijkstra")
        testDispatcher.scheduler.runCurrent()

        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        assertEquals(TimerStatus.RUNNING, vm.uiState.value.status)

        // Simulate app backgrounded past completion
        clock.advance(65_000L)
        vm.onAppResumed()
        testDispatcher.scheduler.runCurrent()

        assertEquals(TimerStatus.PHASE_COMPLETE, vm.uiState.value.status)
        val saved = repository.observeRecentSessions("student-a").first()
        assertEquals(1, saved.size)
        assertEquals("vm-uuid-1", saved.single().id)
        assertEquals(StudySessionStatus.COMPLETED, saved.single().status)

        // Calling onAppResumed again and restoring a new ViewModel must not duplicate the session
        vm.onAppResumed()
        testDispatcher.scheduler.runCurrent()
        val restoredVm = createVm("student-a", engine)
        testDispatcher.scheduler.runCurrent()
        assertEquals(TimerStatus.PHASE_COMPLETE, restoredVm.uiState.value.status)
        assertEquals(1, db.studySessionDao().getAllSessionsForUser("student-a").size)
    }

    @Test
    fun accountSwitchIsolatesHistoryAndTimerState() = runTest {
        val engine = FocusTimerEngine(clock) { "acct-uuid" }
        val vm = createVm("student-a", engine)
        testDispatcher.scheduler.runCurrent()

        vm.updateSettings(FocusSettings(focusDurationMinutes = 1))
        testDispatcher.scheduler.runCurrent()
        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        clock.advance(60_000L)
        vm.finishAndSave("Finished A")
        testDispatcher.scheduler.runCurrent()

        assertEquals(1, db.studySessionDao().getAllSessionsForUser("student-a").size)

        // Switch to student-b
        vm.setOwnerUid("student-b")
        testDispatcher.scheduler.runCurrent()

        assertEquals("student-b", vm.uiState.value.ownerUid)
        assertEquals(TimerStatus.IDLE, vm.uiState.value.status)
        assertEquals(FocusPhase.FOCUS, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.recentSessions.isEmpty())
        assertEquals(0, vm.uiState.value.dailySummary.focusedSecondsToday)

        // Logout clears state
        vm.setOwnerUid("")
        testDispatcher.scheduler.runCurrent()
        assertEquals("", vm.uiState.value.ownerUid)
        assertTrue(vm.uiState.value.recentSessions.isEmpty())
    }

    @Test
    fun accountSwitchCancelsRunningTimerAndPreservesPreviousSnapshot() = runTest {
        val engine = FocusTimerEngine(clock) { "switch-uuid" }
        val vm = createVm("student-a", engine)
        testDispatcher.scheduler.runCurrent()

        vm.updateSettings(FocusSettings(focusDurationMinutes = 1))
        testDispatcher.scheduler.runCurrent()
        vm.selectWorkspace("ws-a")
        testDispatcher.scheduler.runCurrent()
        vm.updateTopicName("Previous Topic")
        testDispatcher.scheduler.runCurrent()
        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        assertEquals(TimerStatus.RUNNING, vm.uiState.value.status)

        vm.setOwnerUid("student-b")
        testDispatcher.scheduler.runCurrent()

        assertEquals("student-b", vm.uiState.value.ownerUid)
        assertEquals(TimerStatus.IDLE, vm.uiState.value.status)
        assertEquals(
            "ws-a",
            prefsStore.getSnapshot("student-a")?.workspaceId
        )
        assertEquals(
            "Previous Topic",
            prefsStore.getSnapshot("student-a")?.topicName
        )
        assertEquals(TimerStatus.RUNNING, prefsStore.getSnapshot("student-a")?.status)
    }

    @Test
    fun inFlightStartCannotPublishOrScheduleAfterOwnerChanges() = runTest {
        val engine = FocusTimerEngine(clock) { "race-session" }
        val vm = createVm("student-a", engine)
        testDispatcher.scheduler.runCurrent()

        val updateGate = testDataStore.holdNextUpdate()
        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        updateGate.first.await()

        vm.setOwnerUid("student-b")
        testDispatcher.scheduler.runCurrent()
        val ownersAfterSwitch = mutableListOf<String>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect { ownersAfterSwitch += it.ownerUid }
        }

        updateGate.second.complete(Unit)
        testDispatcher.scheduler.runCurrent()
        assertEquals("student-b", vm.uiState.value.ownerUid)
        assertFalse(ownersAfterSwitch.contains("student-a"))
        collector.cancel()
    }

    @Test
    fun cancelledSessionBelowSixtySecondsIsNotSaved() = runTest {
        val engine = FocusTimerEngine(clock) { "short-uuid" }
        val vm = createVm("student-c", engine)
        testDispatcher.scheduler.runCurrent()

        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        clock.advance(30_000L)
        vm.finishAndSave()
        testDispatcher.scheduler.runCurrent()

        assertEquals(TimerStatus.IDLE, vm.uiState.value.status)
        assertTrue(db.studySessionDao().getAllSessionsForUser("student-c").isEmpty())
    }

    @Test
    fun topicEditWhileRunningPersistsAcrossRestore() = runTest {
        val engine = FocusTimerEngine(clock) { "topic-uuid" }
        val vm = createVm("student-t", engine)
        testDispatcher.scheduler.runCurrent()

        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        vm.updateTopicName("Heap Sort")
        testDispatcher.scheduler.runCurrent()

        val restored = createVm("student-t", engine)
        testDispatcher.scheduler.runCurrent()
        assertEquals("Heap Sort", restored.uiState.value.topicName)
        restored.setOwnerUid("")
        testDispatcher.scheduler.runCurrent()
    }

    @Test
    fun onAppResumedRefreshesDailySummaryAfterMidnight() = runTest {
        val engine = FocusTimerEngine(clock) { "midnight-uuid" }
        val vm = createVm("student-m", engine)
        testDispatcher.scheduler.runCurrent()

        vm.updateSettings(FocusSettings(focusDurationMinutes = 1))
        testDispatcher.scheduler.runCurrent()
        vm.startOrResume()
        testDispatcher.scheduler.runCurrent()
        clock.advance(60_000L)
        vm.onAppResumed()
        testDispatcher.scheduler.runCurrent()
        assertEquals(60, vm.uiState.value.dailySummary.focusedSecondsToday)

        // Advance clock by 25 hours (next day)
        clock.advance(25 * 60 * 60_000L)
        vm.onAppResumed()
        testDispatcher.scheduler.runCurrent()

        assertEquals(0, vm.uiState.value.dailySummary.focusedSecondsToday)
        assertEquals(0, vm.uiState.value.dailySummary.completedSessionsToday)
    }
}
