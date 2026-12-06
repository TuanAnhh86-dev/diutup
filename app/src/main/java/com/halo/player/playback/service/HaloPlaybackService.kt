package com.halo.player.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class HaloPlaybackService : MediaSessionService() {

    @Inject
    lateinit var playerManager: PlayerManager

    @Inject
    lateinit var audioRepository: AudioRepository

    @Inject
    lateinit var coilBitmapLoader: CoilBitmapLoader

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    companion object {
        const val CHANNEL_ID = "playit_playback_channel"
        const val NOTIFICATION_ID = 2002

        const val CMD_PLAY_TRACK = "com.halo.player.CMD_PLAY_TRACK"
        const val CMD_PLAY_CURRENT_QUEUE = "com.halo.player.CMD_PLAY_CURRENT_QUEUE"
        const val CMD_SET_VOLUME = "com.halo.player.CMD_SET_VOLUME"
        const val CMD_TOGGLE_FAVORITE = "com.halo.player.CMD_TOGGLE_FAVORITE"
        const val CMD_TOGGLE_SHUFFLE = "com.halo.player.CMD_TOGGLE_SHUFFLE"
        const val CMD_DISMISS_PLAYER = "com.halo.player.CMD_DISMISS_PLAYER"
        const val CMD_MOVE_QUEUE_ITEM = "com.halo.player.CMD_MOVE_QUEUE_ITEM"
        const val CMD_REMOVE_QUEUE_ITEM = "com.halo.player.CMD_REMOVE_QUEUE_ITEM"

        const val EXTRA_START_POS_MS = "extra_start_pos_ms"
        const val EXTRA_VOLUME = "extra_volume"
        const val EXTRA_IS_RESOLVING = "extra_is_resolving"
        const val EXTRA_ERROR_MESSAGE = "extra_error_message"
        const val EXTRA_MOVED_TRACK_ID = "extra_moved_track_id"
        const val EXTRA_ORDERED_TRACK_IDS = "extra_ordered_track_ids"
        const val EXTRA_REMOVE_TRACK_ID = "extra_remove_track_id"
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val provider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(NOTIFICATION_ID)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.channel_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_music_note)
            }
        setMediaNotificationProvider(provider)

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
                    .add(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_DISMISS_PLAYER, Bundle.EMPTY))
                    .add(SessionCommand(CMD_MOVE_QUEUE_ITEM, Bundle.EMPTY))
                    .add(SessionCommand(CMD_REMOVE_QUEUE_ITEM, Bundle.EMPTY))
                    .build()

                val pbState = playerManager.playbackState.value
                val isFav = pbState.currentTrack?.isFavorite ?: false
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setCustomLayout(buildCustomLayout(isFav, pbState.isShuffle))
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
                    CMD_TOGGLE_FAVORITE -> {
                        val track = playerManager.playbackState.value.currentTrack
                        if (track != null) {
                            val nextFavorite = !track.isFavorite
                            playerManager.updateTrackFavorite(track.id, nextFavorite)
                            session.setCustomLayout(
                                buildCustomLayout(nextFavorite, playerManager.playbackState.value.isShuffle)
                            )
                            serviceScope.launch {
                                audioRepository.upsertTrack(track)
                                audioRepository.toggleFavorite(track.id, nextFavorite)
                            }
                        }
                    }
                    CMD_TOGGLE_SHUFFLE -> {
                        playerManager.toggleShuffle()
                        val pbState = playerManager.playbackState.value
                        val isFav = pbState.currentTrack?.isFavorite ?: false
                        session.setCustomLayout(buildCustomLayout(isFav, pbState.isShuffle))
                    }
                    CMD_DISMISS_PLAYER -> {
                        playerManager.stop()
                        session.setCustomLayout(buildCustomLayout(false, false))
                        runCatching {
                            ServiceCompat.stopForeground(
                                this@HaloPlaybackService,
                                ServiceCompat.STOP_FOREGROUND_REMOVE
                            )
                            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            nm.cancel(NOTIFICATION_ID)
                        }
                    }
                    CMD_MOVE_QUEUE_ITEM -> {
                        val movedId = args.getString(EXTRA_MOVED_TRACK_ID)
                        val orderedIds = args.getStringArrayList(EXTRA_ORDERED_TRACK_IDS)
                        if (!movedId.isNullOrBlank() && !orderedIds.isNullOrEmpty()) {
                            playerManager.moveTrackInQueue(movedId, orderedIds)
                        }
                    }
                    CMD_REMOVE_QUEUE_ITEM -> {
                        val removeId = args.getString(EXTRA_REMOVE_TRACK_ID)
                        if (!removeId.isNullOrBlank()) {
                            playerManager.removeTrackFromQueue(removeId)
                        }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, playerManager.exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(coilBitmapLoader)
            .setCustomLayout(buildCustomLayout(false, false))
            .setCallback(sessionCallback)
            .build()

        observePlaybackState()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private fun buildCustomLayout(isFavorite: Boolean, isShuffle: Boolean): List<CommandButton> {
        val iconConstant = if (isFavorite) {
            CommandButton.ICON_HEART_FILLED
        } else {
            CommandButton.ICON_HEART_UNFILLED
        }
        val iconRes = if (isFavorite) {
            R.drawable.ic_favorite
        } else {
            R.drawable.ic_favorite_border
        }
        val displayName = if (isFavorite) "Bỏ yêu thích" else "Yêu thích"

        val favoriteButton = CommandButton.Builder(iconConstant)
            .setSessionCommand(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
            .setCustomIconResId(iconRes)
            .setDisplayName(displayName)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY)
            .build()

        val shuffleIconRes = if (isShuffle) R.drawable.ic_shuffle else R.drawable.ic_shuffle_off
        val shuffleButton = CommandButton.Builder(
            if (isShuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setSessionCommand(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .setCustomIconResId(shuffleIconRes)
            .setDisplayName("Ngẫu nhiên")
            .setSlots(CommandButton.SLOT_BACK_SECONDARY)
            .build()

        return listOf(favoriteButton, shuffleButton)
    }

    private fun observePlaybackState() {
        serviceScope.launch {
            playerManager.playbackState
                .map { Pair(it.isBuffering, it.errorMessage) }
                .distinctUntilChanged()
                .collectLatest { (isBuffering, errorMessage) ->
                    val extras = Bundle().apply {
                        putBoolean(EXTRA_IS_RESOLVING, isBuffering)
                        if (errorMessage != null) {
                            putString(EXTRA_ERROR_MESSAGE, errorMessage)
                        }
                    }
                    mediaSession?.setSessionExtras(extras)
                }
        }

        serviceScope.launch {
            val favoriteIdsFlow = audioRepository.getFavoriteTracks()
                .map { tracks -> tracks.map { it.id }.toSet() }
                .distinctUntilChanged()

            val currentTrackIdFlow = playerManager.playbackState
                .map { it.currentTrack?.id }
                .distinctUntilChanged()

            val shuffleFlow = playerManager.playbackState
                .map { it.isShuffle }
                .distinctUntilChanged()

            combine(favoriteIdsFlow, currentTrackIdFlow, shuffleFlow) { favoriteIds, currentTrackId, isShuffle ->
                playerManager.syncFavoriteIds(favoriteIds)
                val isFav = currentTrackId != null && currentTrackId in favoriteIds
                isFav to isShuffle
            }
                .distinctUntilChanged()
                .collectLatest { (isFavorite, isShuffle) ->
                    mediaSession?.setCustomLayout(buildCustomLayout(isFavorite, isShuffle))
                }
        }

        serviceScope.launch {
            audioRepository.getDownloadedTracks()
                .map { tracks -> tracks.associateBy { it.id } }
                .distinctUntilChanged()
                .collectLatest { downloadedById ->
                    playerManager.syncDownloadedTracks(downloadedById)
                }
        }

        serviceScope.launch {
            playerManager.playbackState
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .collectLatest { trackId ->
                    if (trackId != null) {
                        audioRepository.observeTrackById(trackId).collect { dbTrack ->
                            if (dbTrack != null) {
                                playerManager.syncTrackState(dbTrack)
                            }
                        }
                    }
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

    override fun onDestroy() {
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
