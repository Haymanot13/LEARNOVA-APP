package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.FocusPreferencesDataStore
import com.example.data.repository.FocusSessionRepository
import com.example.data.db.TopicAttemptDao
import com.example.data.db.LearnovaDatabase
import com.example.focus.FocusClock
import com.example.focus.FocusTimerEngine
import com.example.focus.FocusTimerTransitionLock
import com.example.focus.SystemFocusClock
import com.example.focus.intelligence.FocusIntelligenceEngine
import com.example.focus.intelligence.FocusRecommendation
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusDailySummary
import com.example.model.FocusPhase
import com.example.model.FocusSettings
import com.example.model.StudySession
import com.example.model.StudySessionStatus
import com.example.model.TimerStatus
import com.example.model.WorkspaceFocusTotal
import com.example.notification.FocusNotificationManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

data class FocusUiState(
    val ownerUid: String = "",
    val phase: FocusPhase = FocusPhase.FOCUS,
    val status: TimerStatus = TimerStatus.IDLE,
    val remainingMillis: Long = 25 * 60 * 1_000L,
    val plannedDurationSeconds: Int = 25 * 60,
    val progress: Float = 0f,
    val elapsedActiveSeconds: Int = 0,
    val selectedWorkspaceId: String = "",
    val topicName: String = "",
    val completedFocusCycles: Int = 0,
    val settings: FocusSettings = FocusSettings(),
    val dailySummary: FocusDailySummary = FocusDailySummary(),
    val recentSessions: List<StudySession> = emptyList(),
    val workspaceTotals: List<WorkspaceFocusTotal> = emptyList(),
    val isRestoring: Boolean = false,
    val statusMessage: String? = null,
    val recommendation: FocusRecommendation? = null,
    val weeklyFocusedSeconds: Int = 0,
    val averageFocusDurationSeconds: Int = 0,
    val focusCompletionRate: Float = 0f,
    val notificationsEnabled: Boolean = true
) {
    val formattedRemaining: String get() = FocusTimerEngine.formatTime(remainingMillis)
    val canSaveCancelledSession: Boolean
        get() = phase == FocusPhase.FOCUS &&
            (status == TimerStatus.RUNNING || status == TimerStatus.PAUSED) &&
            elapsedActiveSeconds >= FocusTimerEngine.MIN_CANCELLED_SAVE_SECONDS
    val isTimerActive: Boolean
        get() = status == TimerStatus.RUNNING || status == TimerStatus.PAUSED
}

