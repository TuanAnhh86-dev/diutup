package com.halo.player.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.overlay.PlayItFloatingBubbleService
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class HaloPlaybackService : MediaSessionService() {

    @Inject
    lateinit var playerManager: PlayerManager

    @Inject
    lateinit var audioRepository: AudioRepository

    @Inject
    lateinit var coilBitmapLoader: CoilBitmapLoader

    @Inject
    lateinit var preferences: HaloPreferences

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var cachedNotifArtKey: String? = null
    private var cachedNotifArtBitmap: Bitmap? = null
    private var pendingNotifArtKey: String? = null

    companion object {
        const val CHANNEL_ID = "playit_playback_channel"
        const val NOTIFICATION_ID = 2002

        const val CMD_PLAY_TRACK = "com.halo.player.CMD_PLAY_TRACK"
        const val CMD_PLAY_CURRENT_QUEUE = "com.halo.player.CMD_PLAY_CURRENT_QUEUE"
        const val CMD_SET_VOLUME = "com.halo.player.CMD_SET_VOLUME"
        const val CMD_TOGGLE_FAVORITE = "com.halo.player.CMD_TOGGLE_FAVORITE"
        const val CMD_TOGGLE_SHUFFLE = "com.halo.player.CMD_TOGGLE_SHUFFLE"
        const val CMD_DISMISS_PLAYER = "com.halo.player.CMD_DISMISS_PLAYER"
        const val ACTION_STOP_AND_CLOSE = "com.halo.player.ACTION_STOP_AND_CLOSE"
        const val ACTION_NOTIF_PREV = "com.halo.player.ACTION_NOTIF_PREV"
        const val ACTION_NOTIF_PLAY_PAUSE = "com.halo.player.ACTION_NOTIF_PLAY_PAUSE"
        const val ACTION_NOTIF_NEXT = "com.halo.player.ACTION_NOTIF_NEXT"
        const val ACTION_NOTIF_SHUFFLE = "com.halo.player.ACTION_NOTIF_SHUFFLE"
        const val CMD_MOVE_QUEUE_ITEM = "com.halo.player.CMD_MOVE_QUEUE_ITEM"
        const val CMD_REMOVE_QUEUE_ITEM = "com.halo.player.CMD_REMOVE_QUEUE_ITEM"

        const val EXTRA_START_POS_MS = "extra_start_pos_ms"
        const val EXTRA_VOLUME = "extra_volume"
        const val EXTRA_IS_RESOLVING = "extra_is_resolving"
        const val EXTRA_ERROR_MESSAGE = "extra_error_message"
        const val EXTRA_SESSION_STOPPED = "extra_session_stopped"
        const val EXTRA_MOVED_TRACK_ID = "extra_moved_track_id"
        const val EXTRA_ORDERED_TRACK_IDS = "extra_ordered_track_ids"
        const val EXTRA_REMOVE_TRACK_ID = "extra_remove_track_id"

        fun buildSessionActivityIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
            }
        }

        fun buildSessionActivityPendingIntent(context: Context): PendingIntent {
            return PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                buildSessionActivityIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal data class CustomLayoutActionSpec(
            val action: String,
            val displayName: String,
            val iconResId: Int,
            val iconConstant: Int,
            val slot: Int
        )

        internal fun buildCustomLayoutSpecs(isShuffle: Boolean): List<CustomLayoutActionSpec> {
            return listOf(
                CustomLayoutActionSpec(
                    action = CMD_TOGGLE_SHUFFLE,
                    displayName = "Ngẫu nhiên",
                    iconResId = if (isShuffle) R.drawable.ic_shuffle else R.drawable.ic_shuffle_off,
                    iconConstant = if (isShuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF,
                    slot = CommandButton.SLOT_BACK_SECONDARY
                ),
                CustomLayoutActionSpec(
                    action = ACTION_STOP_AND_CLOSE,
                    displayName = "Tắt phát",
                    iconResId = R.drawable.ic_close,
                    iconConstant = CommandButton.ICON_UNDEFINED,
                    slot = CommandButton.SLOT_FORWARD_SECONDARY
                )
            )
        }

        internal fun buildCustomLayoutButtons(isShuffle: Boolean): List<CommandButton> {
            return buildCustomLayoutSpecs(isShuffle).map { spec ->
                CommandButton.Builder(spec.iconConstant)
                    .setSessionCommand(SessionCommand(spec.action, Bundle.EMPTY))
                    .setCustomIconResId(spec.iconResId)
                    .setDisplayName(spec.displayName)
                    .setSlots(spec.slot)
                    .build()
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val sessionActivityPendingIntent = buildSessionActivityPendingIntent(this)

        val customNotificationProvider = object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val track = if (::playerManager.isInitialized) playerManager.playbackState.value.currentTrack else null
                val artUri = track?.artworkUri ?: mediaSession.player.mediaMetadata.artworkUri?.toString()
                if (!artUri.isNullOrBlank() && artUri != cachedNotifArtKey && artUri != pendingNotifArtKey) {
                    pendingNotifArtKey = artUri
                    serviceScope.launch {
                        val loaded = loadScaledNotificationArtwork(artUri)
                        if (pendingNotifArtKey == artUri) {
                            pendingNotifArtKey = null
                        }
                        if (loaded != null) {
                            cachedNotifArtKey = artUri
                            cachedNotifArtBitmap = loaded
                            onNotificationChangedCallback.onNotificationChanged(
                                buildCustomMediaNotification(mediaSession, sessionActivityPendingIntent)
                            )
                        }
                    }
                }
                return buildCustomMediaNotification(mediaSession, sessionActivityPendingIntent)
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: Bundle
            ): Boolean {
                if (action == ACTION_STOP_AND_CLOSE || action == CMD_DISMISS_PLAYER) {
                    stopAndClosePlaybackService()
                    return true
                }
                if (action == CMD_TOGGLE_SHUFFLE) {
                    if (::playerManager.isInitialized) {
                        playerManager.toggleShuffle()
                        session.setCustomLayout(buildCustomLayoutButtons(playerManager.playbackState.value.isShuffle))
                    }
                    return true
                }
                return false
            }
        }
        setMediaNotificationProvider(customNotificationProvider)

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
                    .add(SessionCommand(ACTION_STOP_AND_CLOSE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_MOVE_QUEUE_ITEM, Bundle.EMPTY))
                    .add(SessionCommand(CMD_REMOVE_QUEUE_ITEM, Bundle.EMPTY))
                    .build()

                val pbState = playerManager.playbackState.value
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setCustomLayout(buildCustomLayoutButtons(pbState.isShuffle))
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
                            serviceScope.launch {
                                audioRepository.upsertTrack(track)
                                audioRepository.toggleFavorite(track.id, nextFavorite)
                            }
                        }
                    }
                    CMD_TOGGLE_SHUFFLE -> {
                        playerManager.toggleShuffle()
                        val pbState = playerManager.playbackState.value
                        session.setCustomLayout(buildCustomLayoutButtons(pbState.isShuffle))
                    }
                    CMD_DISMISS_PLAYER, ACTION_STOP_AND_CLOSE -> {
                        stopAndClosePlaybackService()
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
            .setCustomLayout(buildCustomLayoutButtons(false))
            .setCallback(sessionCallback)
            .build()

        observePlaybackState()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_AND_CLOSE -> {
                stopAndClosePlaybackService()
                return START_NOT_STICKY
            }
            ACTION_NOTIF_PREV -> {
                if (::playerManager.isInitialized) {
                    playerManager.exoPlayer.seekToPrevious()
                }
            }
            ACTION_NOTIF_PLAY_PAUSE -> {
                if (::playerManager.isInitialized) {
                    val exo = playerManager.exoPlayer
                    if (exo.isPlaying) {
                        exo.pause()
                    } else {
                        if (exo.playbackState == Player.STATE_IDLE) {
                            exo.prepare()
                        }
                        exo.play()
                    }
                }
            }
            ACTION_NOTIF_NEXT -> {
                if (::playerManager.isInitialized) {
                    val exo = playerManager.exoPlayer
                    if (exo.hasNextMediaItem()) {
                        exo.seekToNextMediaItem()
                        exo.play()
                    } else {
                        exo.pause()
                        exo.seekTo(0L)
                    }
                }
            }
            ACTION_NOTIF_SHUFFLE -> {
                if (::playerManager.isInitialized) {
                    playerManager.toggleShuffle()
                    val isShuffle = playerManager.playbackState.value.isShuffle
                    mediaSession?.setCustomLayout(buildCustomLayoutButtons(isShuffle))
                }
            }
        }
        super.onStartCommand(intent, flags, startId)
        mediaSession?.setSessionActivity(buildSessionActivityPendingIntent(this))
        return START_STICKY
    }

    private fun stopAndClosePlaybackService() {
        PlayItFloatingBubbleService.stop(this)
        mediaSession?.setSessionExtras(Bundle().apply {
            putBoolean(EXTRA_SESSION_STOPPED, true)
        })
        if (::playerManager.isInitialized) {
            playerManager.stop()
        }
        mediaSession?.setCustomLayout(buildCustomLayoutButtons(false))
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
        }
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopAndClosePlaybackService()
        super.onTaskRemoved(rootIntent)
    }

    private fun buildServiceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, HaloPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun populateNotificationRemoteViews(
        views: RemoteViews,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isShuffle: Boolean,
        artworkBitmap: Bitmap?,
        includeShuffle: Boolean
    ) {
        views.setTextViewText(R.id.notif_title, title)
        views.setTextViewText(R.id.notif_artist, artist)
        if (artworkBitmap != null) {
            views.setImageViewBitmap(R.id.notif_artwork, artworkBitmap)
        } else {
            views.setImageViewResource(R.id.notif_artwork, R.drawable.ic_notif_art_default)
        }

        views.setImageViewResource(
            R.id.notif_play_pause,
            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )
        views.setOnClickPendingIntent(
            R.id.notif_prev,
            buildServiceActionPendingIntent(ACTION_NOTIF_PREV, 2101)
        )
        views.setOnClickPendingIntent(
            R.id.notif_play_pause,
            buildServiceActionPendingIntent(ACTION_NOTIF_PLAY_PAUSE, 2102)
        )
        views.setOnClickPendingIntent(
            R.id.notif_next,
            buildServiceActionPendingIntent(ACTION_NOTIF_NEXT, 2103)
        )
        views.setOnClickPendingIntent(
            R.id.notif_close,
            buildServiceActionPendingIntent(ACTION_STOP_AND_CLOSE, 2105)
        )

        if (includeShuffle) {
            views.setImageViewResource(
                R.id.notif_shuffle,
                if (isShuffle) R.drawable.ic_shuffle else R.drawable.ic_shuffle_off
            )
            val shuffleTint = ContextCompat.getColor(
                this,
                if (isShuffle) R.color.notif_icon_primary else R.color.notif_icon_muted
            )
            views.setInt(R.id.notif_shuffle, "setColorFilter", shuffleTint)
            views.setOnClickPendingIntent(
                R.id.notif_shuffle,
                buildServiceActionPendingIntent(ACTION_NOTIF_SHUFFLE, 2104)
            )
        }
    }

    private fun buildCustomMediaNotification(
        session: MediaSession,
        sessionActivityPendingIntent: PendingIntent
    ): MediaNotification {
        val player = session.player
        val pbState = if (::playerManager.isInitialized) playerManager.playbackState.value else null
        val track = pbState?.currentTrack
        val metadata = player.mediaMetadata

        val title = track?.title
            ?: metadata.title?.toString()?.takeIf { it.isNotBlank() }
            ?: "Play It"
        val artist = track?.artist
            ?: metadata.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: "Đang phát nhạc"
        val artUri = track?.artworkUri ?: metadata.artworkUri?.toString()
        val isPlaying = player.isPlaying || (pbState?.isPlaying == true)
        val isShuffle = player.shuffleModeEnabled || (pbState?.isShuffle == true)
        val artBitmap = if (!artUri.isNullOrBlank() && artUri == cachedNotifArtKey) {
            cachedNotifArtBitmap
        } else {
            null
        }

        val collapsedViews = RemoteViews(packageName, R.layout.notification_playback_collapsed).also {
            populateNotificationRemoteViews(
                views = it,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                isShuffle = isShuffle,
                artworkBitmap = artBitmap,
                includeShuffle = false
            )
        }
        val expandedViews = RemoteViews(packageName, R.layout.notification_playback_expanded).also {
            populateNotificationRemoteViews(
                views = it,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                isShuffle = isShuffle,
                artworkBitmap = artBitmap,
                includeShuffle = true
            )
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(sessionActivityPendingIntent)
            .setOngoing(isPlaying || player.playWhenReady)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .build()

        return MediaNotification(NOTIFICATION_ID, notification)
    }

    private suspend fun loadScaledNotificationArtwork(uriString: String): Bitmap? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val raw = coilBitmapLoader.loadBitmap(Uri.parse(uriString)).get()
                toRoundedNotificationBitmap(raw, targetPx = 144, cornerRadiusPx = 22f)
            }.getOrNull()
        }
    }

    private fun toRoundedNotificationBitmap(
        source: Bitmap,
        targetPx: Int,
        cornerRadiusPx: Float
    ): Bitmap {
        val scaled = Bitmap.createScaledBitmap(source, targetPx, targetPx, true)
        val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val rect = RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat())
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint)
        return output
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

            combine(favoriteIdsFlow, currentTrackIdFlow, shuffleFlow) { favoriteIds, _, isShuffle ->
                playerManager.syncFavoriteIds(favoriteIds)
                isShuffle
            }
                .distinctUntilChanged()
                .collectLatest { isShuffle ->
                    mediaSession?.setCustomLayout(buildCustomLayoutButtons(isShuffle))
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
        serviceScope.launch {
            playerManager.playbackState
                .map { it.isPlaying || it.isBuffering }
                .distinctUntilChanged()
                .collectLatest { active ->
                    if (active && Settings.canDrawOverlays(this@HaloPlaybackService)) {
                        val enabled = runCatching {
                            preferences.floatingBubbleEnabledFlow.first()
                        }.getOrDefault(false)
                        if (enabled) {
                            PlayItFloatingBubbleService.start(this@HaloPlaybackService)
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
        cachedNotifArtBitmap = null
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
