package com.droidmind.assistant.service.routine

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.droidmind.assistant.data.local.routine.RoutineRepository
import kotlinx.coroutines.CancellationException

class RoutineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val report = RoutineRepository.get(applicationContext).runDue()
        Log.i("DroidMindRoutine", "Background sweep: $report")
        Result.success()
    } catch (e: CancellationException) { throw e }
    catch (e: Exception) {
        Log.e("DroidMindRoutine", "Background sweep failed: ${e.javaClass.simpleName}")
        // Retry infrastructure failures. The Room high-water mark prevents action replay.
        Result.retry()
    }
}
