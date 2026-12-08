package com.droidmind.assistant.service.routine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutineNextOccurrence
import com.droidmind.assistant.data.local.routine.RoutineEntity
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Periodic recovery plus a wall-clock reminder alarm and time-targeted battery work. */
class RoutineScheduler(private val context: Context) {
    suspend fun sync(enabled: Boolean) = withContext(Dispatchers.IO) {
        val manager = WorkManager.getInstance(context)
        val op = if (enabled) {
            val request = PeriodicWorkRequestBuilder<RoutineWorker>(15, TimeUnit.MINUTES).build()
            manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else manager.cancelUniqueWork(WORK_NAME)
        op.result.get(15, TimeUnit.SECONDS)
        Unit
    }

    // Called under the repository's mutex, after stored schedule changes and every sweep.
    // Do not wait on WorkManager's database from a BroadcastReceiver.
    suspend fun refresh(rows: List<RoutineEntity>, now: ZonedDateTime) = withContext(Dispatchers.IO) {
        val candidates = rows.mapNotNull { row ->
            try {
                val spec = row.spec()
                RoutineNextOccurrence.find(spec, now, row.enabled, row.enabledAt, row.lastClaimedDay)
                    ?.let { spec.kind to it.toEpochMilli() }
            } catch (_: IllegalArgumentException) { null }
        }
        val reminder = candidates.filter { it.first == RoutineKind.REMINDER }.minOfOrNull { it.second }
        val battery = candidates.filter { it.first == RoutineKind.BATTERY_CHECK }.minOfOrNull { it.second }
        val alarm = context.getSystemService(AlarmManager::class.java)
        if (alarm != null) {
            val pending = PendingIntent.getBroadcast(context, REMINDER_REQUEST,
                Intent(context, RoutineAlarmReceiver::class.java).setAction(ACTION_DUE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (reminder == null) alarm.cancel(pending)
            else {
                val trigger = maxOf(reminder, System.currentTimeMillis() + 1000L)
                try {
                    if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) {
                        alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                        Log.i(TAG, "Reminder alarm armed (exact): $trigger")
                    } else {
                        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                        Log.i(TAG, "Reminder alarm armed (inexact): $trigger")
                    }
                } catch (_: SecurityException) {
                    // Access can be revoked between the permission check and the call.
                    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                    Log.i(TAG, "Reminder alarm armed (inexact fallback): $trigger")
                }
            }
        }
        if (battery != null) {
            val delay = (battery - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<RoutineWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS).addTag(BATTERY_TAG).build()
            // Distinct occurrence names prevent a running worker cancelling itself while
            // re-arming the next occurrence. A stale request only rechecks current Room state.
            WorkManager.getInstance(context).enqueueUniqueWork("$BATTERY_TAG-$battery",
                ExistingWorkPolicy.KEEP, request)
            Log.i(TAG, "Battery work requested for: $battery")
        }
        Unit
    }

    companion object {
        const val WORK_NAME = "droidmind-routine-sweep-v1"
        const val ACTION_DUE = "com.droidmind.assistant.ROUTINE_DUE"
        private const val REMINDER_REQUEST = 6102
        private const val BATTERY_TAG = "droidmind-battery-due-v2"
        private const val TAG = "DroidMindRoutine"
    }
}
