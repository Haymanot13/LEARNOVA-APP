package com.example.focus

import android.os.SystemClock
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.StudySession
import com.example.model.StudySessionStatus
import com.example.model.TimerStatus
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

interface FocusClock {
    fun epochMillis(): Long
    fun elapsedRealtimeMillis(): Long
}

object SystemFocusClock : FocusClock {
    override fun epochMillis(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()
}

data class TimerTransitionResult(
    val snapshot: ActiveTimerSnapshot,
    val remainingMillis: Long,
    val sessionToPersist: StudySession? = null,
    val shouldAutoStartNextPhase: Boolean = false
)

/**
 * Pure, drift-free Pomodoro timer state machine.
 *
 * Uses [FocusClock.elapsedRealtimeMillis] for accurate runtime countdowns (immune to wall-clock
 * adjustments) and falls back to [FocusClock.epochMillis] if a reboot resets the monotonic clock.
 */
class FocusTimerEngine(
    private val clock: FocusClock = SystemFocusClock,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) {
    fun createIdleSnapshot(
        ownerUid: String,
        phase: FocusPhase = FocusPhase.FOCUS,
        settings: FocusSettings = FocusSettings(),
        workspaceId: String = "",
        topicName: String = "",
        completedFocusCycles: Int = 0
    ): ActiveTimerSnapshot {
        val nowEpoch = clock.epochMillis()
        val nowElapsed = clock.elapsedRealtimeMillis()
        val plannedSeconds = settings.durationSecondsFor(phase)
        return ActiveTimerSnapshot(
            ownerUid = ownerUid,
            sessionId = "",
            phase = phase,
            status = TimerStatus.IDLE,
            workspaceId = workspaceId,
            topicName = topicName.trim(),
            plannedDurationSeconds = plannedSeconds,
            startedAtEpochMillis = 0L,
            endEpochMillis = null,
            endElapsedRealtimeMillis = null,
            savedAtEpochMillis = nowEpoch,
            savedAtElapsedRealtimeMillis = nowElapsed,
            remainingMillisWhenPaused = plannedSeconds * 1_000L,
            accumulatedActiveMillis = 0L,
            activeSegmentStartEpochMillis = null,
            activeSegmentStartElapsedRealtimeMillis = null,
            completedFocusCycles = completedFocusCycles.coerceAtLeast(0),
            sessionRecorded = false
        )
    }

    fun start(
        current: ActiveTimerSnapshot,
        settings: FocusSettings,
        workspaceId: String = current.workspaceId,
        topicName: String = current.topicName
    ): TimerTransitionResult {
        val nowEpoch = clock.epochMillis()
        val nowElapsed = clock.elapsedRealtimeMillis()

        val durationMillis = if (current.status == TimerStatus.PAUSED && current.remainingMillisWhenPaused > 0L) {
            current.remainingMillisWhenPaused
        } else {
            settings.durationSecondsFor(current.phase) * 1_000L
        }
        val isResume = current.status == TimerStatus.PAUSED && current.sessionId.isNotBlank()
        val sessionId = if (isResume) current.sessionId else idGenerator()
        val plannedSeconds = if (isResume) current.plannedDurationSeconds else settings.durationSecondsFor(current.phase)
        val startedAt = if (isResume && current.startedAtEpochMillis > 0L) current.startedAtEpochMillis else nowEpoch
        val accumulated = if (isResume) current.accumulatedActiveMillis else 0L
        val recorded = if (isResume) current.sessionRecorded else false

        val updated = current.copy(
            sessionId = sessionId,
            status = TimerStatus.RUNNING,
            workspaceId = workspaceId,
            topicName = topicName.trim(),
            plannedDurationSeconds = plannedSeconds,
            startedAtEpochMillis = startedAt,
            endEpochMillis = nowEpoch + durationMillis,
            endElapsedRealtimeMillis = nowElapsed + durationMillis,
            savedAtEpochMillis = nowEpoch,
            savedAtElapsedRealtimeMillis = nowElapsed,
            remainingMillisWhenPaused = durationMillis,
            accumulatedActiveMillis = accumulated,
            activeSegmentStartEpochMillis = nowEpoch,
            activeSegmentStartElapsedRealtimeMillis = nowElapsed,
            sessionRecorded = recorded
        )
        return TimerTransitionResult(updated, remainingMillis = durationMillis)
    }

    fun pause(current: ActiveTimerSnapshot): TimerTransitionResult {
        if (current.status != TimerStatus.RUNNING) {
            return TimerTransitionResult(current, remainingMillis = computeRemainingMillis(current))
        }
        val nowEpoch = clock.epochMillis()
        val nowElapsed = clock.elapsedRealtimeMillis()
        val remaining = computeRemainingMillis(current, nowEpoch, nowElapsed)
        val segmentElapsed = computeActiveSegmentMillis(current, nowEpoch, nowElapsed)

        if (remaining <= 0L) {
            return completeRunningSession(current, nowEpoch, nowElapsed)
        }

        val updated = current.copy(
            status = TimerStatus.PAUSED,
            endEpochMillis = null,
            endElapsedRealtimeMillis = null,
            savedAtEpochMillis = nowEpoch,
            savedAtElapsedRealtimeMillis = nowElapsed,
            remainingMillisWhenPaused = remaining,
            accumulatedActiveMillis = current.accumulatedActiveMillis + segmentElapsed,
            activeSegmentStartEpochMillis = null,
            activeSegmentStartElapsedRealtimeMillis = null
        )
        return TimerTransitionResult(updated, remainingMillis = remaining)
    }

    fun reconcile(current: ActiveTimerSnapshot, settings: FocusSettings = FocusSettings()): TimerTransitionResult {
        if (current.status != TimerStatus.RUNNING) {
            return TimerTransitionResult(current, remainingMillis = computeRemainingMillis(current))
        }
        val nowEpoch = clock.epochMillis()
        val nowElapsed = clock.elapsedRealtimeMillis()
        val remaining = computeRemainingMillis(current, nowEpoch, nowElapsed)
        if (remaining > 0L) {
            return TimerTransitionResult(current, remainingMillis = remaining)
        }
        val completed = completeRunningSession(current, nowEpoch, nowElapsed)
        val autoStart = when (current.phase) {
            FocusPhase.FOCUS -> settings.autoStartBreaks
            FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> settings.autoStartFocus
        }
        return completed.copy(shouldAutoStartNextPhase = autoStart)
    }

    /**
     * Explicit "Finish & Save" action for cancelling an active/paused focus session.
     * Saves only when phase is [FocusPhase.FOCUS] and at least [MIN_CANCELLED_SAVE_SECONDS] (60s)
     * of actual focus time have elapsed, and the session has not already been recorded.
     */
    fun finishAndSave(
        current: ActiveTimerSnapshot,
        settings: FocusSettings,
        notes: String = ""
    ): TimerTransitionResult {
        val nowEpoch = clock.epochMillis()
        val nowElapsed = clock.elapsedRealtimeMillis()
        if (current.status == TimerStatus.RUNNING && computeRemainingMillis(current, nowEpoch, nowElapsed) <= 0L) {
            return completeRunningSession(current, nowEpoch, nowElapsed)
        }
        val activeSegment = if (current.status == TimerStatus.RUNNING) {
            computeActiveSegmentMillis(current, nowEpoch, nowElapsed)
        } else {
            0L
        }
        val totalActiveMillis = current.accumulatedActiveMillis + activeSegment
        val actualSeconds = (totalActiveMillis / 1_000L).toInt().coerceAtLeast(0)

        val canPersist = current.phase == FocusPhase.FOCUS &&
            current.sessionId.isNotBlank() &&
            !current.sessionRecorded &&
            actualSeconds >= MIN_CANCELLED_SAVE_SECONDS

        val session = if (canPersist) {
            val startedAt = if (current.startedAtEpochMillis > 0L) current.startedAtEpochMillis else nowEpoch - totalActiveMillis
            StudySession(
                id = current.sessionId,
                ownerUid = current.ownerUid,
                workspaceId = current.workspaceId,
                topicName = current.topicName,
                phase = FocusPhase.FOCUS,
                plannedDurationSeconds = current.plannedDurationSeconds,
                actualDurationSeconds = actualSeconds.coerceAtMost(current.plannedDurationSeconds),
                startedAtMillis = startedAt,
                endedAtMillis = nowEpoch.coerceAtLeast(startedAt),
                status = StudySessionStatus.CANCELLED,
                cycleIndex = nextCycleIndex(current.completedFocusCycles, settings.sessionsBeforeLongBreak),
                notes = notes.trim()
            )
        } else {
            null
        }

        val reset = createIdleSnapshot(
            ownerUid = current.ownerUid,
            phase = FocusPhase.FOCUS,
            settings = settings,
            workspaceId = current.workspaceId,
            topicName = current.topicName,
            completedFocusCycles = current.completedFocusCycles
        )
        return TimerTransitionResult(
            snapshot = reset,
            remainingMillis = reset.remainingMillisWhenPaused,
            sessionToPersist = session
        )
    }

    fun reset(current: ActiveTimerSnapshot, settings: FocusSettings): TimerTransitionResult {
        val reset = createIdleSnapshot(
            ownerUid = current.ownerUid,
            phase = current.phase,
            settings = settings,
            workspaceId = current.workspaceId,
            topicName = current.topicName,
            completedFocusCycles = current.completedFocusCycles
        )
        return TimerTransitionResult(reset, remainingMillis = reset.remainingMillisWhenPaused)
    }

    fun selectPhase(
        current: ActiveTimerSnapshot,
        phase: FocusPhase,
        settings: FocusSettings
    ): TimerTransitionResult {
        val updated = createIdleSnapshot(
            ownerUid = current.ownerUid,
            phase = phase,
            settings = settings,
            workspaceId = current.workspaceId,
            topicName = current.topicName,
            completedFocusCycles = current.completedFocusCycles
        )
        return TimerTransitionResult(updated, remainingMillis = updated.remainingMillisWhenPaused)
    }

    fun skipToNextPhase(
        current: ActiveTimerSnapshot,
        settings: FocusSettings
    ): TimerTransitionResult {
        val nextPhase = nextPhaseAfter(
            completedPhase = current.phase,
            completedFocusCycles = current.completedFocusCycles,
            sessionsBeforeLongBreak = settings.sessionsBeforeLongBreak
        )
        val nextSnapshot = createIdleSnapshot(
            ownerUid = current.ownerUid,
            phase = nextPhase,
            settings = settings,
            workspaceId = current.workspaceId,
            topicName = current.topicName,
            completedFocusCycles = current.completedFocusCycles
        )
        return TimerTransitionResult(nextSnapshot, remainingMillis = nextSnapshot.remainingMillisWhenPaused)
    }

    fun shouldUseMonotonicClock(
        snapshot: ActiveTimerSnapshot,
        nowEpoch: Long,
        nowElapsed: Long
    ): Boolean {
        if (snapshot.endElapsedRealtimeMillis == null) return false
        if (nowElapsed < snapshot.savedAtElapsedRealtimeMillis) return false
        val elapsedDelta = nowElapsed - snapshot.savedAtElapsedRealtimeMillis
        val epochDelta = nowEpoch - snapshot.savedAtEpochMillis
        val drift = abs(epochDelta - elapsedDelta)
        return drift <= MONOTONIC_EPOCH_TOLERANCE_MS || nowEpoch < snapshot.savedAtEpochMillis
    }

    fun computeElapsedActiveMillis(
        snapshot: ActiveTimerSnapshot,
        nowEpoch: Long = clock.epochMillis(),
        nowElapsed: Long = clock.elapsedRealtimeMillis()
    ): Long = when (snapshot.status) {
        TimerStatus.IDLE -> 0L
        TimerStatus.PAUSED, TimerStatus.PHASE_COMPLETE -> snapshot.accumulatedActiveMillis.coerceAtLeast(0L)
        TimerStatus.RUNNING -> (snapshot.accumulatedActiveMillis + computeActiveSegmentMillis(snapshot, nowEpoch, nowElapsed)).coerceAtLeast(0L)
    }

    fun computeRemainingMillis(
        snapshot: ActiveTimerSnapshot,
        nowEpoch: Long = clock.epochMillis(),
        nowElapsed: Long = clock.elapsedRealtimeMillis()
    ): Long {
        if (snapshot.status != TimerStatus.RUNNING) {
            return snapshot.remainingMillisWhenPaused.coerceAtLeast(0L)
        }
        return if (shouldUseMonotonicClock(snapshot, nowEpoch, nowElapsed)) {
            (snapshot.endElapsedRealtimeMillis!! - nowElapsed).coerceAtLeast(0L)
        } else {
            val endEpoch = snapshot.endEpochMillis ?: return snapshot.remainingMillisWhenPaused.coerceAtLeast(0L)
            (endEpoch - nowEpoch).coerceAtLeast(0L)
        }
    }

    fun computeProgress(snapshot: ActiveTimerSnapshot, remainingMillis: Long): Float {
        val plannedMillis = (snapshot.plannedDurationSeconds * 1_000L).coerceAtLeast(1L)
        return (1f - (remainingMillis.toFloat() / plannedMillis.toFloat())).coerceIn(0f, 1f)
    }

    fun nextPhaseAfter(
        completedPhase: FocusPhase,
        completedFocusCycles: Int,
        sessionsBeforeLongBreak: Int
    ): FocusPhase {
        val cycleTarget = sessionsBeforeLongBreak.coerceIn(1, 12)
        return when (completedPhase) {
            FocusPhase.FOCUS -> {
                if (completedFocusCycles > 0 && completedFocusCycles % cycleTarget == 0) {
                    FocusPhase.LONG_BREAK
                } else {
                    FocusPhase.SHORT_BREAK
                }
            }
            FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> FocusPhase.FOCUS
        }
    }

    private fun completeRunningSession(
        current: ActiveTimerSnapshot,
        nowEpoch: Long,
        nowElapsed: Long
    ): TimerTransitionResult {
        val isFocus = current.phase == FocusPhase.FOCUS
        val newCycles = if (isFocus) current.completedFocusCycles + 1 else current.completedFocusCycles
        val plannedMillis = current.plannedDurationSeconds * 1_000L
        val endedAtEpoch = (current.endEpochMillis ?: nowEpoch).coerceAtLeast(current.startedAtEpochMillis)
        val segmentElapsed = computeActiveSegmentMillis(current, nowEpoch, nowElapsed)
        val totalActiveMillis = (current.accumulatedActiveMillis + segmentElapsed).coerceIn(0L, plannedMillis)

        val shouldPersist = isFocus && current.sessionId.isNotBlank() && !current.sessionRecorded
        val session = if (shouldPersist) {
            val startedAt = if (current.startedAtEpochMillis > 0L) current.startedAtEpochMillis else endedAtEpoch - plannedMillis
            StudySession(
                id = current.sessionId,
                ownerUid = current.ownerUid,
                workspaceId = current.workspaceId,
                topicName = current.topicName,
                phase = FocusPhase.FOCUS,
                plannedDurationSeconds = current.plannedDurationSeconds,
                actualDurationSeconds = (totalActiveMillis / 1_000L).toInt().coerceAtLeast(1).coerceAtMost(current.plannedDurationSeconds),
                startedAtMillis = startedAt,
                endedAtMillis = endedAtEpoch,
                status = StudySessionStatus.COMPLETED,
                cycleIndex = newCycles,
                notes = ""
            )
        } else {
            null
        }

        val completed = current.copy(
            status = TimerStatus.PHASE_COMPLETE,
            endEpochMillis = null,
            endElapsedRealtimeMillis = null,
            savedAtEpochMillis = nowEpoch,
            savedAtElapsedRealtimeMillis = nowElapsed,
            remainingMillisWhenPaused = 0L,
            accumulatedActiveMillis = totalActiveMillis,
            activeSegmentStartEpochMillis = null,
            activeSegmentStartElapsedRealtimeMillis = null,
            completedFocusCycles = newCycles,
            sessionRecorded = current.sessionRecorded || shouldPersist
        )
        return TimerTransitionResult(
            snapshot = completed,
            remainingMillis = 0L,
            sessionToPersist = session
        )
    }

    private fun computeActiveSegmentMillis(
        snapshot: ActiveTimerSnapshot,
        nowEpoch: Long,
        nowElapsed: Long
    ): Long {
        val startElapsed = snapshot.activeSegmentStartElapsedRealtimeMillis
        val useMonotonic = shouldUseMonotonicClock(snapshot, nowEpoch, nowElapsed) &&
            startElapsed != null &&
            nowElapsed >= startElapsed
        val raw = if (useMonotonic) {
            nowElapsed - startElapsed
        } else {
            val startEpoch = snapshot.activeSegmentStartEpochMillis ?: return 0L
            nowEpoch - startEpoch
        }
        return raw.coerceAtLeast(0L)
    }

    private fun nextCycleIndex(completedFocusCycles: Int, sessionsBeforeLongBreak: Int): Int {
        val target = sessionsBeforeLongBreak.coerceIn(1, 12)
        return (completedFocusCycles % target) + 1
    }

    companion object {
        const val MIN_CANCELLED_SAVE_SECONDS = 60
        const val MONOTONIC_EPOCH_TOLERANCE_MS = 30_000L

        fun formatTime(remainingMillis: Long): String {
            val totalSeconds = ((remainingMillis + 999L) / 1_000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