class FocusTimerViewModel(
    application: Application,
    initialOwnerUid: String,
    private val sessionRepository: FocusSessionRepository = FocusSessionRepository(application),
    private val preferencesStore: FocusPreferencesDataStore = FocusPreferencesDataStore(application),
    private val engine: FocusTimerEngine = FocusTimerEngine(SystemFocusClock),
    private val clock: FocusClock = SystemFocusClock,
    private val topicAttemptDao: TopicAttemptDao = LearnovaDatabase.getDatabase(application).topicAttemptDao(),
    private val notificationManager: FocusNotificationManager = FocusNotificationManager(application)
) : AndroidViewModel(application) {

    private val transitionMutex = FocusTimerTransitionLock.mutex
    private val intelligenceEngine = FocusIntelligenceEngine()

    private val _uiState = MutableStateFlow(FocusUiState())
    val uiState: StateFlow<FocusUiState> = _uiState.asStateFlow()

    private var currentOwnerUid: String = ""
    private var ownerGeneration: Long = 0L
    private var currentSnapshot: ActiveTimerSnapshot? = null
    private var currentSettings: FocusSettings = FocusSettings()

    private var tickerJob: Job? = null
    private var dailySummaryJob: Job? = null
    private var subscribedEpochDay: Long? = null
    private var observerJobs: MutableList<Job> = mutableListOf()
    private var restoreJob: Job? = null

    init {
        if (initialOwnerUid.isNotBlank()) {
            setOwnerUid(initialOwnerUid)
        }
    }

    /**
     * Switches the active student account cleanly without exposing the previous user's
     * timer state or history. Calling with a blank UID stops the UI state on logout.
     */
    fun setOwnerUid(ownerUid: String) {
        val normalized = ownerUid.trim()
        if (normalized == currentOwnerUid && normalized.isNotBlank()) {
            return
        }
        if (normalized == currentOwnerUid && normalized.isBlank() && observerJobs.isEmpty()) {
            val generation = ownerGeneration
            viewModelScope.launch {
                if (isCurrentOwner("", generation)) {
                    preferencesStore.saveActiveOwnerUid("")
                }
            }
            return
        }
        val previousOwnerUid = currentOwnerUid
        val previousSnapshot = currentSnapshot
        ownerGeneration += 1L
        val newGeneration = ownerGeneration
        if (
            normalized != currentOwnerUid &&
            currentOwnerUid.isNotBlank() &&
            currentSnapshot?.sessionId?.isNotBlank() == true
        ) {
            currentSnapshot?.sessionId?.takeIf { it.isNotBlank() }?.let {
                notificationManager.cancelAlarm(it)
            }
        }
        if (previousOwnerUid.isNotBlank() && previousSnapshot?.sessionId.isNullOrBlank()) {
            viewModelScope.launch {
                val persisted = preferencesStore.getSnapshot(previousOwnerUid)
                if (currentOwnerUid != previousOwnerUid) {
                    persisted?.sessionId?.takeIf { it.isNotBlank() }?.let(notificationManager::cancelAlarm)
                }
            }
        }

        // Stop previous user's timers & observers immediately
        tickerJob?.cancel()
        tickerJob = null
        dailySummaryJob?.cancel()
        dailySummaryJob = null
        subscribedEpochDay = null
        restoreJob?.cancel()
        restoreJob = null
        observerJobs.forEach { it.cancel() }
        observerJobs.clear()

        currentOwnerUid = normalized
        currentSnapshot = null
        currentSettings = FocusSettings()
        _uiState.value = FocusUiState(ownerUid = normalized, isRestoring = normalized.isNotBlank())

        if (normalized.isBlank()) {
            viewModelScope.launch {
                if (isCurrentOwner("", newGeneration)) {
                    preferencesStore.saveActiveOwnerUid("")
                }
            }
            return
        }

        subscribeToUserData(normalized)
        restoreJob = viewModelScope.launch {
            preferencesStore.saveActiveOwnerUid(normalized)
            if (isCurrentOwner(normalized, newGeneration)) {
                restoreAndReconcile(normalized, newGeneration)
            }
        }
    }

    /**
     * Call when the app returns to foreground so persisted running timers catch up accurately.
     */
    fun onAppResumed() {
        val uid = currentOwnerUid
        if (uid.isBlank()) return
        val generation = ownerGeneration
        refreshDailySummaryIfDayChanged(uid)
        viewModelScope.launch {
            reconcileLocked(uid, generation)
        }
    }

    fun selectWorkspace(workspaceId: String) {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                val snap = ensureSnapshot(uid)
                val updated = snap.copy(workspaceId = workspaceId)
                currentSnapshot = updated
                preferencesStore.saveSnapshot(updated)
                if (!isCurrentOwner(uid, generation)) return@withLock
                if (updated.status == TimerStatus.RUNNING) {
                    notificationManager.schedulePhaseCompletionAlarm(updated)
                }
                recomputeRecommendation(uid)
                publishSnapshot(updated)
            }
        }
    }

    fun updateTopicName(topicName: String) {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                val snap = ensureSnapshot(uid)
                val updated = snap.copy(topicName = topicName)
                preferencesStore.saveSnapshot(updated)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSnapshot = updated
                _uiState.update { it.copy(topicName = topicName) }
                if (updated.status == TimerStatus.RUNNING) {
                    notificationManager.schedulePhaseCompletionAlarm(updated)
                }
            }
        }
    }

    fun startOrResume() {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                val snap = ensureSnapshot(uid)
                val base = if (snap.status == TimerStatus.PHASE_COMPLETE) {
                    val nextPhase = engine.nextPhaseAfter(
                        completedPhase = snap.phase,
                        completedFocusCycles = snap.completedFocusCycles,
                        sessionsBeforeLongBreak = currentSettings.sessionsBeforeLongBreak
                    )
                    engine.selectPhase(snap, nextPhase, currentSettings).snapshot
                } else {
                    snap
                }
                val result = engine.start(
                    current = base,
                    settings = currentSettings,
                    workspaceId = _uiState.value.selectedWorkspaceId,
                    topicName = _uiState.value.topicName
                )
                preferencesStore.saveSnapshot(result.snapshot)
                if (!isCurrentOwner(uid, generation)) {
                    notificationManager.cancelAlarm(result.snapshot.sessionId)
                    return@withLock
                }
                currentSnapshot = result.snapshot
                if (result.snapshot.status == TimerStatus.RUNNING) {
                    notificationManager.schedulePhaseCompletionAlarm(result.snapshot)
                } else {
                    notificationManager.cancelAlarm(snap.sessionId)
                }
                publishSnapshot(result.snapshot, result.remainingMillis)
                startTicker(uid, generation)
            }
        }
    }

    fun pause() {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                tickerJob?.cancel()
                tickerJob = null
                val snap = ensureSnapshot(uid)
                val result = engine.pause(snap)
                result.sessionToPersist?.let { session ->
                    sessionRepository.recordSession(session)
                }
                if (!isCurrentOwner(uid, generation)) return@withLock
                preferencesStore.saveSnapshot(result.snapshot)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSnapshot = result.snapshot
                notificationManager.cancelAlarm(snap.sessionId)
                val msg = if (result.sessionToPersist != null) "Focus session completed and saved!" else null
                publishSnapshot(result.snapshot, result.remainingMillis, message = msg)
            }
        }
    }

    fun reset() {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                tickerJob?.cancel()
                tickerJob = null
                val snap = ensureSnapshot(uid)
                val result = engine.reset(snap, currentSettings)
                preferencesStore.saveSnapshot(result.snapshot)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSnapshot = result.snapshot
                notificationManager.cancelAlarm(snap.sessionId)
                publishSnapshot(result.snapshot, result.remainingMillis, message = "Timer reset.")
            }
        }
    }

    fun selectPhase(phase: FocusPhase) {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                tickerJob?.cancel()
                tickerJob = null
                val snap = ensureSnapshot(uid)
                val result = engine.selectPhase(snap, phase, currentSettings)
                preferencesStore.saveSnapshot(result.snapshot)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSnapshot = result.snapshot
                notificationManager.cancelAlarm(snap.sessionId)
                publishSnapshot(result.snapshot, result.remainingMillis)
            }
        }
    }

    fun skipToNextPhase() {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                tickerJob?.cancel()
                tickerJob = null
                val snap = ensureSnapshot(uid)
                val result = engine.skipToNextPhase(snap, currentSettings)
                preferencesStore.saveSnapshot(result.snapshot)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSnapshot = result.snapshot
                notificationManager.cancelAlarm(snap.sessionId)
                publishSnapshot(result.snapshot, result.remainingMillis)
            }
        }
    }

    /**
     * Explicit user action to end an active/paused focus session early.
     * Persists only if at least 60 seconds of actual focus time elapsed.
     */
    fun finishAndSave(notes: String = "") {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                tickerJob?.cancel()
                tickerJob = null
                val snap = ensureSnapshot(uid)
                val result = engine.finishAndSave(snap, currentSettings, notes = notes)
                val message = if (result.sessionToPersist != null) {
                    val inserted = sessionRepository.recordSession(result.sessionToPersist)
                    if (!isCurrentOwner(uid, generation)) return@withLock
                    when {
                        !inserted -> "Session already saved."
                        result.sessionToPersist.status == StudySessionStatus.COMPLETED -> "Focus session completed and saved!"
                        else -> "Study session saved."
                    }
                } else {
                    "Session ended (under 1 minute not saved)."
                }
                preferencesStore.saveSnapshot(result.snapshot)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSnapshot = result.snapshot
                notificationManager.cancelAlarm(snap.sessionId)
                publishSnapshot(result.snapshot, result.remainingMillis, message = message)
            }
        }
    }

    fun updateSettings(newSettings: FocusSettings) {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            transitionMutex.withLock {
                if (!isCurrentOwner(uid, generation)) return@withLock
                preferencesStore.saveSettings(uid, newSettings)
                if (!isCurrentOwner(uid, generation)) return@withLock
                currentSettings = newSettings
                val snap = ensureSnapshot(uid)
                if (snap.status == TimerStatus.IDLE) {
                    val refreshed = engine.createIdleSnapshot(
                        ownerUid = uid,
                        phase = snap.phase,
                        settings = newSettings,
                        workspaceId = snap.workspaceId,
                        topicName = snap.topicName,
                        completedFocusCycles = snap.completedFocusCycles
                    )
                    preferencesStore.saveSnapshot(refreshed)
                    if (!isCurrentOwner(uid, generation)) return@withLock
                    currentSnapshot = refreshed
                    publishSnapshot(refreshed, refreshed.remainingMillisWhenPaused, message = "Focus settings updated.")
                } else {
                    _uiState.update {
                        it.copy(settings = newSettings, statusMessage = "Settings saved for the next session.")
                    }
                }
            }
        }
    }

    fun deleteSession(sessionId: String) {
        val uid = currentOwnerUid.ifBlank { return }
        val generation = ownerGeneration
        viewModelScope.launch {
            if (isCurrentOwner(uid, generation)) {
                sessionRepository.deleteSession(uid, sessionId)
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun subscribeToUserData(ownerUid: String) {
        val generation = ownerGeneration
        val settingsFlow = preferencesStore.observeSettings(ownerUid)
        observerJobs += viewModelScope.launch {
            settingsFlow.collect { settings ->
                if (!isCurrentOwner(ownerUid, generation)) return@collect
                currentSettings = settings
                _uiState.update { it.copy(settings = settings) }
            }
        }

        refreshDailySummaryIfDayChanged(ownerUid, force = true)

        observerJobs += viewModelScope.launch {
            sessionRepository.observeRecentSessions(ownerUid).collect { sessions ->
                if (!isCurrentOwner(ownerUid, generation)) return@collect
                _uiState.update { it.copy(recentSessions = sessions) }
                recomputeRecommendation(ownerUid)
            }
        }

        observerJobs += viewModelScope.launch {
            sessionRepository.observeWorkspaceTotals(ownerUid).collect { totals ->
                if (!isCurrentOwner(ownerUid, generation)) return@collect
                _uiState.update { it.copy(workspaceTotals = totals) }
            }
        }
    }

    private fun refreshDailySummaryIfDayChanged(ownerUid: String, force: Boolean = false) {
        val generation = ownerGeneration
        val now = clock.epochMillis()
        val todayEpochDay = FocusSessionRepository.localEpochDay(now)
        if (!force && subscribedEpochDay == todayEpochDay && dailySummaryJob?.isActive == true) {
            return
        }
        subscribedEpochDay = todayEpochDay
        dailySummaryJob?.cancel()
        val dailyGoalFlow = preferencesStore.observeSettings(ownerUid)
            .map { it.dailyGoalMinutes }
            .distinctUntilChanged()
        dailySummaryJob = viewModelScope.launch {
            sessionRepository.observeDailySummary(
                ownerUid = ownerUid,
                dailyGoalMinutesFlow = dailyGoalFlow,
                todayStartEpochMillis = FocusSessionRepository.startOfDayMillis(now),
                todayEpochDay = todayEpochDay
            ).collect { summary ->
                if (!isCurrentOwner(ownerUid, generation)) return@collect
                _uiState.update { it.copy(dailySummary = summary) }
            }
        }
    }

    private fun recomputeRecommendation(ownerUid: String) {
        val generation = ownerGeneration
        viewModelScope.launch {
            if (!isCurrentOwner(ownerUid, generation)) return@launch
            val snapshot = ensureSnapshot(ownerUid)
            val attempts = try {
                topicAttemptDao.getAttemptsForWorkspace(ownerUid, snapshot.workspaceId)
            } catch (_: Exception) {
                emptyList()
            }
            if (!isCurrentOwner(ownerUid, generation)) return@launch
            val sessions = _uiState.value.recentSessions
            val weekStart = clock.epochMillis() - (7L * 24L * 60L * 60L * 1000L)
            val weeklyFocusSessions = sessions.filter {
                it.ownerUid == ownerUid &&
                    it.workspaceId == snapshot.workspaceId &&
                    it.phase == com.example.model.FocusPhase.FOCUS &&
                    it.endedAtMillis >= weekStart
            }
            val weeklyFocusedSeconds = weeklyFocusSessions.sumOf { it.actualDurationSeconds }.coerceAtLeast(0)
            val completedFocusSessions = weeklyFocusSessions.filter {
                it.status == com.example.model.StudySessionStatus.COMPLETED
            }
            val averageFocusDurationSeconds = if (completedFocusSessions.isEmpty()) {
                0
            } else {
                completedFocusSessions.sumOf { it.actualDurationSeconds } / completedFocusSessions.size
            }
            val terminalFocusSessions = weeklyFocusSessions.filter {
                it.status == com.example.model.StudySessionStatus.COMPLETED ||
                    it.status == com.example.model.StudySessionStatus.CANCELLED
            }
            val focusCompletionRate = if (terminalFocusSessions.isEmpty()) {
                0f
            } else {
                completedFocusSessions.size.toFloat() / terminalFocusSessions.size.toFloat()
            }
            val recommendation = intelligenceEngine.calculateRecommendation(
                workspaceId = snapshot.workspaceId,
                recentSessions = sessions,
                topicAttempts = attempts,
                ownerUid = ownerUid
            )
            _uiState.update {
                it.copy(
                    recommendation = recommendation,
                    weeklyFocusedSeconds = weeklyFocusedSeconds,
                    averageFocusDurationSeconds = averageFocusDurationSeconds,
                    focusCompletionRate = focusCompletionRate
                )
            }
        }
    }

    private suspend fun restoreAndReconcile(ownerUid: String, generation: Long) {
        transitionMutex.withLock {
            if (!isCurrentOwner(ownerUid, generation)) return@withLock
            currentSettings = preferencesStore.getSettings(ownerUid)
            if (!isCurrentOwner(ownerUid, generation)) return@withLock
            val saved = preferencesStore.getSnapshot(ownerUid)
            if (!isCurrentOwner(ownerUid, generation)) return@withLock
            val snapshot = saved?.takeIf { it.ownerUid == ownerUid }
                ?: engine.createIdleSnapshot(ownerUid, FocusPhase.FOCUS, currentSettings)

            val reconciled = engine.reconcile(snapshot, currentSettings)
            val message = if (reconciled.sessionToPersist != null) {
                val inserted = sessionRepository.recordSession(reconciled.sessionToPersist)
                if (!isCurrentOwner(ownerUid, generation)) return@withLock
                if (inserted) "Focus session completed while you were away!" else null
            } else {
                null
            }

            val shouldAutoStartNext = reconciled.shouldAutoStartNextPhase ||
                (reconciled.snapshot.status == TimerStatus.PHASE_COMPLETE &&
                    engine.shouldAutoStartAfter(reconciled.snapshot.phase, currentSettings))
            val finalSnapshot = if (shouldAutoStartNext && reconciled.snapshot.status == TimerStatus.PHASE_COMPLETE) {
                val nextPhase = engine.nextPhaseAfter(
                    completedPhase = reconciled.snapshot.phase,
                    completedFocusCycles = reconciled.snapshot.completedFocusCycles,
                    sessionsBeforeLongBreak = currentSettings.sessionsBeforeLongBreak
                )
                engine.start(
                    current = engine.selectPhase(reconciled.snapshot, nextPhase, currentSettings).snapshot,
                    settings = currentSettings
                ).snapshot
            } else {
                reconciled.snapshot
            }

            preferencesStore.saveSnapshot(finalSnapshot)
            if (!isCurrentOwner(ownerUid, generation)) return@withLock
            currentSnapshot = finalSnapshot
            if (finalSnapshot.status == TimerStatus.RUNNING) {
                notificationManager.schedulePhaseCompletionAlarm(finalSnapshot)
            } else {
                notificationManager.cancelAlarm(snapshot.sessionId)
            }
            publishSnapshot(
                snapshot = finalSnapshot,
                remainingMillis = engine.computeRemainingMillis(finalSnapshot),
                isRestoring = false,
                message = message
            )
            recomputeRecommendation(ownerUid)
            if (finalSnapshot.status == TimerStatus.RUNNING) {
                startTicker(ownerUid, generation)
            }
        }
    }

    private suspend fun reconcileLocked(ownerUid: String, generation: Long) {
        transitionMutex.withLock {
            if (!isCurrentOwner(ownerUid, generation)) return@withLock
            val snap = currentSnapshot ?: return@withLock
            if (snap.status != TimerStatus.RUNNING) return@withLock

            val result = engine.reconcile(snap, currentSettings)
            if (result.snapshot.status == TimerStatus.PHASE_COMPLETE) {
                tickerJob?.cancel()
                tickerJob = null
                val message = if (result.sessionToPersist != null) {
                    val inserted = sessionRepository.recordSession(result.sessionToPersist)
                    if (!isCurrentOwner(ownerUid, generation)) return@withLock
                    if (inserted) "Focus session completed and saved!" else null
                } else {
                    "${snap.phase.label} completed!"
                }

                val nextSnap = if (result.shouldAutoStartNextPhase) {
                    val nextPhase = engine.nextPhaseAfter(
                        completedPhase = result.snapshot.phase,
                        completedFocusCycles = result.snapshot.completedFocusCycles,
                        sessionsBeforeLongBreak = currentSettings.sessionsBeforeLongBreak
                    )
                    engine.start(
                        current = engine.selectPhase(result.snapshot, nextPhase, currentSettings).snapshot,
                        settings = currentSettings
                    ).snapshot
                } else {
                    result.snapshot
                }

                preferencesStore.saveSnapshot(nextSnap)
                if (!isCurrentOwner(ownerUid, generation)) return@withLock
                currentSnapshot = nextSnap
                notificationManager.cancelAlarm(snap.sessionId)
                if (nextSnap.status == TimerStatus.RUNNING) {
                    notificationManager.schedulePhaseCompletionAlarm(nextSnap)
                }
                publishSnapshot(
                    snapshot = nextSnap,
                    remainingMillis = engine.computeRemainingMillis(nextSnap),
                    message = message
                )
                if (nextSnap.status == TimerStatus.RUNNING) {
                    startTicker(ownerUid, generation)
                }
            } else {
                if (result.snapshot != snap) {
                    preferencesStore.saveSnapshot(result.snapshot)
                    if (!isCurrentOwner(ownerUid, generation)) return@withLock
                    currentSnapshot = result.snapshot
                    notificationManager.schedulePhaseCompletionAlarm(result.snapshot)
                }
                publishSnapshot(result.snapshot, result.remainingMillis)
            }
        }
    }

    private fun startTicker(ownerUid: String, generation: Long) {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive && isCurrentOwner(ownerUid, generation)) {
                delay(TICK_INTERVAL_MS)
                reconcileLocked(ownerUid, generation)
                val status = currentSnapshot?.status
                if (status != TimerStatus.RUNNING) break
            }
        }
    }

    private fun isCurrentOwner(ownerUid: String, generation: Long): Boolean =
        ownerUid == currentOwnerUid && generation == ownerGeneration

    private fun ensureSnapshot(ownerUid: String): ActiveTimerSnapshot {
        return currentSnapshot?.takeIf { it.ownerUid == ownerUid }
            ?: engine.createIdleSnapshot(ownerUid, FocusPhase.FOCUS, currentSettings)
    }

    private fun publishSnapshot(
        snapshot: ActiveTimerSnapshot,
        remainingMillis: Long = engine.computeRemainingMillis(snapshot),
        isRestoring: Boolean = false,
        message: String? = _uiState.value.statusMessage
    ) {
        val elapsedMillis = engine.computeElapsedActiveMillis(snapshot)

        _uiState.update {
            it.copy(
                ownerUid = snapshot.ownerUid,
                phase = snapshot.phase,
                status = snapshot.status,
                remainingMillis = remainingMillis.coerceAtLeast(0L),
                plannedDurationSeconds = snapshot.plannedDurationSeconds,
                progress = engine.computeProgress(snapshot, remainingMillis),
                elapsedActiveSeconds = (elapsedMillis / 1_000L).toInt().coerceAtLeast(0),
                selectedWorkspaceId = snapshot.workspaceId,
                topicName = snapshot.topicName,
                completedFocusCycles = snapshot.completedFocusCycles,
                settings = currentSettings,
                isRestoring = isRestoring,
                statusMessage = message,
                notificationsEnabled = notificationManager.hasNotificationPermission()
            )
        }
    }

    override fun onCleared() {
        tickerJob?.cancel()
        dailySummaryJob?.cancel()
        observerJobs.forEach { it.cancel() }
        super.onCleared()
    }

    companion object {
        private const val TICK_INTERVAL_MS = 250L
    }
}

class FocusTimerViewModelFactory(
    private val application: Application,
    private val initialOwnerUid: String
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FocusTimerViewModel::class.java))
        return FocusTimerViewModel(application, initialOwnerUid) as T
    }
}
