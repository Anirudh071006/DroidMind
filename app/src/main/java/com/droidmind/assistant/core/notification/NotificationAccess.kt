package com.droidmind.assistant.core.notification

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.droidmind.assistant.service.notification.DroidMindNotificationListener

object NotificationAccess {
    fun granted(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT < 27) false else {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.isNotificationListenerAccessGranted(
            ComponentName(context, DroidMindNotificationListener::class.java)
        ) == true
        }
    } catch (_: RuntimeException) { false }
}
