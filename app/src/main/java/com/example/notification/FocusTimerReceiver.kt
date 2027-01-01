package com.example.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.db.LearnovaDatabase
import com.example.data.preferences.FocusPreferencesDataStore
import com.example.data.repository.FocusSessionRepository
import com.example.focus.FocusClock
import com.example.focus.FocusTimerEngine
import com.example.focus.FocusTimerTransitionLock
import com.example.focus.SystemFocusClock
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusPhase
import com.example.model.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

class FocusTimerReceiver : BroadcastReceiver() {

    companion object {
        private val PROCESSED_LOCK = Any()
        internal suspend fun resolveWorkspaceTitle(context: Context, workspaceId: String): String {
            val cleanId = workspaceId.trim()
            if (cleanId.isBlank()) return "your study workspace"
            return try {
                LearnovaDatabase.getDatabase(context).workspaceDao()
                    .getWorkspaceById(cleanId)
                    ?.title
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "your study workspace"
            } catch (_: Exception) {
                "your study workspace"
            }
        }

        internal fun deliverOnce(
            context: Context,
            processedKey: String,
            deliver: () -> Boolean
        ): Boolean = synchronized(PROCESSED_LOCK) {
            val preferences = context.applicationContext.getSharedPreferences(
                "focus_notification_processed",
                Context.MODE_PRIVATE
            )
            if (preferences.getBoolean(processedKey, false)) {
                false
            } else {
                val submitted = deliver()
                if (submitted) {
                    preferences.edit().putBoolean(processedKey, true).commit()
                } else {
                    false
                }
            }
        }

        internal suspend fun processAlarm(
            context: Context,
            ownerUid: String,
            sessionId: String,
            phase: FocusPhase,
            plannedEndEpoch: Long,
            workspaceId: String,
            topicName: String,
            preferences: FocusPreferencesDataStore = FocusPreferencesDataStore(context),
            sessionRepository: FocusSessionRepository = FocusSessionRepository(context),
            notificationManager: FocusNotificationManager = FocusNotificationManager(context),
            clock: FocusClock = SystemFocusClock,
            notifyOnCompletion: Boolean = true
        ): ActiveTimerSnapshot? = FocusTimerTransitionLock.mutex.withLock {
            if (ownerUid.isBlank() || sessionId.isBlank() || plannedEndEpoch <= 0L) return@withLock null
            if (preferences.getActiveOwnerUid() != ownerUid) return@withLock null

            val persisted = preferences.getSnapshot(ownerUid) ?: return@withLock null
            if (
                persisted.ownerUid != ownerUid ||
                persisted.sessionId != sessionId ||
                persisted.phase != phase ||
                persisted.status !in setOf(TimerStatus.RUNNING, TimerStatus.PHASE_COMPLETE) ||
                persisted.endEpochMillis != plannedEndEpoch ||
                persisted.workspaceId != workspaceId ||
                persisted.topicName != topicName
            ) {
                return@withLock null
            }

            val settings = preferences.getSettings(ownerUid)
            if (preferences.getActiveOwnerUid() != ownerUid) return@withLock null
            val engine = FocusTimerEngine(clock)
            val transition = engine.reconcile(persisted, settings)
            if (transition.snapshot.status == TimerStatus.RUNNING) {
                if (transition.snapshot != persisted) {
                    preferences.saveSnapshot(transition.snapshot)
                }
                if (preferences.getActiveOwnerUid() == ownerUid) {
                    notificationManager.schedulePhaseCompletionAlarm(transition.snapshot)
                }
                return@withLock transition.snapshot
            }

            transition.sessionToPersist?.let { sessionRepository.recordSession(it) }

            val processedKey = "processed_${ownerUid}_${sessionId}_${phase.name}_${plannedEndEpoch}"
            if (
                notifyOnCompletion &&
                preferences.getActiveOwnerUid() == ownerUid &&
                notificationManager.hasNotificationPermission()
            ) {
                val workspaceTitle = resolveWorkspaceTitle(context, persisted.workspaceId)
                if (preferences.getActiveOwnerUid() == ownerUid) {
                    deliverOnce(context, processedKey) {
                        notificationManager.sendPhaseCompleteNotification(
                            phase = phase,
                            topicName = persisted.topicName,
                            workspaceTitle = workspaceTitle,
                            sessionId = sessionId
                        )
                    }
                }
            }

            val completed = transition.snapshot
            if (completed != persisted) preferences.saveSnapshot(completed)
            notificationManager.cancelAlarm(sessionId)

            val shouldAutoStart = transition.shouldAutoStartNextPhase ||
                (persisted.status == TimerStatus.PHASE_COMPLETE && engine.shouldAutoStartAfter(phase, settings))
            if (!shouldAutoStart) return@withLock completed

            val nextPhase = engine.nextPhaseAfter(
                completedPhase = completed.phase,
                completedFocusCycles = completed.completedFocusCycles,
                sessionsBeforeLongBreak = settings.sessionsBeforeLongBreak
            )
            val nextSnapshot = engine.start(
                current = engine.selectPhase(completed, nextPhase, settings).snapshot,
                settings = settings
            ).snapshot
            if (preferences.getActiveOwnerUid() != ownerUid) return@withLock completed
            preferences.saveSnapshot(nextSnapshot)
            if (preferences.getActiveOwnerUid() == ownerUid) {
                notificationManager.schedulePhaseCompletionAlarm(nextSnapshot)
            }
            nextSnapshot
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != FocusNotificationManager.ACTION_FOCUS_TIMER_FINISHED) return

        val sessionId = intent.getStringExtra(FocusNotificationManager.EXTRA_SESSION_ID)?.trim().orEmpty()
        if (sessionId.isBlank()) return

        val phaseName = intent.getStringExtra(FocusNotificationManager.EXTRA_PHASE_NAME).orEmpty()
        val phase = runCatching { FocusPhase.valueOf(phaseName) }.getOrNull() ?: return

        val plannedEndEpoch = intent.getLongExtra(FocusNotificationManager.EXTRA_PLANNED_END_EPOCH, 0L)
        val ownerUid = intent.getStringExtra(FocusNotificationManager.EXTRA_OWNER_UID).orEmpty()
        val alarmWorkspaceId = intent.getStringExtra(FocusNotificationManager.EXTRA_WORKSPACE_ID).orEmpty()
        val alarmTopicName = intent.getStringExtra(FocusNotificationManager.EXTRA_TOPIC_NAME).orEmpty()
        if (ownerUid.isBlank() || plannedEndEpoch <= 0L) return

        val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                processAlarm(
                    context = context,
                    ownerUid = ownerUid,
                    sessionId = sessionId,
                    phase = phase,
                    plannedEndEpoch = plannedEndEpoch,
                    workspaceId = alarmWorkspaceId,
                    topicName = alarmTopicName
                )
            } catch (_: Exception) {
                // Submission and persistence failures remain non-fatal.
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
