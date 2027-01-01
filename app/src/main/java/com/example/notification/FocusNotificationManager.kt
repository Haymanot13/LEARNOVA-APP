package com.example.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.model.ActiveTimerSnapshot
import com.example.model.FocusPhase
import com.example.MainActivity

class FocusNotificationManager(private val context: Context) {

    private val notificationManager =
        context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val alarmManager =
        context.applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    init {
        createNotificationChannel()
    }

    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Focus Timer Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when focus sessions and breaks complete."
                enableVibration(true)
                enableLights(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedulePhaseCompletionAlarm(snapshot: ActiveTimerSnapshot): Boolean {
        val sessionId = snapshot.sessionId.trim()
        val endEpochMillis = snapshot.endEpochMillis

        if (sessionId.isBlank() || endEpochMillis == null || endEpochMillis <= System.currentTimeMillis()) {
            return false
        }

        val pendingIntent = createPendingIntent(snapshot) ?: return false

        cancelAlarm(sessionId)

        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    endEpochMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    endEpochMillis,
                    pendingIntent
                )
            }
            return true
        } catch (_: SecurityException) {
            try {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    endEpochMillis,
                    pendingIntent
                )
                return true
            } catch (_: Exception) {
                return false
            }
        } catch (_: Exception) {
            return false
        }
    }

    fun cancelAlarm(sessionId: String): Boolean {
        val cleanSessionId = sessionId.trim()
        if (cleanSessionId.isBlank()) return false

        val intent = Intent(context.applicationContext, FocusTimerReceiver::class.java).apply {
            action = ACTION_FOCUS_TIMER_FINISHED
            data = Uri.parse("focustimer://$cleanSessionId")
            putExtra(EXTRA_SESSION_ID, cleanSessionId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            stableNotificationRequestCode(cleanSessionId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
        return true
    }

    fun sendPhaseCompleteNotification(
        phase: FocusPhase,
        topicName: String,
        workspaceTitle: String = "",
        sessionId: String = ""
    ): Boolean {
        if (!hasNotificationPermission()) return false

        val displayTopic = topicName.ifBlank { "General Study" }
        val displayWorkspace = workspaceTitle.trim().ifBlank { "your study workspace" }
        val title = when (phase) {
            FocusPhase.FOCUS -> "Focus Session Complete!"
            FocusPhase.SHORT_BREAK -> "Short Break Over!"
            FocusPhase.LONG_BREAK -> "Long Break Over!"
        }
        val content = when (phase) {
            FocusPhase.FOCUS -> "Great work! You focused on $displayTopic in $displayWorkspace."
            FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK ->
                "Break finished for $displayTopic in $displayWorkspace. Time to get back into focus mode!"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context.applicationContext,
            stableNotificationRequestCode("open_${sessionId.ifBlank { "${phase.name}_${topicName}_${workspaceTitle}" }}", 9000),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        val identity = sessionId.ifBlank { "${phase.name}_${topicName}_${workspaceTitle}" }
        val notificationId = NOTIFICATION_ID_OFFSET +
            (stableNotificationRequestCode(identity, 0) and 0x0FFFFFFF)
        return submitNotification(notificationId, notification)
    }

    internal fun submitNotification(notificationId: Int, notification: Notification): Boolean =
        if (!hasNotificationPermission()) {
            false
        } else {
            try {
                notificationManager.notify(notificationId, notification)
                true
            } catch (_: SecurityException) {
                false
            } catch (_: Exception) {
                false
            }
        }

    fun notificationIdForSession(sessionId: String): Int =
        NOTIFICATION_ID_OFFSET +
            (stableNotificationRequestCode(sessionId.trim(), 0) and 0x0FFFFFFF)

    private fun createPendingIntent(snapshot: ActiveTimerSnapshot): PendingIntent? {
        val cleanSessionId = snapshot.sessionId.trim()
        if (cleanSessionId.isBlank()) return null

        val intent = Intent(context.applicationContext, FocusTimerReceiver::class.java).apply {
            action = ACTION_FOCUS_TIMER_FINISHED
            data = Uri.parse("focustimer://$cleanSessionId")
            putExtra(EXTRA_SESSION_ID, cleanSessionId)
            putExtra(EXTRA_OWNER_UID, snapshot.ownerUid)
            putExtra(EXTRA_PHASE_NAME, snapshot.phase.name)
            putExtra(EXTRA_TOPIC_NAME, snapshot.topicName)
            putExtra(EXTRA_WORKSPACE_ID, snapshot.workspaceId)
            putExtra(EXTRA_PLANNED_END_EPOCH, snapshot.endEpochMillis ?: 0L)
        }

        return PendingIntent.getBroadcast(
            context.applicationContext,
            stableNotificationRequestCode(cleanSessionId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stableNotificationRequestCode(value: String, offset: Int = 0): Int {
        var hash = 0x811C9DC5.toInt()
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            hash = (hash xor (byte.toInt() and 0xff)) * 0x01000193
        }
        return offset xor hash
    }

    companion object {
        const val CHANNEL_ID = "focus_timer_alerts"
        const val ACTION_FOCUS_TIMER_FINISHED = "com.example.focus.ACTION_FOCUS_TIMER_FINISHED"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_OWNER_UID = "extra_owner_uid"
        const val EXTRA_PHASE_NAME = "extra_phase_name"
        const val EXTRA_TOPIC_NAME = "extra_topic_name"
        const val EXTRA_WORKSPACE_ID = "extra_workspace_id"
        const val EXTRA_PLANNED_END_EPOCH = "extra_planned_end_epoch"
        private const val NOTIFICATION_ID_OFFSET = 7000
    }
}
