package com.droidmind.assistant.service.notification

import android.app.Notification
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.droidmind.assistant.core.notification.NotificationAccess
import com.droidmind.assistant.core.notification.NotificationCapturePolicy as Policy
import com.droidmind.assistant.data.local.notification.NotificationCaptureRepository
import com.droidmind.assistant.data.local.notification.NotificationMetadataEntity
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

/** No historic import, no extras/body access, no dismissal or reply operations. */
class DroidMindNotificationListener : NotificationListenerService() {
    private data class Event(val generation: Long, val row: NotificationMetadataEntity)
    private var connection: CoroutineScope? = null
    private var queue: Channel<Event>? = null
    private val repository by lazy { NotificationCaptureRepository.get(applicationContext) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        stopWorker()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val events = Channel<Event>(64)
        connection = scope
        queue = events
        scope.launch {
            repository.refresh()
            for (event in events) repository.record(event.generation, event.row)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val eventQueue = queue ?: return
        val posted = sbn ?: return
        val current = repository.state.value
        if (!current.ready || !current.enabled) return
        val notification = posted.notification ?: return
        if (!Policy.canCapture(current.enabled, NotificationAccess.granted(this), current.selected,
                posted.packageName, posted.user == Process.myUserHandle(), posted.isOngoing,
                notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                notification.visibility == Notification.VISIBILITY_SECRET)) return
        // Hash key + post time so raw notification tags/keys are never stored.
        val id = MessageDigest.getInstance("SHA-256")
            .digest("${posted.key}\u0000${posted.postTime}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val row = NotificationMetadataEntity(id, posted.packageName, posted.postTime,
            Policy.category(notification.category))
        eventQueue.trySend(Event(current.generation, row)) // bounded, drop if full
    }

    override fun onListenerDisconnected() {
        stopWorker()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        stopWorker()
        super.onDestroy()
    }

    private fun stopWorker() {
        queue?.cancel()
        queue = null
        connection?.cancel()
        connection = null
    }
}
