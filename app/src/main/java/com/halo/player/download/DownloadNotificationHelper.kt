package com.halo.player.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.halo.player.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages system notification channels and posts a single consolidated session-completion
 * notification listing downloaded videos once all queued items finish (no active
 * progress notification in the notification shade during downloads).
 */
@Singleton
class DownloadNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val channelsEnsured = AtomicBoolean(false)

    private val notificationManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannels() {
        if (!channelsEnsured.compareAndSet(false, true)) return
        val nm = notificationManager
        runCatching { nm.cancel(NOTIFICATION_ID_PROGRESS) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { nm.deleteNotificationChannel(CHANNEL_PROGRESS_ID) }
            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE_ID,
                "Hoàn tất tải xuống",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Thông báo khi tải xong các video trong cùng phiên"
                setShowBadge(true)
            }
            nm.createNotificationChannel(completeChannel)
        }
    }

    fun showSessionCompletedNotification(session: FinishedDownloadSession) {
        val completed = session.completedItems
        val failed = session.failedItems
        if (completed.isEmpty()) return

        ensureChannels()

        val title: String = when {
            completed.size == 1 && failed.isEmpty() -> "Tải xuống hoàn tất"
            failed.isEmpty() -> "Đã tải xong ${completed.size} video"
            else -> "Hoàn tất: ${completed.size} video đã tải, ${failed.size} lỗi"
        }

        val collapsedSummary = if (completed.size == 1) {
            completed.first().title
        } else {
            val firstThree = completed.take(3).joinToString(", ") { it.title }
            if (completed.size > 3) "$firstThree, +${completed.size - 3} video khác" else firstThree
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_COMPLETE_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setColor(BRAND_GREEN)
            .setContentTitle(title)
            .setContentText(collapsedSummary)
            .setContentIntent(createOpenAppPendingIntent(openDownloadedTab = true))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (completed.size == 1 && failed.isEmpty()) {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText("✓ ${completed.first().title}\nĐã lưu để nghe ngoại tuyến.")
            )
        } else {
            val inbox = NotificationCompat.InboxStyle()
                .setBigContentTitle(title)
            val maxListed = 5
            completed.take(maxListed).forEach { item ->
                inbox.addLine("✓ ${item.title}")
            }
            if (completed.size > maxListed) {
                inbox.addLine("+ ${completed.size - maxListed} video khác")
            }
            if (failed.isNotEmpty()) {
                inbox.addLine("✕ Không tải được ${failed.size} video")
            }
            inbox.setSummaryText("Chạm để mở danh sách Đã tải")
            builder.setStyle(inbox)
        }

        val notifId = NOTIFICATION_ID_COMPLETE_BASE + ((session.sessionId % 100L).toInt())
        runCatching {
            notificationManager.notify(notifId, builder.build())
        }
    }

    private fun createOpenAppPendingIntent(openDownloadedTab: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openDownloadedTab) {
                putExtra(MainActivity.EXTRA_OPEN_DOWNLOADED_LIBRARY, true)
            }
        }
        val reqCode = if (openDownloadedTab) 4102 else 4101
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    companion object {
        const val CHANNEL_PROGRESS_ID = "playit_download_progress_channel"
        const val CHANNEL_COMPLETE_ID = "playit_download_complete_channel"
        const val NOTIFICATION_ID_PROGRESS = 2003
        const val NOTIFICATION_ID_COMPLETE_BASE = 2100
        private const val BRAND_GREEN = 0xFF1DB954.toInt()
    }
}
