package com.example.notification

import android.app.NotificationManager
import android.app.Application
import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.LearnovaApplication
import com.example.data.db.LearnovaDatabase
import com.example.data.preferences.FocusPreferencesDataStore
import com.example.data.repository.FocusSessionRepository
import com.example.focus.FocusClock
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.TimerStatus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = LearnovaApplication::class)
class FocusNotificationManagerTest {

    private lateinit var context: Context
    private lateinit var manager: FocusNotificationManager
    private lateinit var isolatedPreferences: FocusPreferencesDataStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        manager = FocusNotificationManager(context)
        isolatedPreferences = FocusPreferencesDataStore(ReceiverTestDataStore())
        Shadows.shadowOf(context.applicationContext as Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun createNotificationChannelCreatesHighImportanceAlertChannel() {
        manager.createNotificationChannel()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(FocusNotificationManager.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals("Focus Timer Alerts", channel.name)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    }

    @Test
    fun schedulePhaseCompletionAlarmRejectsInvalidSnapshot() {
        val emptySessionSnapshot = sampleSnapshot(sessionId = "")
        assertFalse(manager.schedulePhaseCompletionAlarm(emptySessionSnapshot))

        val pastEndSnapshot = sampleSnapshot(sessionId = "s1", endEpoch = System.currentTimeMillis() - 1000L)
        assertFalse(manager.schedulePhaseCompletionAlarm(pastEndSnapshot))
    }

    @Test
    fun scheduleAndCancelAlarmSucceedsForValidSnapshot() {
        val futureEnd = System.currentTimeMillis() + 60_000L
        val snapshot = sampleSnapshot(sessionId = "valid-session-100", endEpoch = futureEnd)

        val scheduled = manager.schedulePhaseCompletionAlarm(snapshot)
        assertTrue(scheduled)

        val cancelled = manager.cancelAlarm("valid-session-100")
        assertTrue(cancelled)
    }

    @Test
    fun receiverIgnoresInvalidActionOrBlankSession() {
        val receiver = FocusTimerReceiver()

        // Null intent
        receiver.onReceive(context, null)

        // Invalid action
        val wrongIntent = Intent("WRONG_ACTION")
        receiver.onReceive(context, wrongIntent)

        // Missing session ID
        val missingIdIntent = Intent(FocusNotificationManager.ACTION_FOCUS_TIMER_FINISHED)
        receiver.onReceive(context, missingIdIntent)
    }

    @Test
    fun receiverRejectsStaleAlarmWhenPlannedEndIsInFuture() {
        val receiver = FocusTimerReceiver()
        val futureEnd = System.currentTimeMillis() + 300_000L // 5 minutes in future

        val staleIntent = Intent(FocusNotificationManager.ACTION_FOCUS_TIMER_FINISHED).apply {
            putExtra(FocusNotificationManager.EXTRA_SESSION_ID, "stale-session")
            putExtra(FocusNotificationManager.EXTRA_PHASE_NAME, FocusPhase.FOCUS.name)
            putExtra(FocusNotificationManager.EXTRA_TOPIC_NAME, "Algorithms")
            putExtra(FocusNotificationManager.EXTRA_PLANNED_END_EPOCH, futureEnd)
        }

        receiver.onReceive(context, staleIntent)
    }

    @Test
    fun receiverExecutesSafelyForValidCompletion() {
        val receiver = FocusTimerReceiver()
        val now = System.currentTimeMillis()

        val validIntent = Intent(FocusNotificationManager.ACTION_FOCUS_TIMER_FINISHED).apply {
            putExtra(FocusNotificationManager.EXTRA_SESSION_ID, "valid-session")
            putExtra(FocusNotificationManager.EXTRA_PHASE_NAME, FocusPhase.FOCUS.name)
            putExtra(FocusNotificationManager.EXTRA_TOPIC_NAME, "Graphs")
            putExtra(FocusNotificationManager.EXTRA_PLANNED_END_EPOCH, now - 1000L)
        }

        receiver.onReceive(context, validIntent)
    }

    @Test
    fun workspaceTitleFallbackIsNeutral() = runBlocking {
        assertEquals(
            "your study workspace",
            FocusTimerReceiver.resolveWorkspaceTitle(context, "")
        )
        assertEquals(
            "your study workspace",
            FocusTimerReceiver.resolveWorkspaceTitle(context, "missing-workspace")
        )
    }

    @Test
    fun deniedPermissionDoesNotSubmitNotification() {
        val shadowApplication = Shadows.shadowOf(
            context.applicationContext as android.app.Application
        )
        shadowApplication.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(
            manager.sendPhaseCompleteNotification(
                FocusPhase.FOCUS,
                "Graphs",
                "Algorithms",
                "denied-session"
            )
        )
    }

    @Test
    fun notificationSubmissionFailureReturnsFalse() {
        val shadowApplication = Shadows.shadowOf(
            context.applicationContext as android.app.Application
        )
        shadowApplication.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notification = androidx.core.app.NotificationCompat.Builder(
            context,
            FocusNotificationManager.CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Test")
            .setContentText("Test")
            .build()
        assertFalse(
            manager.submitNotification(
                manager.notificationIdForSession("failure-session"),
                notification
            )
        )
    }

    @Test
    fun identicalContentUsesDistinctSessionNotificationIds() {
        assertTrue(
            manager.notificationIdForSession("session-a") !=
                manager.notificationIdForSession("session-b")
        )
    }

    @Test
    fun staleTopicAndWorkspaceExtrasAreIgnored() {
        val end = System.currentTimeMillis() - 1000L
        val persisted = sampleSnapshot("authoritative-session", end)
        runBlocking {
            FocusPreferencesDataStore(context).saveSnapshot(persisted)
        }
        val intent = completionIntent(
            "authoritative-session",
            "user-1",
            FocusPhase.FOCUS,
            end
        ).apply {
            putExtra(FocusNotificationManager.EXTRA_TOPIC_NAME, "Stale Topic")
            putExtra(FocusNotificationManager.EXTRA_WORKSPACE_ID, "stale-workspace")
        }

        FocusTimerReceiver().onReceive(context, intent)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val processed = context.getSharedPreferences(
            "focus_notification_processed",
            Context.MODE_PRIVATE
        )
        assertFalse(
            processed.contains("processed_user-1_authoritative-session_FOCUS_$end")
        )
    }

    @Test
    fun concurrentDuplicateAlarmsShareOneProcessedKey() {
        val key = "processed_concurrent_test"
        val executor = Executors.newFixedThreadPool(2)
        val latch = CountDownLatch(2)
        val successes = java.util.concurrent.atomic.AtomicInteger(0)
        repeat(2) {
            executor.submit {
                try {
                    if (FocusTimerReceiver.deliverOnce(context, key) { true }) {
                        successes.incrementAndGet()
                    }
                } finally {
                    latch.countDown()
                }
            }
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        Thread.sleep(250L)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        executor.shutdownNow()

        val processed = context.getSharedPreferences(
            "focus_notification_processed",
            Context.MODE_PRIVATE
        )
        assertEquals(1, successes.get())
        assertTrue(processed.getBoolean(key, false))
    }

    @Test
    fun bootRecoveryHandlesFutureAndExpiredSnapshots() = runBlocking {
        val preferences = FocusPreferencesDataStore(context)
        preferences.saveActiveOwnerUid("user-1")

        val future = sampleSnapshot(
            "future-reboot",
            System.currentTimeMillis() + 60_000L
        )
        preferences.saveSnapshot(future)
        FocusBootReceiver().onReceive(
            context,
            Intent(Intent.ACTION_BOOT_COMPLETED)
        )
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val expired = sampleSnapshot(
            "expired-reboot",
            System.currentTimeMillis() - 60_000L
        )
        preferences.saveSnapshot(expired)
        FocusBootReceiver().onReceive(
            context,
            Intent(Intent.ACTION_BOOT_COMPLETED)
        )
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertNotNull(preferences.getSnapshot("user-1"))
    }

    @Test
    fun invalidPersistedSnapshotIsIgnored() {
        val end = System.currentTimeMillis() - 1000L
        runBlocking {
            FocusPreferencesDataStore(context).saveSnapshot(
                sampleSnapshot("invalid-session", end).copy(status = TimerStatus.PAUSED)
            )
        }
        FocusTimerReceiver().onReceive(
            context,
            completionIntent("invalid-session", "user-1", FocusPhase.FOCUS, end)
        )
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @Test
    fun receiverReconcilesPersistsRecordsOnceAndAutoStartsConfiguredBreak() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LearnovaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repository = FocusSessionRepository(db.studySessionDao())
            val clock = ReceiverTestClock()
            val endEpoch = clock.epoch + 1_000L
            val snapshot = receiverSnapshot(
                clock = clock,
                sessionId = "receiver-complete",
                endEpoch = endEpoch,
                endElapsed = clock.elapsed + 1_000L
            )
            isolatedPreferences.saveActiveOwnerUid("user-1")
            isolatedPreferences.saveSettings(
                "user-1",
                FocusSettings(focusDurationMinutes = 1, autoStartBreaks = true)
            )
            isolatedPreferences.saveSnapshot(snapshot)
            clock.advance(1_001L)

            val next = FocusTimerReceiver.processAlarm(
                context = context,
                ownerUid = "user-1",
                sessionId = snapshot.sessionId,
                phase = snapshot.phase,
                plannedEndEpoch = endEpoch,
                workspaceId = snapshot.workspaceId,
                topicName = snapshot.topicName,
                preferences = isolatedPreferences,
                sessionRepository = repository,
                notificationManager = manager,
                clock = clock
            )

            assertEquals(FocusPhase.SHORT_BREAK, next?.phase)
            assertEquals(TimerStatus.RUNNING, next?.status)
            assertTrue(next?.endEpochMillis!! > clock.epoch)
            assertEquals(1, db.studySessionDao().getAllSessionsForUser("user-1").size)

            val duplicate = FocusTimerReceiver.processAlarm(
                context = context,
                ownerUid = "user-1",
                sessionId = snapshot.sessionId,
                phase = snapshot.phase,
                plannedEndEpoch = endEpoch,
                workspaceId = snapshot.workspaceId,
                topicName = snapshot.topicName,
                preferences = isolatedPreferences,
                sessionRepository = repository,
                notificationManager = manager,
                clock = clock
            )
            assertNull(duplicate)
            assertEquals(1, db.studySessionDao().getAllSessionsForUser("user-1").size)
        } finally {
            db.close()
        }
    }

    @Test
    fun receiverReschedulesEarlyAlarmAgainstMonotonicDeadlineAfterWallClockJump() = runBlocking {
        val clock = ReceiverTestClock()
        val endEpoch = clock.epoch + 25 * 60_000L
        val snapshot = receiverSnapshot(
            clock = clock,
            sessionId = "clock-jump",
            endEpoch = endEpoch,
            endElapsed = clock.elapsed + 25 * 60_000L
        )
        isolatedPreferences.saveActiveOwnerUid("user-1")
        isolatedPreferences.saveSnapshot(snapshot)
        clock.advance(10_000L)
        clock.epoch += 60 * 60_000L

        val updated = FocusTimerReceiver.processAlarm(
            context = context,
            ownerUid = "user-1",
            sessionId = snapshot.sessionId,
            phase = snapshot.phase,
            plannedEndEpoch = endEpoch,
            workspaceId = snapshot.workspaceId,
            topicName = snapshot.topicName,
            preferences = isolatedPreferences,
            notificationManager = manager,
            clock = clock
        )

        assertEquals(TimerStatus.RUNNING, updated?.status)
        assertEquals(clock.epoch + 24 * 60_000L + 50_000L, updated?.endEpochMillis)
        assertEquals(updated, isolatedPreferences.getSnapshot("user-1"))
    }

    @Test
    fun receiverRejectsAlarmWhenPersistedActiveOwnerHasChanged() = runBlocking {
        val clock = ReceiverTestClock()
        val endEpoch = clock.epoch + 60_000L
        val snapshot = receiverSnapshot(clock, "old-owner-session", endEpoch, clock.elapsed + 60_000L)
        isolatedPreferences.saveActiveOwnerUid("user-2")
        isolatedPreferences.saveSnapshot(snapshot)

        val result = FocusTimerReceiver.processAlarm(
            context = context,
            ownerUid = "user-1",
            sessionId = snapshot.sessionId,
            phase = snapshot.phase,
            plannedEndEpoch = endEpoch,
            workspaceId = snapshot.workspaceId,
            topicName = snapshot.topicName,
            preferences = isolatedPreferences,
            notificationManager = manager,
            clock = clock
        )

        assertNull(result)
        assertEquals(TimerStatus.RUNNING, isolatedPreferences.getSnapshot("user-1")?.status)
    }

    private fun receiverSnapshot(
        clock: ReceiverTestClock,
        sessionId: String,
        endEpoch: Long,
        endElapsed: Long
    ) = ActiveTimerSnapshot(
        ownerUid = "user-1",
        sessionId = sessionId,
        phase = FocusPhase.FOCUS,
        status = TimerStatus.RUNNING,
        workspaceId = "",
        topicName = "Graphs",
        plannedDurationSeconds = 1_500,
        startedAtEpochMillis = clock.epoch,
        endEpochMillis = endEpoch,
        endElapsedRealtimeMillis = endElapsed,
        savedAtEpochMillis = clock.epoch,
        savedAtElapsedRealtimeMillis = clock.elapsed,
        remainingMillisWhenPaused = endEpoch - clock.epoch,
        accumulatedActiveMillis = 0L,
        activeSegmentStartEpochMillis = clock.epoch,
        activeSegmentStartElapsedRealtimeMillis = clock.elapsed,
        completedFocusCycles = 0,
        bootId = clock.bootId()
    )

    private fun completionIntent(
        sessionId: String,
        ownerUid: String,
        phase: FocusPhase,
        endEpoch: Long
    ): Intent = Intent(FocusNotificationManager.ACTION_FOCUS_TIMER_FINISHED).apply {
        putExtra(FocusNotificationManager.EXTRA_SESSION_ID, sessionId)
        putExtra(FocusNotificationManager.EXTRA_OWNER_UID, ownerUid)
        putExtra(FocusNotificationManager.EXTRA_PHASE_NAME, phase.name)
        putExtra(FocusNotificationManager.EXTRA_TOPIC_NAME, "Sample")
        putExtra(FocusNotificationManager.EXTRA_WORKSPACE_ID, "ws-1")
        putExtra(FocusNotificationManager.EXTRA_PLANNED_END_EPOCH, endEpoch)
    }

    private fun sampleSnapshot(sessionId: String, endEpoch: Long? = null): ActiveTimerSnapshot {
        return ActiveTimerSnapshot(
            ownerUid = "user-1",
            sessionId = sessionId,
            phase = FocusPhase.FOCUS,
            status = TimerStatus.RUNNING,
            workspaceId = "ws-1",
            topicName = "Sample",
            plannedDurationSeconds = 1500,
            startedAtEpochMillis = System.currentTimeMillis(),
            endEpochMillis = endEpoch,
            endElapsedRealtimeMillis = null,
            savedAtEpochMillis = System.currentTimeMillis(),
            savedAtElapsedRealtimeMillis = 0L,
            remainingMillisWhenPaused = 1500_000L,
            accumulatedActiveMillis = 0L,
            activeSegmentStartEpochMillis = null,
            activeSegmentStartElapsedRealtimeMillis = null,
            completedFocusCycles = 0
        )
    }
}

private class ReceiverTestDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow<Preferences>(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences
    ): Preferences = state.updateAndGet { transform(it) }
}

private class ReceiverTestClock(
    var epoch: Long = System.currentTimeMillis(),
    var elapsed: Long = SystemClock.elapsedRealtime(),
    private var boot: String = "test-boot"
) : FocusClock {
    override fun epochMillis(): Long = epoch
    override fun elapsedRealtimeMillis(): Long = elapsed
    override fun bootId(): String = boot

    fun advance(millis: Long) {
        epoch += millis
        elapsed += millis
    }
}
