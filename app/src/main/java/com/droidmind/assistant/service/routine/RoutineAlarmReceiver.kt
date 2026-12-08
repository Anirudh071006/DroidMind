package com.droidmind.assistant.service.routine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.droidmind.assistant.data.local.routine.RoutineRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Explicit alarm receiver and system clock/boot reconciliation; no arbitrary intent actions. */
class RoutineAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in allowed) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Short local DB/action work only. Periodic recovery remains available if interrupted.
                withTimeout(8_000L) {
                    val repository = RoutineRepository.get(app)
                    if (action == RoutineScheduler.ACTION_DUE) {
                        Log.i("DroidMindRoutine", "Alarm sweep: ${repository.runDue()}")
                    } else {
                        repository.refreshWakeups()
                        Log.i("DroidMindRoutine", "Schedule triggers reconciled")
                    }
                }
            } catch (e: Exception) {
                Log.e("DroidMindRoutine", "Alarm reconciliation failed: ${e.javaClass.simpleName}")
            } finally { pending.finish() }
        }
    }
    companion object {
        private val allowed = setOf(RoutineScheduler.ACTION_DUE, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
    }
}
