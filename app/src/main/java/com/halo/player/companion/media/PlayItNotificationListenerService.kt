package com.halo.player.companion.media

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class PlayItNotificationListenerService : NotificationListenerService() {

    @Inject
    lateinit var mediaSessionCompanion: MediaSessionCompanion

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
            if (::mediaSessionCompanion.isInitialized) {
                mediaSessionCompanion.refreshActiveSessions()
            }
        } catch (_: Exception) { }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn ?: return
        try {
            if (::mediaSessionCompanion.isInitialized) {
                mediaSessionCompanion.refreshActiveSessions()
            }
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
