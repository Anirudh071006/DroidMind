package com.droidmind.assistant.service.routine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutineRunStatus
import com.droidmind.assistant.data.local.routine.RoutineEntity
import com.droidmind.assistant.data.local.routine.RoutineOutcome

/** Strict allowlist: no agent tool execution, cloud requests, app launches or arbitrary intents. */
class RoutineActions(private val context: Context) {
    suspend fun execute(row: RoutineEntity): RoutineOutcome = when (row.spec().kind) {
        RoutineKind.REMINDER -> reminder(row)
        RoutineKind.BATTERY_CHECK -> battery()
    }

    /** Explicit user-triggered diagnostics; no routine, history or occurrence is created. */
    fun testReminder(): RoutineOutcome = reminder(
        RoutineEntity("droidmind-test-reminder", "Test notification from DroidMind", RoutineKind.REMINDER.name, 0, 0, 127)
    )

    private fun battery(): RoutineOutcome {
        val info = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = info?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = info?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0 || level > scale) return RoutineOutcome(RoutineRunStatus.FAILED, "Battery status unavailable.")
        return RoutineOutcome(RoutineRunStatus.COMPLETED, "Battery: ${level * 100L / scale}%.")
    }

    private fun reminder(row: RoutineEntity): RoutineOutcome {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return RoutineOutcome(RoutineRunStatus.BLOCKED, "Notification permission not granted.")
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return RoutineOutcome(RoutineRunStatus.FAILED, "Notification service unavailable.")
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Routine reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "User-enabled DroidMind reminders"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        })
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE)
            return RoutineOutcome(RoutineRunStatus.BLOCKED, "Routine notifications disabled in Android settings.")
        val publicNotice = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("DroidMind reminder").build()
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("DroidMind reminder")
            .setContentText(row.title).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotice).setAutoCancel(true).setOnlyAlertOnce(true)
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            builder.setContentIntent(PendingIntent.getActivity(context, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        try { manager.notify(row.id, 1, builder.build()) }
        catch (_: SecurityException) { return RoutineOutcome(RoutineRunStatus.BLOCKED, "Notification permission unavailable.") }
        return RoutineOutcome(RoutineRunStatus.HANDED_OFF, "Reminder submitted to Android; delivery not verified.")
    }
    companion object { const val CHANNEL = "droidmind_routine_reminders" }
}
