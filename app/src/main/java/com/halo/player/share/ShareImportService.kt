package com.halo.player.share

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.halo.player.MainActivity
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.download.OfflineDownloadManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/**
 * Headless foreground service handling Share Sheet saves (YouTube / TikTok extraction,
 * direct playlist insertion, optional offline download, and silent Google Drive backup)
 * without opening or interrupting the user's current foreground app.
 */
@AndroidEntryPoint
class ShareImportService : Service() {

    @Inject
    lateinit var shareImportCoordinator: ShareImportCoordinator

    @Inject
    lateinit var offlineDownloadManager: OfflineDownloadManager

    @Inject
    lateinit var audioRepository: AudioRepository

    @Inject
    lateinit var playbackRepository: PlaybackRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingJobs = AtomicInteger(0)
    private val resultNotifSeq = AtomicInteger(0)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
        startForegroundCompat(buildProgressNotification("Đang trích xuất & lưu vào Playlist..."))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannels()
        startForegroundCompat(buildProgressNotification("Đang trích xuất & lưu vào Playlist..."))

        if (intent == null) {
            stopIfIdle()
            return START_NOT_STICKY
        }

        when (intent.action) {
            ACTION_IMPORT_SHARED -> {
                val sharedText = intent.getStringExtra(EXTRA_SHARED_TEXT).orEmpty()
                val targetPlaylistId = intent.getLongExtra(EXTRA_TARGET_PLAYLIST_ID, -1L)
                    .takeIf { it > 0L }
                val autoSyncOverride = if (intent.hasExtra(EXTRA_AUTO_SYNC_DRIVE)) {
                    intent.getBooleanExtra(EXTRA_AUTO_SYNC_DRIVE, true)
                } else {
                    null
                }
                val autoDownloadOverride = if (intent.hasExtra(EXTRA_AUTO_DOWNLOAD)) {
                    intent.getBooleanExtra(EXTRA_AUTO_DOWNLOAD, false)
                } else {
                    null
                }

                pendingJobs.incrementAndGet()
                serviceScope.launch {
                    try {
                        val outcome = shareImportCoordinator.importSharedText(
                            rawText = sharedText,
                            explicitPlaylistId = targetPlaylistId,
                            explicitAutoSyncDrive = autoSyncOverride,
                            explicitAutoDownload = autoDownloadOverride
                        )
                        postOutcomeNotification(outcome)
                    } finally {
                        if (pendingJobs.decrementAndGet() <= 0) {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
            ACTION_DOWNLOAD_SHARED_TRACK -> {
                val trackId = intent.getStringExtra(EXTRA_TRACK_ID).orEmpty()
                val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                pendingJobs.incrementAndGet()
                serviceScope.launch {
                    try {
                        if (trackId.isNotBlank()) {
                            audioRepository.getTrackById(trackId)?.let { track ->
                                offlineDownloadManager.downloadSingleTrack(track)
                            }
                        }
                        if (notifId > 0) {
                            notificationManager.cancel(notifId)
                        }
                    } finally {
                        if (pendingJobs.decrementAndGet() <= 0) {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
            ACTION_PLAY_SHARED_TRACK -> {
                val trackId = intent.getStringExtra(EXTRA_TRACK_ID).orEmpty()
                pendingJobs.incrementAndGet()
                serviceScope.launch(Dispatchers.Main.immediate) {
                    try {
                        if (trackId.isNotBlank()) {
                            audioRepository.getTrackById(trackId)?.let { track ->
                                playbackRepository.play(track)
                            }
                        }
                    } finally {
                        if (pendingJobs.decrementAndGet() <= 0) {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
            ACTION_RETRY_DRIVE_SYNC -> {
                val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                pendingJobs.incrementAndGet()
                serviceScope.launch {
                    try {
                        val feedback = shareImportCoordinator.syncBackupToDriveSilently()
                        if (notifId > 0) notificationManager.cancel(notifId)
                        postDriveRetryNotification(feedback)
                    } finally {
                        if (pendingJobs.decrementAndGet() <= 0) {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
            else -> stopIfIdle()
        }

        return START_NOT_STICKY
    }

    private fun stopIfIdle() {
        if (pendingJobs.get() <= 0) {
            stopForegroundAndSelf()
        }
    }

    private fun stopForegroundAndSelf() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching { notificationManager.cancel(NOTIFICATION_ID_PROGRESS) }
        stopSelf()
    }

    private fun postOutcomeNotification(outcome: ShareImportOutcome) {
        val notifId = NOTIFICATION_ID_RESULT_BASE + (resultNotifSeq.incrementAndGet() % 100)
        when (outcome) {
            is ShareImportOutcome.Success -> {
                val itemDesc = if (outcome.addedTracks.size == 1) {
                    outcome.addedTracks.first().title
                } else {
                    "${outcome.addedTracks.size} bài hát"
                }

                val driveLine = when (val d = outcome.driveSync) {
                    DriveSyncFeedback.Synced -> "Đã đồng bộ lên Google Drive"
                    DriveSyncFeedback.SkippedDisabled -> "Tự động đồng bộ Drive đang tắt"
                    DriveSyncFeedback.NotSignedIn -> "Chưa đăng nhập Google Drive — chỉ lưu trên máy"
                    DriveSyncFeedback.NeedsReAuth -> "Cần xác nhận lại Google Drive trong Cài đặt"
                    is DriveSyncFeedback.Failed -> "Chưa đồng bộ được Drive: ${d.reason}"
                }

                val title = "Đã thêm vào \"${outcome.playlistName}\""
                val body = "$itemDesc • $driveLine"

                val openPlaylistIntent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_PLAYLIST_ID, outcome.playlistId)
                }
                val contentPendingIntent = PendingIntent.getActivity(
                    this,
                    notifId,
                    openPlaylistIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )

                val builder = NotificationCompat.Builder(this, CHANNEL_RESULT_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setColor(BRAND_GREEN)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .setBigContentTitle(title)
                            .bigText("$itemDesc\n$driveLine")
                    )
                    .setContentIntent(contentPendingIntent)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

                val primaryTrack = outcome.primaryTrack
                if (primaryTrack != null && outcome.addedTracks.size == 1) {
                    val playIntent = Intent(this, ShareImportService::class.java).apply {
                        action = ACTION_PLAY_SHARED_TRACK
                        putExtra(EXTRA_TRACK_ID, primaryTrack.id)
                    }
                    val playPending = PendingIntent.getService(
                        this,
                        notifId * 10 + 1,
                        playIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    builder.addAction(
                        android.R.drawable.ic_media_play,
                        "Phát ngay",
                        playPending
                    )

                    if (!outcome.downloadTriggered && !primaryTrack.hasOfflineCopy) {
                        val dlIntent = Intent(this, ShareImportService::class.java).apply {
                            action = ACTION_DOWNLOAD_SHARED_TRACK
                            putExtra(EXTRA_TRACK_ID, primaryTrack.id)
                            putExtra(EXTRA_NOTIFICATION_ID, notifId)
                        }
                        val dlPending = PendingIntent.getService(
                            this,
                            notifId * 10 + 2,
                            dlIntent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                        builder.addAction(
                            android.R.drawable.stat_sys_download,
                            "Tải offline",
                            dlPending
                        )
                    }
                }

                if (outcome.driveSync is DriveSyncFeedback.Failed) {
                    val retryIntent = Intent(this, ShareImportService::class.java).apply {
                        action = ACTION_RETRY_DRIVE_SYNC
                        putExtra(EXTRA_NOTIFICATION_ID, notifId)
                    }
                    val retryPending = PendingIntent.getService(
                        this,
                        notifId * 10 + 3,
                        retryIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    builder.addAction(
                        android.R.drawable.ic_popup_sync,
                        "Thử đồng bộ Drive",
                        retryPending
                    )
                }

                runCatching { notificationManager.notify(notifId, builder.build()) }
            }
            is ShareImportOutcome.Failure -> {
                val notification = NotificationCompat.Builder(this, CHANNEL_RESULT_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("Không thể lưu liên kết chia sẻ")
                    .setContentText(outcome.message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(outcome.message))
                    .setAutoCancel(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .build()
                runCatching { notificationManager.notify(notifId, notification) }
            }
        }
    }

    private fun postDriveRetryNotification(feedback: DriveSyncFeedback) {
        val text = when (feedback) {
            DriveSyncFeedback.Synced -> "Đã đồng bộ dữ liệu lên Google Drive thành công."
            DriveSyncFeedback.NotSignedIn -> "Bạn chưa đăng nhập Google Drive trong Cài đặt."
            DriveSyncFeedback.NeedsReAuth -> "Vui lòng mở Cài đặt → Sao lưu lên Drive để cấp lại quyền."
            DriveSyncFeedback.SkippedDisabled -> "Tự động đồng bộ Drive đang tắt."
            is DriveSyncFeedback.Failed -> "Đồng bộ Google Drive thất bại: ${feedback.reason}"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_RESULT_ID)
            .setSmallIcon(
                if (feedback is DriveSyncFeedback.Synced) {
                    android.R.drawable.stat_sys_download_done
                } else {
                    android.R.drawable.stat_notify_error
                }
            )
            .setColor(BRAND_GREEN)
            .setContentTitle("Google Drive")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching { notificationManager.notify(NOTIFICATION_ID_RESULT_BASE + 99, notif) }
    }

    private fun buildProgressNotification(message: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(BRAND_GREEN)
            .setContentTitle("Play It • Lưu nhanh")
            .setContentText(message)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Lưu liên kết chia sẻ",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Xử lý ngầm liên kết YouTube & TikTok từ menu Chia sẻ"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val resultChannel = NotificationChannel(
                CHANNEL_RESULT_ID,
                "Kết quả lưu & đồng bộ Drive",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Thông báo kết quả thêm bài hát vào playlist và đồng bộ Google Drive"
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(progressChannel)
            notificationManager.createNotificationChannel(resultChannel)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID_PROGRESS,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID_PROGRESS, notification)
            }
        }
    }

    private val notificationManager: NotificationManager
        get() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_PROGRESS_ID = "playit_share_progress_channel"
        const val CHANNEL_RESULT_ID = "playit_share_result_channel"
        const val NOTIFICATION_ID_PROGRESS = 2201
        const val NOTIFICATION_ID_RESULT_BASE = 2210
        private const val BRAND_GREEN = 0xFF1DB954.toInt()

        const val ACTION_IMPORT_SHARED = "com.halo.player.share.ACTION_IMPORT_SHARED"
        const val ACTION_DOWNLOAD_SHARED_TRACK = "com.halo.player.share.ACTION_DOWNLOAD_SHARED_TRACK"
        const val ACTION_PLAY_SHARED_TRACK = "com.halo.player.share.ACTION_PLAY_SHARED_TRACK"
        const val ACTION_RETRY_DRIVE_SYNC = "com.halo.player.share.ACTION_RETRY_DRIVE_SYNC"

        const val EXTRA_SHARED_TEXT = "extra_shared_text"
        const val EXTRA_TARGET_PLAYLIST_ID = "extra_target_playlist_id"
        const val EXTRA_AUTO_SYNC_DRIVE = "extra_auto_sync_drive"
        const val EXTRA_AUTO_DOWNLOAD = "extra_auto_download"
        const val EXTRA_TRACK_ID = "extra_track_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun enqueueShare(
            context: Context,
            sharedText: String,
            targetPlaylistId: Long? = null,
            autoSyncDrive: Boolean? = null,
            autoDownload: Boolean? = null
        ) {
            val intent = Intent(context, ShareImportService::class.java).apply {
                action = ACTION_IMPORT_SHARED
                putExtra(EXTRA_SHARED_TEXT, sharedText)
                if (targetPlaylistId != null && targetPlaylistId > 0L) {
                    putExtra(EXTRA_TARGET_PLAYLIST_ID, targetPlaylistId)
                }
                if (autoSyncDrive != null) {
                    putExtra(EXTRA_AUTO_SYNC_DRIVE, autoSyncDrive)
                }
                if (autoDownload != null) {
                    putExtra(EXTRA_AUTO_DOWNLOAD, autoDownload)
                }
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }
}
