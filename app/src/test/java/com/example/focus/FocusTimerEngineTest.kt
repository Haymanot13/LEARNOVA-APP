package com.example.focus

import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.StudySessionStatus
import com.example.model.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private class FakeFocusClock(
    var epoch: Long = 1_700_000_000_000L,
    var elapsed: Long = 100_000L,
    var boot: String = "boot-a"
) : FocusClock {
    override fun epochMillis(): Long = epoch
    override fun elapsedRealtimeMillis(): Long = elapsed
    override fun bootId(): String = boot

    fun advance(millis: Long) {
        epoch += millis
        elapsed += millis
    }
}

class FocusTimerEngineTest {

    @Test
    fun startPauseResumeTracksAccurateDurationUsingElapsedRealtimeEvenIfWallClockChanges() {
        val clock = FakeFocusClock()
        var counter = 0
        val engine = FocusTimerEngine(clock) { "uuid-${++counter}" }
        val settings = FocusSettings(focusDurationMinutes = 25)

        val idle = engine.createIdleSnapshot("u1", FocusPhase.FOCUS, settings, workspaceId = "ws-1", topicName = "Trees")
        val started = engine.start(idle, settings)
        assertEquals(TimerStatus.RUNNING, started.snapshot.status)
        assertEquals("uuid-1", started.snapshot.sessionId)

        // Advance 10 real seconds, while jumping wall clock backwards by 1 hour
        clock.elapsed += 10_000L
        clock.epoch -= 3_600_000L
        val remainingDuringRun = engine.computeRemainingMillis(started.snapshot)
        assertEquals((25 * 60 - 10) * 1_000L, remainingDuringRun)

        // Pause after 10s
        val paused = engine.pause(started.snapshot)
        assertEquals(TimerStatus.PAUSED, paused.snapshot.status)
        assertEquals((25 * 60 - 10) * 1_000L, paused.remainingMillis)
        assertEquals(10_000L, paused.snapshot.accumulatedActiveMillis)

        // Wait 5 minutes while paused
        clock.advance(300_000L)

        // Resume keeps the same UUID and accumulates next segment
        val resumed = engine.start(paused.snapshot, settings)
        assertEquals("uuid-1", resumed.snapshot.sessionId)
        clock.advance(60_000L)

        // Reconcile before completion keeps running
        val mid = engine.reconcile(resumed.snapshot, settings)
        assertEquals(TimerStatus.RUNNING, mid.snapshot.status)
        assertNull(mid.sessionToPersist)

        // Finish remaining time
        clock.advance(mid.remainingMillis + 5_000L)
        val done = engine.reconcile(mid.snapshot, settings)
        assertEquals(TimerStatus.PHASE_COMPLETE, done.snapshot.status)
        assertNotNull(done.sessionToPersist)
        assertEquals("uuid-1", done.sessionToPersist!!.id)
        assertEquals(StudySessionStatus.COMPLETED, done.sessionToPersist.status)
        assertEquals(25 * 60, done.sessionToPersist.actualDurationSeconds)

        // Reconciling again does NOT emit a duplicate session
        val doneAgain = engine.reconcile(done.snapshot, settings)
        assertNull(doneAgain.sessionToPersist)
    }

    @Test
    fun rebootFallsBackToEpochMillisForProcessDeathRecovery() {
        val clock = FakeFocusClock(epoch = 1_700_000_000_000L, elapsed = 500_000L)
        val engine = FocusTimerEngine(clock) { "reboot-uuid" }
        val settings = FocusSettings(focusDurationMinutes = 5)

        val started = engine.start(engine.createIdleSnapshot("u1", FocusPhase.FOCUS, settings), settings)
        // Simulate reboot: elapsedRealtime resets lower than saved value, epoch advances 2 minutes
        clock.elapsed = 10_000L
        clock.epoch += 120_000L
        clock.boot = "boot-b"

        assertEquals(180_000L, engine.computeRemainingMillis(started.snapshot))
        val rebased = engine.reconcile(started.snapshot, settings).snapshot
        assertEquals("boot-b", rebased.bootId)
        assertEquals(clock.epoch + 180_000L, rebased.endEpochMillis)

        // Simulate epoch passing the end time
        clock.epoch += 200_000L
        val done = engine.reconcile(started.snapshot, settings)
        assertEquals(TimerStatus.PHASE_COMPLETE, done.snapshot.status)
        assertEquals("reboot-uuid", done.sessionToPersist?.id)
    }

    @Test
    fun finishAndSaveRespectsSixtySecondMinimumThreshold() {
        val clock = FakeFocusClock()
        val engine = FocusTimerEngine(clock) { "cancel-uuid" }
        val settings = FocusSettings(focusDurationMinutes = 25)

        val startedShort = engine.start(engine.createIdleSnapshot("u1", FocusPhase.FOCUS, settings), settings)
        clock.advance(59_000L)
        val discarded = engine.finishAndSave(startedShort.snapshot, settings)
        assertNull(discarded.sessionToPersist)
        assertEquals(TimerStatus.IDLE, discarded.snapshot.status)

        val startedValid = engine.start(engine.createIdleSnapshot("u1", FocusPhase.FOCUS, settings), settings)
        clock.advance(60_000L)
        val saved = engine.finishAndSave(startedValid.snapshot, settings, notes = "Reviewed trees")
        assertNotNull(saved.sessionToPersist)
        assertEquals(StudySessionStatus.CANCELLED, saved.sessionToPersist!!.status)
        assertEquals(60, saved.sessionToPersist!!.actualDurationSeconds)
        assertEquals("Reviewed trees", saved.sessionToPersist!!.notes)
        assertEquals(TimerStatus.IDLE, saved.snapshot.status)
    }

