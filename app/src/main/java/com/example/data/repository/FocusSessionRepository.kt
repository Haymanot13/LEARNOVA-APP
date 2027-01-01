package com.example.data.repository

import android.content.Context
import com.example.core.StreakCalculator
import com.example.data.db.LearnovaDatabase
import com.example.data.db.StudySessionDao
import com.example.data.db.StudySessionEntity
import com.example.model.FocusDailySummary
import com.example.model.FocusPhase
import com.example.model.StudySession
import com.example.model.StudySessionStatus
import com.example.model.WorkspaceFocusTotal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class FocusSessionRepository(
    private val dao: StudySessionDao
) {
    constructor(context: Context) : this(LearnovaDatabase.getDatabase(context).studySessionDao())

    /**
     * Inserts a session using IGNORE conflict strategy on UUID primary key.
     * Returns true if inserted, false if it was already stored (duplicate prevented).
     */
    suspend fun recordSession(session: StudySession): Boolean {
        if (session.id.isBlank() || session.ownerUid.isBlank()) return false
        val rowId = dao.insertSession(session.toEntity())
        return rowId != -1L
    }

    fun observeRecentSessions(ownerUid: String, limit: Int = 50): Flow<List<StudySession>> =
        dao.observeRecentSessions(ownerUid, limit).map { rows -> rows.map { it.toDomain() } }

    fun observeWorkspaceTotals(ownerUid: String): Flow<List<WorkspaceFocusTotal>> =
        dao.observeWorkspaceFocusTotals(ownerUid).map { rows ->
            rows.map { row ->
                WorkspaceFocusTotal(
                    workspaceId = row.workspaceId,
                    totalFocusedSeconds = row.totalFocusedSeconds,
                    sessionCount = row.sessionCount
                )
            }
        }

    fun observeDailySummary(
        ownerUid: String,
        dailyGoalMinutesFlow: Flow<Int>,
        todayStartEpochMillis: Long = startOfDayMillis(System.currentTimeMillis()),
        todayEpochDay: Long = localEpochDay(System.currentTimeMillis())
    ): Flow<FocusDailySummary> {
        val todaySessionsFlow = dao.observeFocusSessionsSince(ownerUid, todayStartEpochMillis)
        val completedFocusFlow = dao.observeCompletedFocusSessions(ownerUid)

        return combine(todaySessionsFlow, completedFocusFlow, dailyGoalMinutesFlow) { todayRows, completedRows, goalMinutes ->
            val focusedSecondsToday = todayRows.sumOf { it.actualDurationSeconds }
            val completedToday = todayRows.count { it.status == StudySessionStatus.COMPLETED.name }
            val studiedDays = completedRows.map { localEpochDay(it.endedAtMillis) }.toSet()
            val streak = StreakCalculator.currentStreak(studiedDays, todayEpochDay)

            FocusDailySummary(
                focusedSecondsToday = focusedSecondsToday,
                completedSessionsToday = completedToday,
                currentStreakDays = streak,
                dailyGoalMinutes = goalMinutes
            )
        }
    }

    suspend fun deleteSession(ownerUid: String, sessionId: String) {
        dao.deleteSession(ownerUid, sessionId)
    }

    suspend fun getTotalFocusedSecondsForWorkspace(ownerUid: String, workspaceId: String): Int =
        dao.getTotalFocusedSecondsForWorkspace(ownerUid, workspaceId)

    private fun StudySession.toEntity() = StudySessionEntity(
        id = id,
        ownerUid = ownerUid,
        workspaceId = workspaceId,
        topicName = topicName,
        mode = phase.name,
        plannedDurationSeconds = plannedDurationSeconds,
        actualDurationSeconds = actualDurationSeconds,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis,
        status = status.name,
        cycleIndex = cycleIndex,
        notes = notes
    )

    private fun StudySessionEntity.toDomain() = StudySession(
        id = id,
        ownerUid = ownerUid,
        workspaceId = workspaceId,
        topicName = topicName,
        phase = runCatching { FocusPhase.valueOf(mode) }.getOrDefault(FocusPhase.FOCUS),
        plannedDurationSeconds = plannedDurationSeconds,
        actualDurationSeconds = actualDurationSeconds,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis,
        status = runCatching { StudySessionStatus.valueOf(status) }.getOrDefault(StudySessionStatus.COMPLETED),
        cycleIndex = cycleIndex,
        notes = notes
    )

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L

        fun startOfDayMillis(epochMillis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun localEpochDay(epochMillis: Long): Long {
            val local = Calendar.getInstance().apply { timeInMillis = epochMillis }
            val utc = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
            }
            return Math.floorDiv(utc.timeInMillis, MILLIS_PER_DAY)
        }
    }
}
