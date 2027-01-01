package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.TimerStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.focusModeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focus_mode_prefs"
)

/**
 * Preferences DataStore for Focus Mode settings and active timer snapshots.
 * All keys are scoped per [ownerUid] so logout/account switching never leaks another user's state.
 */
class FocusPreferencesDataStore(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.focusModeDataStore)

    private val activeOwnerUidKey = stringPreferencesKey("focus_active_owner_uid")

    suspend fun getActiveOwnerUid(): String =
        dataStore.data.catch { emit(emptyPreferences()) }.first()[activeOwnerUidKey].orEmpty()

    suspend fun saveActiveOwnerUid(ownerUid: String) {
        dataStore.edit { prefs ->
            val cleanUid = ownerUid.trim()
            if (cleanUid.isBlank()) {
                prefs.remove(activeOwnerUidKey)
            } else {
                prefs[activeOwnerUidKey] = cleanUid
            }
        }
    }

    private fun safeKeyPrefix(ownerUid: String): String {
        val sanitized = ownerUid.replace(Regex("[^a-zA-Z0-9_]"), "_")
        return "u_${sanitized.ifBlank { "local_student" }}_"
    }

    private fun focusMinutesKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}focus_minutes")
    private fun shortBreakKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}short_break_minutes")
    private fun longBreakKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}long_break_minutes")
    private fun sessionsBeforeLongBreakKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}sessions_before_long_break")
    private fun dailyGoalKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}daily_goal_minutes")
    private fun autoStartBreaksKey(uid: String) = booleanPreferencesKey("${safeKeyPrefix(uid)}auto_start_breaks")
    private fun autoStartFocusKey(uid: String) = booleanPreferencesKey("${safeKeyPrefix(uid)}auto_start_focus")

    private fun snapSessionIdKey(uid: String) = stringPreferencesKey("${safeKeyPrefix(uid)}snap_session_id")
    private fun snapPhaseKey(uid: String) = stringPreferencesKey("${safeKeyPrefix(uid)}snap_phase")
    private fun snapStatusKey(uid: String) = stringPreferencesKey("${safeKeyPrefix(uid)}snap_status")
    private fun snapWorkspaceIdKey(uid: String) = stringPreferencesKey("${safeKeyPrefix(uid)}snap_workspace_id")
    private fun snapTopicKey(uid: String) = stringPreferencesKey("${safeKeyPrefix(uid)}snap_topic")
    private fun snapPlannedSecondsKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}snap_planned_seconds")
    private fun snapStartedAtEpochKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_started_at_epoch")
    private fun snapEndEpochKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_end_epoch")
    private fun snapEndElapsedKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_end_elapsed")
    private fun snapSavedAtEpochKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_saved_at_epoch")
    private fun snapSavedAtElapsedKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_saved_at_elapsed")
    private fun snapRemainingPausedKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_remaining_paused")
    private fun snapAccumulatedActiveKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_accumulated_active")
    private fun snapSegmentStartEpochKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_seg_start_epoch")
    private fun snapSegmentStartElapsedKey(uid: String) = longPreferencesKey("${safeKeyPrefix(uid)}snap_seg_start_elapsed")
    private fun snapCompletedCyclesKey(uid: String) = intPreferencesKey("${safeKeyPrefix(uid)}snap_completed_cycles")
    private fun snapSessionRecordedKey(uid: String) = booleanPreferencesKey("${safeKeyPrefix(uid)}snap_session_recorded")
    private fun snapBootIdKey(uid: String) = stringPreferencesKey("${safeKeyPrefix(uid)}snap_boot_id")

    fun observeSettings(ownerUid: String): Flow<FocusSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> prefs.toFocusSettings(ownerUid) }

    suspend fun getSettings(ownerUid: String): FocusSettings = observeSettings(ownerUid).first()

    suspend fun saveSettings(ownerUid: String, settings: FocusSettings) {
        dataStore.edit { prefs ->
            prefs[focusMinutesKey(ownerUid)] = settings.focusDurationMinutes.coerceIn(1, 180)
            prefs[shortBreakKey(ownerUid)] = settings.shortBreakMinutes.coerceIn(1, 60)
            prefs[longBreakKey(ownerUid)] = settings.longBreakMinutes.coerceIn(1, 90)
            prefs[sessionsBeforeLongBreakKey(ownerUid)] = settings.sessionsBeforeLongBreak.coerceIn(1, 12)
            prefs[dailyGoalKey(ownerUid)] = settings.dailyGoalMinutes.coerceIn(10, 720)
            prefs[autoStartBreaksKey(ownerUid)] = settings.autoStartBreaks
            prefs[autoStartFocusKey(ownerUid)] = settings.autoStartFocus
        }
    }

    suspend fun getSnapshot(ownerUid: String): ActiveTimerSnapshot? {
        val prefs = dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        val statusName = prefs[snapStatusKey(ownerUid)] ?: return null
        val status = runCatching { TimerStatus.valueOf(statusName) }.getOrNull() ?: return null
        val phaseName = prefs[snapPhaseKey(ownerUid)] ?: FocusPhase.FOCUS.name
        val phase = runCatching { FocusPhase.valueOf(phaseName) }.getOrDefault(FocusPhase.FOCUS)

        return ActiveTimerSnapshot(
            ownerUid = ownerUid,
            sessionId = prefs[snapSessionIdKey(ownerUid)].orEmpty(),
            phase = phase,
            status = status,
            workspaceId = prefs[snapWorkspaceIdKey(ownerUid)].orEmpty(),
            topicName = prefs[snapTopicKey(ownerUid)].orEmpty(),
            plannedDurationSeconds = prefs[snapPlannedSecondsKey(ownerUid)] ?: (25 * 60),
            startedAtEpochMillis = prefs[snapStartedAtEpochKey(ownerUid)] ?: 0L,
            endEpochMillis = prefs[snapEndEpochKey(ownerUid)],
            endElapsedRealtimeMillis = prefs[snapEndElapsedKey(ownerUid)],
            savedAtEpochMillis = prefs[snapSavedAtEpochKey(ownerUid)] ?: 0L,
            savedAtElapsedRealtimeMillis = prefs[snapSavedAtElapsedKey(ownerUid)] ?: 0L,
            remainingMillisWhenPaused = prefs[snapRemainingPausedKey(ownerUid)] ?: (25 * 60 * 1_000L),
            accumulatedActiveMillis = prefs[snapAccumulatedActiveKey(ownerUid)] ?: 0L,
            activeSegmentStartEpochMillis = prefs[snapSegmentStartEpochKey(ownerUid)],
            activeSegmentStartElapsedRealtimeMillis = prefs[snapSegmentStartElapsedKey(ownerUid)],
            completedFocusCycles = prefs[snapCompletedCyclesKey(ownerUid)] ?: 0,
            sessionRecorded = prefs[snapSessionRecordedKey(ownerUid)] ?: false,
            bootId = prefs[snapBootIdKey(ownerUid)]
        )
    }

    suspend fun saveSnapshot(snapshot: ActiveTimerSnapshot) {
        val uid = snapshot.ownerUid
        dataStore.edit { prefs ->
            prefs[snapSessionIdKey(uid)] = snapshot.sessionId
            prefs[snapPhaseKey(uid)] = snapshot.phase.name
            prefs[snapStatusKey(uid)] = snapshot.status.name
            prefs[snapWorkspaceIdKey(uid)] = snapshot.workspaceId
            prefs[snapTopicKey(uid)] = snapshot.topicName
            prefs[snapPlannedSecondsKey(uid)] = snapshot.plannedDurationSeconds
            prefs[snapStartedAtEpochKey(uid)] = snapshot.startedAtEpochMillis
            prefs[snapSavedAtEpochKey(uid)] = snapshot.savedAtEpochMillis
            prefs[snapSavedAtElapsedKey(uid)] = snapshot.savedAtElapsedRealtimeMillis
            prefs[snapRemainingPausedKey(uid)] = snapshot.remainingMillisWhenPaused
            prefs[snapAccumulatedActiveKey(uid)] = snapshot.accumulatedActiveMillis
            prefs[snapCompletedCyclesKey(uid)] = snapshot.completedFocusCycles
            prefs[snapSessionRecordedKey(uid)] = snapshot.sessionRecorded
            snapshot.bootId?.let { prefs[snapBootIdKey(uid)] = it }
                ?: prefs.remove(snapBootIdKey(uid))

            snapshot.endEpochMillis?.let { prefs[snapEndEpochKey(uid)] = it } ?: prefs.remove(snapEndEpochKey(uid))
            snapshot.endElapsedRealtimeMillis?.let { prefs[snapEndElapsedKey(uid)] = it } ?: prefs.remove(snapEndElapsedKey(uid))
            snapshot.activeSegmentStartEpochMillis?.let { prefs[snapSegmentStartEpochKey(uid)] = it } ?: prefs.remove(snapSegmentStartEpochKey(uid))
            snapshot.activeSegmentStartElapsedRealtimeMillis?.let { prefs[snapSegmentStartElapsedKey(uid)] = it } ?: prefs.remove(snapSegmentStartElapsedKey(uid))
        }
    }

    suspend fun clearSnapshot(ownerUid: String) {
        dataStore.edit { prefs ->
            prefs.remove(snapSessionIdKey(ownerUid))
            prefs.remove(snapPhaseKey(ownerUid))
            prefs.remove(snapStatusKey(ownerUid))
            prefs.remove(snapWorkspaceIdKey(ownerUid))
            prefs.remove(snapTopicKey(ownerUid))
            prefs.remove(snapPlannedSecondsKey(ownerUid))
            prefs.remove(snapStartedAtEpochKey(ownerUid))
            prefs.remove(snapEndEpochKey(ownerUid))
            prefs.remove(snapEndElapsedKey(ownerUid))
            prefs.remove(snapSavedAtEpochKey(ownerUid))
            prefs.remove(snapSavedAtElapsedKey(ownerUid))
            prefs.remove(snapRemainingPausedKey(ownerUid))
            prefs.remove(snapAccumulatedActiveKey(ownerUid))
            prefs.remove(snapSegmentStartEpochKey(ownerUid))
            prefs.remove(snapSegmentStartElapsedKey(ownerUid))
            prefs.remove(snapCompletedCyclesKey(ownerUid))
            prefs.remove(snapSessionRecordedKey(ownerUid))
            prefs.remove(snapBootIdKey(ownerUid))
        }
    }

    private fun Preferences.toFocusSettings(uid: String) = FocusSettings(
        focusDurationMinutes = this[focusMinutesKey(uid)] ?: 25,
        shortBreakMinutes = this[shortBreakKey(uid)] ?: 5,
        longBreakMinutes = this[longBreakKey(uid)] ?: 15,
        sessionsBeforeLongBreak = this[sessionsBeforeLongBreakKey(uid)] ?: 4,
        dailyGoalMinutes = this[dailyGoalKey(uid)] ?: 120,
        autoStartBreaks = this[autoStartBreaksKey(uid)] ?: false,
        autoStartFocus = this[autoStartFocusKey(uid)] ?: false
    )
}
