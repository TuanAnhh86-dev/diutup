package com.halo.player.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.halo.player.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages notification channels for active Foreground Service downloads (progress, pause/cancel actions)
 * and posts a consolidated session-completion notification once downloads finish.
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Tiến trình tải nhạc",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hiển thị tiến trình tải nhạc ngoại tuyến ở chế độ nền"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE_ID,
                "Hoàn tất tải xuống",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Thông báo khi tải xong các bài hát trong cùng phiên"
                setShowBadge(true)
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(completeChannel)
        }
    }

    fun buildProgressNotification(
        activeTitle: String?,
        overallPercent: Int,
        activeCount: Int,
        queuedCount: Int,
        downloadedBytes: Long = 0L,
        totalBytes: Long = 0L
    ): Notification {
        ensureChannels()

        val remainingCount = (activeCount + queuedCount).coerceAtLeast(1)
        val safePercent = overallPercent.coerceIn(0, 100)
        val cleanTitle = activeTitle?.takeIf { it.isNotBlank() } ?: "Đang chuẩn bị tải nhạc"
        val title = if (remainingCount > 1) {
            "Đang tải ($remainingCount bài): $cleanTitle"
        } else {
            "Đang tải: $cleanTitle"
        }

        val bytesText = formatBytesProgress(downloadedBytes, totalBytes)
        val contentText = buildString {
            if (safePercent > 0) {
                append("$safePercent%")
            } else {
                append("Đang kết nối...")
            }
            if (bytesText.isNotBlank()) {
                append(" • $bytesText")
            }
        }

        return NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(BRAND_GREEN)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(if (safePercent > 0) "$safePercent%" else null)
            .setProgress(100, safePercent, safePercent == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createOpenAppPendingIntent(openDownloadedTab = false))
            .addAction(
                android.R.drawable.ic_media_pause,
                "Tạm dừng",
                createServiceActionPendingIntent(
                    OfflineDownloadForegroundService.ACTION_PAUSE_ALL,
                    reqCode = 4201
                )
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Hủy",
                createServiceActionPendingIntent(
                    OfflineDownloadForegroundService.ACTION_CANCEL_ALL,
                    reqCode = 4202
                )
            )
            .build()
    }

    fun cancelProgressNotification() {
        runCatching { notificationManager.cancel(NOTIFICATION_ID_PROGRESS) }
    }

    fun showPausedByTaskRemovedNotification(pausedCount: Int) {
        if (pausedCount <= 0) return
        ensureChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .setColor(BRAND_GREEN)
            .setContentTitle("Đã tạm dừng tải $pausedCount bài hát")
            .setContentText("Tiến trình tải dở đã được giữ lại. Mở app để bấm Tải tiếp.")
            .setOngoing(false)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createOpenAppPendingIntent(openDownloadedTab = false))
            .build()
        runCatching { notificationManager.notify(NOTIFICATION_ID_PAUSED, notification) }
    }

    fun dismissPausedNotification() {
        runCatching { notificationManager.cancel(NOTIFICATION_ID_PAUSED) }
    }

    fun showSessionCompletedNotification(session: FinishedDownloadSession) {
        val completed = session.completedItems
        val failed = session.failedItems
        if (completed.isEmpty()) return

        ensureChannels()

        val title: String = when {
            completed.size == 1 && failed.isEmpty() -> "Tải xuống hoàn tất"
            failed.isEmpty() -> "Đã tải xong ${completed.size} bài hát"
            else -> "Hoàn tất: ${completed.size} bài đã tải, ${failed.size} lỗi"
        }

        val collapsedSummary = if (completed.size == 1) {
            completed.first().title
        } else {
            val firstThree = completed.take(3).joinToString(", ") { it.title }
            if (completed.size > 3) "$firstThree, +${completed.size - 3} bài khác" else firstThree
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
                inbox.addLine("+ ${completed.size - maxListed} bài khác")
            }
            if (failed.isNotEmpty()) {
                inbox.addLine("✕ Không tải được ${failed.size} bài")
            }
            inbox.setSummaryText("Chạm để mở danh sách Đã tải")
            builder.setStyle(inbox)
        }

        val notifId = NOTIFICATION_ID_COMPLETE_BASE + ((session.sessionId % 100L).toInt())
        runCatching {
            notificationManager.notify(notifId, builder.build())
        }
    }

    private fun createServiceActionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, OfflineDownloadForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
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

    private fun formatBytesProgress(downloadedBytes: Long, totalBytes: Long): String {
        if (downloadedBytes <= 0L && totalBytes <= 0L) return ""
        val mbDown = downloadedBytes / (1024.0 * 1024.0)
        return if (totalBytes > 0L) {
            val mbTotal = totalBytes / (1024.0 * 1024.0)
            String.format(Locale.US, "%.1f / %.1f MB", mbDown, mbTotal)
        } else {
            String.format(Locale.US, "%.1f MB", mbDown)
        }
    }

    companion object {
        const val CHANNEL_PROGRESS_ID = "playit_download_progress_channel"
        const val CHANNEL_COMPLETE_ID = "playit_download_complete_channel"
        const val NOTIFICATION_ID_PROGRESS = 2003
        const val NOTIFICATION_ID_PAUSED = 2004
        const val NOTIFICATION_ID_COMPLETE_BASE = 2100
        private const val BRAND_GREEN = 0xFF1DB954.toInt()
    }
}
