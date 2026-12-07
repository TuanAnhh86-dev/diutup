package com.halo.player.download

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Persistent foreground service (`foregroundServiceType="dataSync"`, `stopWithTask="false"`)
 * keeping active downloads running when the user leaves the app to Home, while cleanly
 * pausing into `PAUSED` (preserving `.part` + `.dlmeta` for later Range Resume) on swipe task kill.
 */
@AndroidEntryPoint
class OfflineDownloadForegroundService : Service() {

    @Inject
    lateinit var offlineDownloadManager: OfflineDownloadManager

    @Inject
    lateinit var notificationHelper: DownloadNotificationHelper

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressObserverJob: Job? = null
    private var lastNotifyAtMs = 0L

    override fun onCreate() {
        super.onCreate()
        ensureForegroundImmediate()
        observeDownloadProgress()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForegroundImmediate()

        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                serviceScope.launch {
                    val pausedCount = offlineDownloadManager.pauseAllActiveDownloads()
                    if (pausedCount > 0) {
                        notificationHelper.showPausedByTaskRemovedNotification(pausedCount)
                    }
                    stopForegroundAndSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_CANCEL_ALL -> {
                serviceScope.launch {
                    offlineDownloadManager.clearActiveQueueKeepingCompleted()
                    stopForegroundAndSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!offlineDownloadManager.hasActiveOrQueuedDownloads()) {
                    serviceScope.launch {
                        // Brief grace check in case queue loop is mid-enqueue
                        delay(300L)
                        if (!offlineDownloadManager.hasActiveOrQueuedDownloads()) {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Never delete .part temp files when swiped from Recents: flush and move to PAUSED for Resume.
        val pausedCount = runCatching {
            runBlocking {
                withTimeoutOrNull(900L) {
                    offlineDownloadManager.pauseAllActiveDownloads()
                } ?: 0
            }
        }.getOrDefault(0)

        if (pausedCount > 0) {
            notificationHelper.showPausedByTaskRemovedNotification(pausedCount)
        }
        stopForegroundAndSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        progressObserverJob?.cancel()
        serviceScope.cancel()
        notificationHelper.cancelProgressNotification()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observeDownloadProgress() {
        progressObserverJob?.cancel()
        progressObserverJob = serviceScope.launch {
            offlineDownloadManager.foregroundState.collectLatest { state ->
                if (!state.isRunning) {
                    stopForegroundAndSelf()
                    return@collectLatest
                }
                val now = System.currentTimeMillis()
                val elapsed = now - lastNotifyAtMs
                if (elapsed < 450L) {
                    delay(450L - elapsed)
                }
                lastNotifyAtMs = System.currentTimeMillis()
                val notification = buildStateNotification(state)
                runCatching { startForegroundCompat(notification) }
            }
        }
    }

    private fun ensureForegroundImmediate() {
        val initialState = if (::offlineDownloadManager.isInitialized) {
            offlineDownloadManager.foregroundState.value
        } else {
            DownloadForegroundState()
        }
        runCatching { startForegroundCompat(buildStateNotification(initialState)) }
    }

    private fun buildStateNotification(state: DownloadForegroundState): Notification {
        return notificationHelper.buildProgressNotification(
            activeTitle = state.activeTitle,
            overallPercent = state.overallPercent,
            activeCount = state.activeCount,
            queuedCount = state.queuedCount,
            downloadedBytes = state.activeDownloadedBytes,
            totalBytes = state.activeTotalBytes
        )
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                DownloadNotificationHelper.NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(DownloadNotificationHelper.NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun stopForegroundAndSelf() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        notificationHelper.cancelProgressNotification()
        stopSelf()
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "com.halo.player.download.ACTION_START_OR_UPDATE"
        const val ACTION_PAUSE_ALL = "com.halo.player.download.ACTION_PAUSE_ALL"
        const val ACTION_CANCEL_ALL = "com.halo.player.download.ACTION_CANCEL_ALL"
        const val ACTION_STOP_SERVICE = "com.halo.player.download.ACTION_STOP_SERVICE"
    }
}
