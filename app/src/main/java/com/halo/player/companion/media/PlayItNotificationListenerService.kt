package com.halo.player.companion.media

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class PlayItNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn ?: return
        try {
            val app = applicationContext as? com.halo.player.HaloApplication ?: return
            app.mediaSessionCompanion.refreshActiveSessions()
        } catch (_: Exception) { }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn ?: return
        try {
            val app = applicationContext as? com.halo.player.HaloApplication ?: return
            app.mediaSessionCompanion.refreshActiveSessions()
        } catch (_: Exception) { }
    }

    companion object {
        @Volatile
        var instance: PlayItNotificationListenerService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val componentName = ComponentName(context, PlayItNotificationListenerService::class.java)
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return flat.split(":").any {
                ComponentName.unflattenFromString(it) == componentName
            }
        }
    }
}
