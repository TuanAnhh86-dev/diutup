package com.halo.player.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionResult
import com.halo.player.HaloApplication
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.companion.youtube.YouTubeBackgroundEngine
import com.halo.player.companion.youtube.YouTubeHeadlessPlayer
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import com.halo.player.playback.player.PlayerManager
import com.halo.player.playback.queue.QueueManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HaloPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    lateinit var playerManager: PlayerManager
        private set

    var youTubeHeadlessPlayer: YouTubeHeadlessPlayer? = null
        private set

    var isYouTubeModeActive = false

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var lastArtworkUri: String? = null
    private var cachedLargeIcon: Bitmap? = null
    private var isForegroundService = false

    companion object {
        const val CHANNEL_ID = "playit_playback_channel"
        const val NOTIFICATION_ID = 2002
        const val ACTION_START_YOUTUBE_BACKGROUND = "com.halo.player.ACTION_START_YOUTUBE_BACKGROUND"

        @Volatile
        var instance: HaloPlaybackService? = null
            private set
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        instance = this

        val queueManager = QueueManager()
        playerManager = PlayerManager(this, queueManager)
        youTubeHeadlessPlayer = YouTubeHeadlessPlayer(this) {
            updateYouTubeNotification()
        }

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val forwardingPlayer = object : ForwardingPlayer(playerManager.exoPlayer) {
            override fun play() {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.resume()
                } else {
                    super.play()
                }
            }

            override fun pause() {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.pause()
                } else {
                    super.pause()
                }
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (isYouTubeModeActive) {
                    if (playWhenReady) {
                        YouTubeBackgroundEngine.resume()
                    } else {
                        YouTubeBackgroundEngine.pause()
                    }
                } else {
                    super.setPlayWhenReady(playWhenReady)
                }
            }

            override fun seekToNext() {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.playNext()
                } else {
                    super.seekToNext()
                }
            }

            override fun seekToNextMediaItem() {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.playNext()
                } else {
                    super.seekToNextMediaItem()
                }
            }

            override fun seekToPrevious() {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.playPrevious()
                } else {
                    super.seekToPrevious()
                }
            }

            override fun seekToPreviousMediaItem() {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.playPrevious()
                } else {
                    super.seekToPreviousMediaItem()
                }
            }

            override fun seekTo(positionMs: Long) {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.seekTo(positionMs)
                } else {
                    super.seekTo(positionMs)
                }
            }

            override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
                if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.seekTo(positionMs)
                } else {
                    super.seekTo(mediaItemIndex, positionMs)
                }
            }

            override fun isPlaying(): Boolean {
                return if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.isBackgroundPlaying.value
                } else {
                    super.isPlaying()
                }
            }

            override fun getCurrentPosition(): Long {
                return if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.currentTimeSeconds.value * 1000L
                } else {
                    super.getCurrentPosition()
                }
            }

            override fun getDuration(): Long {
                return if (isYouTubeModeActive) {
                    val sec = YouTubeBackgroundEngine.durationSeconds.value
                    if (sec > 0) sec * 1000L else androidx.media3.common.C.TIME_UNSET
                } else {
                    super.getDuration()
                }
            }

            override fun isCurrentMediaItemSeekable(): Boolean {
                return if (isYouTubeModeActive) true else super.isCurrentMediaItemSeekable()
            }

            override fun isCurrentMediaItemDynamic(): Boolean {
                return if (isYouTubeModeActive) false else super.isCurrentMediaItemDynamic()
            }

            override fun getPlaybackState(): Int {
                return if (isYouTubeModeActive) {
                    Player.STATE_READY
                } else {
                    super.getPlaybackState()
                }
            }

            override fun getPlayWhenReady(): Boolean {
                return if (isYouTubeModeActive) {
                    YouTubeBackgroundEngine.isBackgroundPlaying.value
                } else {
                    super.getPlayWhenReady()
                }
            }

            override fun isCommandAvailable(command: Int): Boolean {
                if (isYouTubeModeActive) {
                    return when (command) {
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_PREVIOUS,
                        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                        Player.COMMAND_PREPARE,
                        Player.COMMAND_STOP,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_GET_TIMELINE,
                        Player.COMMAND_GET_METADATA -> true
                        else -> super.isCommandAvailable(command)
                    }
                }
                return super.isCommandAvailable(command)
            }

            override fun getAvailableCommands(): Player.Commands {
                if (isYouTubeModeActive) {
                    return Player.Commands.Builder()
                        .add(Player.COMMAND_PLAY_PAUSE)
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
                        .add(Player.COMMAND_PREPARE)
                        .add(Player.COMMAND_STOP)
                        .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                        .add(Player.COMMAND_GET_TIMELINE)
                        .add(Player.COMMAND_GET_METADATA)
                        .build()
                }
                return super.getAvailableCommands()
            }
        }

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val connectionResult = super.onConnect(session, controller)
                val playerCommands = connectionResult.availablePlayerCommands.buildUpon()
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
                    .add(Player.COMMAND_PREPARE)
                    .add(Player.COMMAND_STOP)
                    .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_GET_TIMELINE)
                    .add(Player.COMMAND_GET_METADATA)
                    .build()
                return MediaSession.ConnectionResult.accept(
                    connectionResult.availableSessionCommands,
                    playerCommands
                )
            }

            override fun onPlayerCommandRequest(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                playerCommand: Int
            ): Int {
                if (isYouTubeModeActive) {
                    when (playerCommand) {
                        Player.COMMAND_PLAY_PAUSE -> {
                            YouTubeBackgroundEngine.togglePlayPause(this@HaloPlaybackService)
                            return SessionResult.RESULT_SUCCESS
                        }
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                            YouTubeBackgroundEngine.playNext()
                            return SessionResult.RESULT_SUCCESS
                        }
                        Player.COMMAND_SEEK_TO_PREVIOUS,
                        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                            YouTubeBackgroundEngine.playPrevious()
                            return SessionResult.RESULT_SUCCESS
                        }
                    }
                }
                return super.onPlayerCommandRequest(session, controller, playerCommand)
            }
        }

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .build()

        createNotificationChannel()
        observePlaybackState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_YOUTUBE_BACKGROUND -> {
                val videoId = intent.getStringExtra("EXTRA_VIDEO_ID")
                val title = intent.getStringExtra("EXTRA_TITLE") ?: "YouTube Audio"
                val artist = intent.getStringExtra("EXTRA_ARTIST") ?: "YouTube"
                val artworkUri = intent.getStringExtra("EXTRA_ARTWORK_URI")
                val startSeconds = intent.getIntExtra("EXTRA_START_SECONDS", 0)

                isYouTubeModeActive = true
                if (playerManager.exoPlayer.isPlaying) {
                    playerManager.pause()
                }

                // Yêu cầu AudioFocus cho media playback
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                @Suppress("DEPRECATION")
                audioManager?.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)

                if (!videoId.isNullOrBlank()) {
                    youTubeHeadlessPlayer?.playVideo(videoId, startSeconds)
                } else {
                    val resolvedId = YouTubeBackgroundEngine.currentVideoId.value
                    if (!resolvedId.isNullOrBlank()) {
                        youTubeHeadlessPlayer?.playVideo(resolvedId, startSeconds)
                    } else if (title != "YouTube Audio") {
                        // Service đang chạy Foreground an toàn -> resolve ID trên Coroutine IO và phát ngay!
                        serviceScope.launch(Dispatchers.IO) {
                            val exactId = YouTubeBackgroundEngine.resolveExactVideoId(title)
                            if (!exactId.isNullOrBlank()) {
                                YouTubeBackgroundEngine.updateMetadata(title = title, artist = artist, videoId = exactId)
                                kotlinx.coroutines.withContext(Dispatchers.Main) {
                                    youTubeHeadlessPlayer?.playVideo(exactId, startSeconds)
                                    updateYouTubeNotification()
                                }
                            }
                        }
                    } else {
                        youTubeHeadlessPlayer?.play()
                    }
                }
                updateYouTubeNotification()
            }
            PlayItNotificationHelper.ACTION_PLAY_PAUSE -> {
                val isYt = isYouTubeModeActive || (!YouTubeBackgroundEngine.currentTitle.value.isNullOrBlank() && YouTubeBackgroundEngine.currentTitle.value != "Sẵn sàng đồng hành")
                if (isYt) {
                    isYouTubeModeActive = true
                    val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    @Suppress("DEPRECATION")
                    audioManager?.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)

                    YouTubeBackgroundEngine.togglePlayPause(this)
                } else {
                    playerManager.togglePlayPause()
                }
            }
            PlayItNotificationHelper.ACTION_PREVIOUS -> {
                val isYt = isYouTubeModeActive || (!YouTubeBackgroundEngine.currentTitle.value.isNullOrBlank() && YouTubeBackgroundEngine.currentTitle.value != "Sẵn sàng đồng hành")
                if (isYt) {
                    isYouTubeModeActive = true
                    YouTubeBackgroundEngine.playPrevious()
                } else {
                    playerManager.playPrevious()
                }
            }
            PlayItNotificationHelper.ACTION_NEXT -> {
                val isYt = isYouTubeModeActive || (!YouTubeBackgroundEngine.currentTitle.value.isNullOrBlank() && YouTubeBackgroundEngine.currentTitle.value != "Sẵn sàng đồng hành")
                if (isYt) {
                    isYouTubeModeActive = true
                    YouTubeBackgroundEngine.playNext()
                } else {
                    playerManager.playNext()
                }
            }
            PlayItNotificationHelper.ACTION_FAVORITE -> {
                val track = playerManager.playbackState.value.currentTrack
                if (track != null) {
                    serviceScope.launch {
                        HaloApplication.instance.audioRepository.toggleFavorite(track.id, !track.isFavorite)
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    fun notifyProgressChanged(posMs: Long, durMs: Long) {
        // ForwardingPlayer tự động đồng bộ thời gian và thanh tiến trình cho SystemUI
    }

    fun updateYouTubeNotification() {
        val session = mediaSession ?: return
        val title = YouTubeBackgroundEngine.currentTitle.value ?: "YouTube Audio"
        val artist = YouTubeBackgroundEngine.currentArtist.value ?: "YouTube"
        val artworkUri = YouTubeBackgroundEngine.currentArtworkUri.value
        val isPlaying = YouTubeBackgroundEngine.isBackgroundPlaying.value
        val durSec = YouTubeBackgroundEngine.durationSeconds.value

        val virtualTrack = Track(
            id = YouTubeBackgroundEngine.currentVideoId.value ?: "yt_bg",
            title = title,
            artist = artist,
            album = "YouTube Background",
            durationMs = if (durSec > 0) durSec * 1000L else 0L,
            mediaUri = "https://youtube.com",
            artworkUri = artworkUri,
            sourceType = AudioSourceType.YOUTUBE
        )

        serviceScope.launch {
            if (artworkUri != lastArtworkUri) {
                lastArtworkUri = artworkUri
                cachedLargeIcon = PlayItNotificationHelper.loadArtworkBitmap(
                    this@HaloPlaybackService,
                    artworkUri
                )
            }

            val notification = PlayItNotificationHelper.buildMediaNotification(
                context = this@HaloPlaybackService,
                mediaSession = session,
                track = virtualTrack,
                isPlaying = isPlaying,
                largeIcon = cachedLargeIcon
            )

            if (!isForegroundService) {
                safeStartForeground(notification)
                isForegroundService = true
            } else {
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun observePlaybackState() {
        serviceScope.launch {
            playerManager.playbackState.collectLatest { state ->
                val track = state.currentTrack
                val session = mediaSession ?: return@collectLatest

                // Khi local player phát nhạc thì tắt YouTube mode
                if (state.isPlaying) {
                    isYouTubeModeActive = false
                    youTubeHeadlessPlayer?.pause()
                }

                if (isYouTubeModeActive) return@collectLatest
                if (track == null) return@collectLatest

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
                    isForegroundService = true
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
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                e.printStackTrace()
            } else {
                e.printStackTrace()
            }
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
        if (isYouTubeModeActive && (YouTubeBackgroundEngine.isBackgroundPlaying.value || isForegroundService)) {
            // Đang phát nền YouTube -> Giữ nguyên Foreground Service liên tục không ngắt nhạc!
            return
        }
        try {
            if (::playerManager.isInitialized) {
                playerManager.stop()
            }
            youTubeHeadlessPlayer?.stop()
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
        youTubeHeadlessPlayer?.release()
        youTubeHeadlessPlayer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        if (::playerManager.isInitialized) {
            playerManager.release()
        }
        instance = null
        super.onDestroy()
    }
}
