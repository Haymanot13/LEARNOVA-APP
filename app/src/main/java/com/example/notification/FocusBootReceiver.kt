package com.example.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.FocusPreferencesDataStore
import com.example.model.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FocusBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val action = intent?.action ?: return
        if (action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED)) return

        val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val preferences = FocusPreferencesDataStore(context)
                val ownerUid = preferences.getActiveOwnerUid()
                if (ownerUid.isBlank()) return@launch

                val snapshot = preferences.getSnapshot(ownerUid) ?: return@launch
                val notificationManager = FocusNotificationManager(context)
                if (
                    snapshot.status !in setOf(TimerStatus.RUNNING, TimerStatus.PHASE_COMPLETE) ||
                    snapshot.sessionId.isBlank() ||
                    snapshot.endEpochMillis == null
                ) {
                    notificationManager.cancelAlarm(snapshot.sessionId)
                    return@launch
                }

                FocusTimerReceiver.processAlarm(
                    context = context,
                    ownerUid = ownerUid,
                    sessionId = snapshot.sessionId,
                    phase = snapshot.phase,
                    plannedEndEpoch = snapshot.endEpochMillis,
                    workspaceId = snapshot.workspaceId,
                    topicName = snapshot.topicName,
                    preferences = preferences,
                    notificationManager = notificationManager,
                    notifyOnCompletion = action != Intent.ACTION_BOOT_COMPLETED
                )
            } catch (_: Exception) {
                // Recovery remains best-effort; the persisted snapshot is reconciled on app resume.
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
