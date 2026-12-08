package com.droidmind.assistant.data.local.notification

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.droidmind.assistant.core.notification.NotificationAccess
import com.droidmind.assistant.core.notification.NotificationDashboardFilter
import com.droidmind.assistant.core.notification.NotificationCapturePolicy as Policy
import java.io.File
import java.time.ZoneId
import com.droidmind.assistant.core.notification.NotificationIntelligence as Intelligence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-process singleton shared by the listener and setup screen. No cloud dependency. */
class NotificationCaptureRepository internal constructor(
    private val database: NotificationMetadataDatabase,
    private val hasAccess: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis
) {
    data class State(
        val ready: Boolean = false,
        val granted: Boolean = false,
        val enabled: Boolean = false,
        val selected: Set<String> = emptySet(),
        val generation: Long = 0,
        val count: Int = 0,
        val recent: List<NotificationMetadataEntity> = emptyList(),
        val error: Boolean = false
    )

    private val lock = Mutex()
    private val dao = database.notifications()
    private val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()

    private fun invalidate(): Long {
        val next = mutable.value.generation + 1
        mutable.value = mutable.value.copy(ready = false, enabled = false, generation = next)
        return next
    }

    private suspend fun publish(config: NotificationCaptureConfig, generation: Long) {
        val allowed = Policy.selectedPackages(config.selectedPackages.split(',').toSet())
        val granted = hasAccess()
        mutable.value = State(ready = true, granted = granted,
            enabled = config.enabled && granted && allowed.isNotEmpty(),
            selected = allowed, generation = generation, count = dao.count(), recent = dao.recent())
    }

    private suspend fun prune() {
        val now = clock()
        dao.prune(now - Policy.RETENTION_MS, now)
        dao.trim(Policy.MAX_ROWS)
    }

    // Operations are serialized; queued events from before a consent change cannot be reinserted.
    suspend fun refresh() = lock.withLock {
        try {
            val config = dao.config() ?: NotificationCaptureConfig()
            val generation = if (config.enabled && !hasAccess()) invalidate() else mutable.value.generation
            val effective = database.withTransaction {
                val result = if (config.enabled && !hasAccess()) {
                    config.copy(enabled = false).also { dao.saveConfig(it); dao.clear() }
                } else config
                prune()
                result
            }
            publish(effective, generation)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failClosed() }
    }

    suspend fun configure(enabled: Boolean, requested: Set<String>): Boolean = lock.withLock {
        val generation = invalidate()
        try {
            val selected = Policy.selectedPackages(requested)
            val effective = enabled && hasAccess() && selected.isNotEmpty()
            val config = NotificationCaptureConfig(enabled = effective,
                selectedPackages = selected.sorted().joinToString(","))
            database.withTransaction {
                val old = dao.config() ?: NotificationCaptureConfig()
                // Consent changes discard previous records, including deselected app metadata.
                if (!effective || old.selectedPackages != config.selectedPackages || !old.enabled) dao.clear()
                dao.saveConfig(config)
                prune()
            }
            publish(config, generation)
            !enabled || mutable.value.enabled
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failClosed(); false }
    }

    suspend fun clear(): Boolean = lock.withLock {
        val generation = invalidate()
        try {
            val config = database.withTransaction {
                dao.clear()
                val old = dao.config() ?: NotificationCaptureConfig()
                if (old.enabled && !hasAccess()) old.copy(enabled = false).also { dao.saveConfig(it) }
                else old
            }
            publish(config, generation)
            true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failClosed(); false }
    }

    /** Only the listener passes sanitized metadata; no Notification object is retained. */
    internal suspend fun record(generation: Long, row: NotificationMetadataEntity): Boolean = lock.withLock {
        val current = mutable.value
        if (!current.ready || current.generation != generation || !current.enabled ||
            !hasAccess() || row.packageName !in current.selected ||
            row.packageName !in Policy.supportedApps ||
            !Policy.validTimestamp(row.postedAt, clock()) ||
            row.id.length != 64 || row.id.any { it !in "0123456789abcdef" } ||
            Policy.category(row.category) != row.category) return@withLock false
        try {
            database.withTransaction { dao.upsert(row); prune() }
            mutable.value = current.copy(count = dao.count(), recent = dao.recent())
            true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failClosed(); false }
    }

    data class SummarySnapshot(val generation: Long, val summary: Intelligence.Summary)

    // A consistent snapshot of all retained rows, not only the 10-row preview.
    suspend fun summarySnapshot(period: Intelligence.Period,
                                filter: NotificationDashboardFilter = NotificationDashboardFilter()): SummarySnapshot? = lock.withLock {
        val current = mutable.value
        if (!current.ready || !current.enabled || current.error || !hasAccess()) return@withLock null
        try {
            val now = clock()
            if (filter.packageName != null && filter.packageName !in current.selected) return@withLock null
            val rows = dao.summaryRows().map { Intelligence.Event(it.packageName, it.postedAt, it.category) }
                .filter(filter::matches)
            if (!hasAccess()) return@withLock null
            SummarySnapshot(current.generation,
                Intelligence.summarize(rows, current.selected, period, now, ZoneId.systemDefault()))
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failClosed(); null }
    }

    /** Consent changes, clearing history or revoked OS access invalidate reviewed snapshots. */
    suspend fun canUseSummary(generation: Long): Boolean = lock.withLock {
        val current = mutable.value
        current.ready && current.enabled && !current.error && current.generation == generation && hasAccess()
    }

    private fun failClosed() {
        invalidate()
        mutable.value = mutable.value.copy(error = true, granted = hasAccess())
    }

    companion object {
        @Volatile private var instance: NotificationCaptureRepository? = null
        fun get(context: Context): NotificationCaptureRepository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val path = File(app.noBackupFilesDir, "notification_metadata.db").absolutePath
                val db = Room.databaseBuilder(app, NotificationMetadataDatabase::class.java, path).build()
                NotificationCaptureRepository(db, { NotificationAccess.granted(app) })
                    .also { instance = it }
            }
        }
    }
}