    @Test
    fun breakPhaseDoesNotPersistStudySessionAndAdvancesCycleCorrectly() {
        val clock = FakeFocusClock()
        val engine = FocusTimerEngine(clock) { "break-uuid" }
        val settings = FocusSettings(focusDurationMinutes = 25, shortBreakMinutes = 5, longBreakMinutes = 15, sessionsBeforeLongBreak = 2)

        assertEquals(FocusPhase.SHORT_BREAK, engine.nextPhaseAfter(FocusPhase.FOCUS, 1, settings.sessionsBeforeLongBreak))
        assertEquals(FocusPhase.LONG_BREAK, engine.nextPhaseAfter(FocusPhase.FOCUS, 2, settings.sessionsBeforeLongBreak))
        assertEquals(FocusPhase.FOCUS, engine.nextPhaseAfter(FocusPhase.LONG_BREAK, 2, settings.sessionsBeforeLongBreak))

        val brk = engine.start(engine.createIdleSnapshot("u1", FocusPhase.SHORT_BREAK, settings, completedFocusCycles = 1), settings)
        clock.advance(5 * 60_000L)
        val done = engine.reconcile(brk.snapshot, settings)
        assertEquals(TimerStatus.PHASE_COMPLETE, done.snapshot.status)
        assertNull(done.sessionToPersist)
        assertEquals(1, done.snapshot.completedFocusCycles)
    }

    @Test
    fun rebootWithPostBootUptimeExceedingSavedElapsedUsesEpochClock() {
        val clock = FakeFocusClock(epoch = 1_700_000_000_000L, elapsed = 10_000L)
        val engine = FocusTimerEngine(clock) { "reboot-high-uptime-uuid" }
        val settings = FocusSettings(focusDurationMinutes = 25)

        val started = engine.start(engine.createIdleSnapshot("u1", FocusPhase.FOCUS, settings), settings)
        // Simulate reboot: uptime later reaches 30s (>= saved 10s), while real wall clock moved 20 minutes forward
        clock.elapsed = 30_000L
        clock.epoch += 20 * 60_000L
        clock.boot = "boot-b"

        assertEquals(5 * 60_000L, engine.computeRemainingMillis(started.snapshot))
        assertEquals(20 * 60_000L, engine.computeElapsedActiveMillis(started.snapshot))
    }

    @Test
    fun sameBootForwardClockChangeKeepsMonotonicDeadlineAndRebasesAlarmEpoch() {
        val clock = FakeFocusClock()
        val settings = FocusSettings(focusDurationMinutes = 25)
        val engine = FocusTimerEngine(clock) { "clock-forward" }
        val started = engine.start(engine.createIdleSnapshot("u1", settings = settings), settings)

        clock.elapsed += 10_000L
        clock.epoch += 60 * 60_000L

        assertEquals(24 * 60_000L + 50_000L, engine.computeRemainingMillis(started.snapshot))
        assertEquals(10_000L, engine.computeElapsedActiveMillis(started.snapshot))

        val reconciled = engine.reconcile(started.snapshot, settings)
        assertEquals(TimerStatus.RUNNING, reconciled.snapshot.status)
        assertEquals(clock.epoch + reconciled.remainingMillis, reconciled.snapshot.endEpochMillis)
        assertEquals("boot-a", reconciled.snapshot.bootId)
    }

    @Test
    fun sameBootBackwardClockChangeKeepsMonotonicDeadlineAndRebasesAlarmEpoch() {
        val clock = FakeFocusClock()
        val settings = FocusSettings(focusDurationMinutes = 25)
        val engine = FocusTimerEngine(clock) { "clock-backward" }
        val started = engine.start(engine.createIdleSnapshot("u1", settings = settings), settings)

        clock.elapsed += 10_000L
        clock.epoch -= 60 * 60_000L

        val reconciled = engine.reconcile(started.snapshot, settings)
        assertEquals(24 * 60_000L + 50_000L, reconciled.remainingMillis)
        assertEquals(clock.epoch + reconciled.remainingMillis, reconciled.snapshot.endEpochMillis)
        assertEquals(10_000L, engine.computeElapsedActiveMillis(reconciled.snapshot))
    }

    @Test
    fun finishAndSaveAtZeroRemainingRecordsCompletedInsteadOfCancelled() {
        val clock = FakeFocusClock()
        val engine = FocusTimerEngine(clock) { "zero-rem-uuid" }
        val settings = FocusSettings(focusDurationMinutes = 1)

        val started = engine.start(engine.createIdleSnapshot("u1", FocusPhase.FOCUS, settings), settings)
        clock.advance(60_000L)

        val result = engine.finishAndSave(started.snapshot, settings)
        assertEquals(TimerStatus.PHASE_COMPLETE, result.snapshot.status)
        assertEquals(StudySessionStatus.COMPLETED, result.sessionToPersist?.status)
        assertEquals(60, result.sessionToPersist?.actualDurationSeconds)
    }

    @Test
    fun formatTimeRoundsUpPartialSecondsAndSupportsHours() {
        assertEquals("00:00", FocusTimerEngine.formatTime(0L))
        assertEquals("00:01", FocusTimerEngine.formatTime(100L))
        assertEquals("25:00", FocusTimerEngine.formatTime(25 * 60_000L))
        assertEquals("1:05:09", FocusTimerEngine.formatTime((3600 + 5 * 60 + 9) * 1_000L))
        assertEquals(60, FocusTimerEngine.MIN_CANCELLED_SAVE_SECONDS)
    }
}
