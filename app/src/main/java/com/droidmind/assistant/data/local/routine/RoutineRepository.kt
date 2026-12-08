package com.droidmind.assistant.data.local.routine

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.droidmind.assistant.core.routine.*
import com.droidmind.assistant.service.routine.RoutineScheduler
import com.droidmind.assistant.service.routine.RoutineActions
import java.io.File
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Single-process repository; all changes and executions share the same mutex. */
class RoutineRepository internal constructor(
    private val db: RoutineDatabase,
    private val schedule: suspend (Boolean) -> Unit,
    private val action: suspend (RoutineEntity) -> RoutineOutcome,
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val nextTriggers: suspend (List<RoutineEntity>, ZonedDateTime) -> Unit = { _, _ -> }
) {
    private val dao = db.routines()
    private val lock = Mutex()
    val routines = dao.observeRoutines()
    val history = dao.observeRuns()

    suspend fun create(spec: RoutineSpec): String = lock.withLock {
        db.withTransaction {
            check(dao.count() < RoutinePolicy.MAX_ROUTINES) { "Routine limit reached." }
            val id = UUID.randomUUID().toString()
            dao.insert(RoutineEntity(id, spec.title, spec.kind.name, spec.hour, spec.minute, spec.daysMask))
            id // Creation never enables or schedules a routine.
        }
    }

    /** Editing disables the old schedule. Explicit re-enable required. */
    suspend fun edit(id: String, spec: RoutineSpec): Boolean = lock.withLock {
        val old = dao.find(id) ?: return@withLock false
        dao.update(old.copy(title = spec.title, kind = spec.kind.name, hour = spec.hour,
            minute = spec.minute, daysMask = spec.daysMask, enabled = false))
        schedule(dao.enabled().isNotEmpty())
        refreshTriggersLocked()
        true
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Boolean = lock.withLock {
        val old = dao.find(id) ?: return@withLock false
        if (enabled) {
            old.spec() // Validate stored configuration before scheduling.
            schedule(true) // Do not mark enabled if scheduling fails.
            if (!old.enabled) dao.update(old.copy(enabled = true, enabledAt = clock().toInstant().toEpochMilli()))
        } else {
            dao.update(old.copy(enabled = false)) // Fail closed even if cancelling work fails.
            schedule(dao.enabled().isNotEmpty())
        }
        refreshTriggersLocked()
        true
    }

    suspend fun delete(id: String) = lock.withLock {
        dao.delete(id)
        schedule(dao.enabled().isNotEmpty())
        refreshTriggersLocked()
    }
    suspend fun clearHistory() = lock.withLock { dao.clearHistory() }

    /** Call on future Routines screen entry to reconcile work and prune old logs. */
    suspend fun reconcile() = lock.withLock {
        val now = clock().toInstant().toEpochMilli()
        dao.recoverInterrupted()
        dao.prune(now - RoutinePolicy.RETENTION_MS)
        dao.trim()
        schedule(dao.enabled().isNotEmpty())
        refreshTriggersLocked()
    }

    private suspend fun refreshTriggersLocked() {
        nextTriggers(dao.enabled(), clock())
    }

    internal suspend fun refreshWakeups() = lock.withLock { refreshTriggersLocked() }

    internal suspend fun runDue(): String = lock.withLock {
        dao.recoverInterrupted()
        val rows = dao.enabled()
        val skipped = linkedMapOf<String, Int>()
        val outcomes = linkedMapOf<RoutineRunStatus, Int>()
        fun skip(reason: String) { skipped[reason] = (skipped[reason] ?: 0) + 1 }
        for (row in rows) {
            val now = clock()
            val time = now.toInstant().toEpochMilli()
            val day = now.toLocalDate().toEpochDay()
            val spec = try { row.spec() } catch (_: IllegalArgumentException) { skip("Invalid saved configuration"); continue }
            val eligibility = RoutinePolicy.eligibility(spec, now, row.enabled, row.enabledAt, row.lastClaimedDay)
            if (eligibility != RoutineEligibility.DUE) { skip(eligibility.label); continue }
            // Durable claim BEFORE side effect. High-water mark survives history deletion.
            db.withTransaction {
                dao.update(row.copy(lastClaimedDay = day))
                dao.insertRun(RoutineRunEntity(row.id, day, time, RoutineRunStatus.STARTED.name, "Execution claimed."))
            }
            val result = try { action(row) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { RoutineOutcome(RoutineRunStatus.FAILED, "Routine action failed.") }
            dao.finish(row.id, day, result.status.name, result.detail.take(160))
            outcomes[result.status] = (outcomes[result.status] ?: 0) + 1
        }
        dao.prune(clock().toInstant().toEpochMilli() - RoutinePolicy.RETENTION_MS)
        dao.trim()
        refreshTriggersLocked()
        buildString {
            append("Enabled: ${rows.size}; executed: ${outcomes.values.sum()}.")
            outcomes.forEach { (status, count) -> append("\n${status.name}: $count") }
            skipped.forEach { (reason, count) -> append("\n$reason: $count") }
        }
    }

    companion object {
        @Volatile private var instance: RoutineRepository? = null
        fun get(context: Context): RoutineRepository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val database = Room.databaseBuilder(app, RoutineDatabase::class.java,
                    File(app.noBackupFilesDir, "droidmind_routines.db").absolutePath).build()
                val scheduler = RoutineScheduler(app)
                val actions = RoutineActions(app)
                RoutineRepository(database, scheduler::sync, actions::execute, nextTriggers = scheduler::refresh).also { instance = it }
            }
        }
    }
}

data class RoutineOutcome(val status: RoutineRunStatus, val detail: String) {
    init { require(status != RoutineRunStatus.STARTED) }
}
