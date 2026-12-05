package com.halo.player.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.playback.player.PlayerManager
import com.halo.player.playback.player.TrackMediaMapper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class HaloPlaybackService : MediaSessionService() {

    @Inject
    lateinit var playerManager: PlayerManager

    @Inject
    lateinit var audioRepository: AudioRepository

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var lastArtworkUri: String? = null
    private var cachedLargeIcon: Bitmap? = null
    private var isForegroundService = false

    companion object {
        const val CHANNEL_ID = "playit_playback_channel"
        const val NOTIFICATION_ID = 2002

        const val CMD_PLAY_TRACK = "com.halo.player.CMD_PLAY_TRACK"
        const val CMD_PLAY_CURRENT_QUEUE = "com.halo.player.CMD_PLAY_CURRENT_QUEUE"
        const val CMD_SET_VOLUME = "com.halo.player.CMD_SET_VOLUME"
        const val EXTRA_START_POS_MS = "extra_start_pos_ms"
        const val EXTRA_VOLUME = "extra_volume"
        const val EXTRA_IS_RESOLVING = "extra_is_resolving"
        const val EXTRA_ERROR_MESSAGE = "extra_error_message"
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(SessionCommand(CMD_PLAY_TRACK, Bundle.EMPTY))
                    .add(SessionCommand(CMD_PLAY_CURRENT_QUEUE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_VOLUME, Bundle.EMPTY))
                    .build()

                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_PLAY_TRACK -> {
                        val track = TrackMediaMapper.fromBundle(args)
                        val startPos = args.getLong(EXTRA_START_POS_MS, 0L)
                        if (track != null) {
                            playerManager.playTrack(track, startPos)
                        }
                    }
                    CMD_PLAY_CURRENT_QUEUE -> {
                        playerManager.playCurrentQueue()
                    }
                    CMD_SET_VOLUME -> {
                        val volume = args.getFloat(EXTRA_VOLUME, 1.0f)
                        playerManager.setVolume(volume)
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, playerManager.exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .build()

        createNotificationChannel()
        observePlaybackState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForegroundStartedIfNeeded()

        when (intent?.action) {
            PlayItNotificationHelper.ACTION_PLAY_PAUSE -> playerManager.togglePlayPause()
            PlayItNotificationHelper.ACTION_PREVIOUS -> playerManager.playPrevious()
            PlayItNotificationHelper.ACTION_NEXT -> playerManager.playNext()
            PlayItNotificationHelper.ACTION_FAVORITE -> {
                val track = playerManager.playbackState.value.currentTrack
                if (track != null) {
                    serviceScope.launch {
                        audioRepository.toggleFavorite(track.id, !track.isFavorite)
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // Notification lifecycle and custom MediaStyle styling are managed in observePlaybackState()
    }

    private fun ensureForegroundStartedIfNeeded() {
        val session = mediaSession ?: return
        if (!isForegroundService) {
            val state = playerManager.playbackState.value
            val notification = PlayItNotificationHelper.buildMediaNotification(
                context = this,
                mediaSession = session,
                track = state.currentTrack,
                isPlaying = state.isPlaying,
                largeIcon = cachedLargeIcon
            )
            safeStartForeground(notification)
        }
    }

    private fun observePlaybackState() {
        serviceScope.launch {
            playerManager.playbackState
                .distinctUntilChangedBy { state ->
                    Pair(state.isBuffering, state.errorMessage)
                }
                .collectLatest { state ->
                    val extras = Bundle().apply {
                        putBoolean(EXTRA_IS_RESOLVING, state.isBuffering)
                        if (state.errorMessage != null) {
                            putString(EXTRA_ERROR_MESSAGE, state.errorMessage)
                        }
                    }
                    mediaSession?.setSessionExtras(extras)
                }
        }

        serviceScope.launch {
            playerManager.playbackState
                .distinctUntilChangedBy { state ->
                    Triple(
                        state.currentTrack?.id,
                        state.currentTrack?.title to state.currentTrack?.artworkUri,
                        state.isPlaying to state.isBuffering
                    )
                }
                .collectLatest { state ->
                    val track = state.currentTrack ?: return@collectLatest
                    val session = mediaSession ?: return@collectLatest

                    if (track.artworkUri != lastArtworkUri) {
                        lastArtworkUri = track.artworkUri
                        cachedLargeIcon = PlayItNotificationHelper.loadArtworkBitmap(
                            this@HaloPlaybackService,
                            track.artworkUri
                        )
                    }

                    val notification = PlayItNotificationHelper.buildMediaNotification(
                        context = this@HaloPlaybackService,
                        mediaSession = session,
                        track = track,
                        isPlaying = state.isPlaying,
                        largeIcon = cachedLargeIcon
                    )

                    if (!isForegroundService) {
                        safeStartForeground(notification)
                    } else {
                        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, notification)
                    }
                }
        }
    }

    private fun safeStartForeground(notification: android.app.Notification) {
        try {
            val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundServiceType)
            isForegroundService = true
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = getString(R.string.channel_name)
            val descriptionText = getString(R.string.channel_desc)
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (::playerManager.isInitialized && playerManager.playbackState.value.isPlaying) {
            // Keep foreground service running smoothly while audio is playing
            return
        }
        try {
            if (::playerManager.isInitialized) {
                playerManager.stop()
            }
            isForegroundService = false
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        stopSelf()
    }

    override fun onDestroy() {
        isForegroundService = false
        serviceScope.cancel()
        mediaSession?.run {
            release()
            mediaSession = null
        }
        if (::playerManager.isInitialized) {
            playerManager.release()
        }
        super.onDestroy()
    }
}
