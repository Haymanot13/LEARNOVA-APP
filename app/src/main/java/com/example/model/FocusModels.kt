package com.example.model

enum class FocusPhase(val label: String, val shortLabel: String) {
    FOCUS("Focus Session", "Focus"),
    SHORT_BREAK("Short Break", "Short Break"),
    LONG_BREAK("Long Break", "Long Break")
}

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    PHASE_COMPLETE
}

enum class StudySessionStatus {
    COMPLETED,
    CANCELLED
}

data class FocusSettings(
    val focusDurationMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val sessionsBeforeLongBreak: Int = 4,
    val dailyGoalMinutes: Int = 120,
    val autoStartBreaks: Boolean = false,
    val autoStartFocus: Boolean = false
) {
    fun durationSecondsFor(phase: FocusPhase): Int = when (phase) {
        FocusPhase.FOCUS -> focusDurationMinutes.coerceIn(1, 180) * 60
        FocusPhase.SHORT_BREAK -> shortBreakMinutes.coerceIn(1, 60) * 60
        FocusPhase.LONG_BREAK -> longBreakMinutes.coerceIn(1, 90) * 60
    }
}

data class StudySession(
    val id: String,
    val ownerUid: String,
    val workspaceId: String,
    val topicName: String,
    val phase: FocusPhase,
    val plannedDurationSeconds: Int,
    val actualDurationSeconds: Int,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val status: StudySessionStatus,
    val cycleIndex: Int,
    val notes: String = ""
)

data class ActiveTimerSnapshot(
    val ownerUid: String,
    val sessionId: String,
    val phase: FocusPhase,
    val status: TimerStatus,
    val workspaceId: String,
    val topicName: String,
    val plannedDurationSeconds: Int,
    val startedAtEpochMillis: Long,
    val endEpochMillis: Long?,
    val endElapsedRealtimeMillis: Long?,
    val savedAtEpochMillis: Long,
    val savedAtElapsedRealtimeMillis: Long,
    val remainingMillisWhenPaused: Long,
    val accumulatedActiveMillis: Long,
    val activeSegmentStartEpochMillis: Long?,
    val activeSegmentStartElapsedRealtimeMillis: Long?,
    val completedFocusCycles: Int,
    val sessionRecorded: Boolean = false,
    val bootId: String? = null
)

data class WorkspaceFocusTotal(
    val workspaceId: String,
    val totalFocusedSeconds: Int,
    val sessionCount: Int
)

data class FocusDailySummary(
    val focusedSecondsToday: Int = 0,
    val completedSessionsToday: Int = 0,
    val currentStreakDays: Int = 0,
    val dailyGoalMinutes: Int = 120
) {
    val focusedMinutesToday: Int get() = focusedSecondsToday / 60
    val goalProgress: Float
        get() = if (dailyGoalMinutes <= 0) 0f else (focusedMinutesToday.toFloat() / dailyGoalMinutes).coerceIn(0f, 1f)
}
