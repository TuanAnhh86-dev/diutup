package com.halo.player.playback.controller

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.halo.player.core.database.dao.PlaybackStateDao
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.PlaybackRepository
import kotlinx.coroutines.withContext
import com.halo.player.playback.player.TrackMediaMapper
import com.halo.player.playback.queue.QueueManager
import com.halo.player.playback.service.HaloPlaybackService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val queueManager: QueueManager,
    private val playbackStateDao: PlaybackStateDao,
    private val audioRepository: AudioRepository
) : PlaybackRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressPollingJob: Job? = null

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val pendingActions = ArrayDeque<(MediaController) -> Unit>()

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mediaController?.let { syncFromController(it) }
            if (isPlaying) {
                startProgressPolling()
            } else {
                stopProgressPolling()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            mediaController?.let { syncFromController(it) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _playbackState.update { current ->
                current.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Lỗi phát nhạc"
                )
            }
            stopProgressPolling()
        }
    }

    init {
        preloadSavedState()
        connectToSession()
    }

    private fun preloadSavedState() {
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { playbackStateDao.getSavedState() } ?: return@launch
                val trackId = saved.lastTrackId ?: return@launch
                val track = withContext(Dispatchers.IO) { audioRepository.getTrackById(trackId) } ?: return@launch
                if (_playbackState.value.currentTrack != null) return@launch

                val mappedRepeat = runCatching { RepeatMode.valueOf(saved.repeatMode) }
                    .getOrDefault(RepeatMode.OFF)
                val speed = saved.lastSpeed.coerceIn(0.25f, 2.0f)

                queueManager.setQueue(listOf(track), 0)
                _playbackState.update { current ->
                    current.copy(
                        currentTrack = track,
                        isPlaying = false,
                        isBuffering = false,
                        currentPositionMs = saved.lastPositionMs.coerceAtLeast(0L),
                        durationMs = track.durationMs,
                        playbackSpeed = speed,
                        isShuffle = saved.isShuffle,
                        repeatMode = mappedRepeat,
                        queue = listOf(track),
                        queueIndex = 0
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun ensureServiceStarted() {
        try {
            val intent = Intent(context, HaloPlaybackService::class.java)
            context.startService(intent)
        } catch (_: Exception) {
            // MediaController binding also manages service connection cleanly
        }
    }

    private fun connectToSession() {
        if (controllerFuture != null) return

        val sessionToken = SessionToken(
            context,
            ComponentName(context, HaloPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                    if (extras.getBoolean(HaloPlaybackService.EXTRA_SESSION_STOPPED, false)) {
                        queueManager.clearQueue()
                        stopProgressPolling()
                        _playbackState.update { current ->
                            PlaybackState(
                                playbackSpeed = current.playbackSpeed,
                                isShuffle = current.isShuffle,
                                repeatMode = current.repeatMode
                            )
                        }
                        return
                    }
                    val resolving = extras.getBoolean(HaloPlaybackService.EXTRA_IS_RESOLVING, false)
                    val err = extras.getString(HaloPlaybackService.EXTRA_ERROR_MESSAGE)
                    _playbackState.update { current ->
                        current.copy(
                            isBuffering = resolving || controller.playbackState == Player.STATE_BUFFERING,
                            errorMessage = err
                        )
                    }
                }

                override fun onDisconnected(controller: MediaController) {
                    if (mediaController === controller) {
                        mediaController?.removeListener(playerListener)
                        mediaController = null
                        controllerFuture = null
                        stopProgressPolling()
                        scope.launch {
                            val hasSavedTrack = withContext(Dispatchers.IO) {
                                runCatching { playbackStateDao.getSavedState()?.lastTrackId != null }.getOrDefault(true)
                            }
                            if (!hasSavedTrack) {
                                queueManager.clearQueue()
                                _playbackState.update { current ->
                                    PlaybackState(
                                        playbackSpeed = current.playbackSpeed,
                                        isShuffle = current.isShuffle,
                                        repeatMode = current.repeatMode
                                    )
                                }
                            } else {
                                _playbackState.update { current ->
                                    if (current.isPlaying) current.copy(isPlaying = false, isBuffering = false) else current
                                }
                            }
                        }
                    }
                }
            })
            .buildAsync()
        controllerFuture = future

        future.addListener({
            try {
                val controller = future.get()
                mediaController?.removeListener(playerListener)
                mediaController = controller
                controller.addListener(playerListener)

                syncFromController(controller)
                if (controller.isPlaying) {
                    startProgressPolling()
                }

                while (pendingActions.isNotEmpty()) {
                    val action = pendingActions.removeFirst()
                    action(controller)
                }
            } catch (_: Exception) {
                controllerFuture = null
                mediaController = null
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(
        startServiceIfNeeded: Boolean = false,
        action: (MediaController) -> Unit
    ) {
        scope.launch {
            if (startServiceIfNeeded) {
                ensureServiceStarted()
            }
            val controller = mediaController
            if (controller != null && controller.isConnected) {
                action(controller)
            } else {
                pendingActions.addLast(action)
                if (controller != null && !controller.isConnected) {
                    controllerFuture?.let { MediaController.releaseFuture(it) }
                    controllerFuture = null
                    mediaController = null
                }
                connectToSession()
            }
        }
    }

    private fun syncFromController(controller: MediaController) {
        val currentIdx = controller.currentMediaItemIndex
        val controllerTrack = TrackMediaMapper.fromMediaItem(controller.currentMediaItem)
        val hasControllerItems = controller.mediaItemCount > 0
        val currentTrack = controllerTrack
            ?: queueManager.getQueue().getOrNull(currentIdx)
            ?: _playbackState.value.currentTrack

        val controllerQueue = if (hasControllerItems) {
            List(controller.mediaItemCount) { idx ->
                TrackMediaMapper.fromMediaItem(controller.getMediaItemAt(idx))
            }.filterNotNull()
        } else {
            queueManager.getQueue()
        }

        val safeQueueIdx = if (controllerQueue.isNotEmpty()) {
            currentIdx.coerceIn(0, controllerQueue.lastIndex)
        } else {
            -1
        }
        if (hasControllerItems && controllerQueue.isNotEmpty()) {
            queueManager.setQueue(controllerQueue, safeQueueIdx)
        }

        val duration = controller.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: currentTrack?.durationMs ?: 0L

        val mappedRepeat = when (controller.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        queueManager.setShuffleEnabled(controller.shuffleModeEnabled)
        queueManager.setRepeatMode(mappedRepeat)

        val isWaitingOnlineResolve = requiresStreamResolution(currentTrack) &&
            controller.playbackState == Player.STATE_IDLE &&
            _playbackState.value.isBuffering

        val position = if (hasControllerItems) {
            controller.currentPosition.coerceAtLeast(0L)
        } else {
            _playbackState.value.currentPositionMs.coerceAtLeast(0L)
        }

        _playbackState.update { current ->
            current.copy(
                currentTrack = currentTrack,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING || isWaitingOnlineResolve,
                currentPositionMs = position,
                durationMs = duration,
                playbackSpeed = controller.playbackParameters.speed,
                isShuffle = controller.shuffleModeEnabled,
                repeatMode = mappedRepeat,
                queue = controllerQueue,
                queueIndex = safeQueueIdx,
                errorMessage = if (controller.playbackState == Player.STATE_READY) null else current.errorMessage
            )
        }
    }

    override fun resyncSessionState() {
        val controller = mediaController
        if (controller != null && controller.isConnected) {
            syncFromController(controller)
            if (controller.isPlaying) {
                startProgressPolling()
            }
        } else {
            if (controller != null) {
                controllerFuture?.let { MediaController.releaseFuture(it) }
                controllerFuture = null
                mediaController = null
            }
            connectToSession()
        }
    }

    private fun startProgressPolling() {
        if (progressPollingJob?.isActive == true) return
        progressPollingJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isConnected && controller.isPlaying) {
                    val dur = controller.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                        ?: _playbackState.value.currentTrack?.durationMs ?: 0L
                    _playbackState.update { current ->
                        current.copy(
                            currentPositionMs = controller.currentPosition.coerceAtLeast(0L),
                            durationMs = dur
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressPollingJob?.cancel()
        progressPollingJob = null
    }

    override fun play(track: Track) {
        _playbackState.update { current ->
            current.copy(
                currentTrack = track,
                isPlaying = false,
                isBuffering = requiresStreamResolution(track),
                currentPositionMs = 0L,
                durationMs = track.durationMs,
                errorMessage = null
            )
        }
        withController(startServiceIfNeeded = true) { controller ->
            val args = TrackMediaMapper.toBundle(track).apply {
                putLong(HaloPlaybackService.EXTRA_START_POS_MS, 0L)
            }
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.CMD_PLAY_TRACK, Bundle.EMPTY),
                args
            )
        }
    }

    override fun movePlaylistTrackInQueue(
        movedTrackId: String,
        orderedPlaylistTrackIds: List<String>
    ) {
        val controller = mediaController
        if (controller != null && controller.isConnected) {
            val args = Bundle().apply {
                putString(HaloPlaybackService.EXTRA_MOVED_TRACK_ID, movedTrackId)
                putStringArrayList(
                    HaloPlaybackService.EXTRA_ORDERED_TRACK_IDS,
                    ArrayList(orderedPlaylistTrackIds)
                )
            }
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.CMD_MOVE_QUEUE_ITEM, Bundle.EMPTY),
                args
            )
        }
    }

    override fun removeTrackFromQueue(trackId: String) {
        val controller = mediaController
        if (controller != null && controller.isConnected) {
            val args = Bundle().apply {
                putString(HaloPlaybackService.EXTRA_REMOVE_TRACK_ID, trackId)
            }
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.CMD_REMOVE_QUEUE_ITEM, Bundle.EMPTY),
                args
            )
        }
    }

    override fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        queueManager.setQueue(tracks, safeIndex)

        val target = tracks[safeIndex]
        _playbackState.update { current ->
            current.copy(
                currentTrack = target,
                isPlaying = false,
                isBuffering = requiresStreamResolution(target),
                currentPositionMs = 0L,
                durationMs = target.durationMs,
                queue = tracks,
                queueIndex = safeIndex,
                errorMessage = null
            )
        }

        withController(startServiceIfNeeded = true) { controller ->
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.CMD_PLAY_CURRENT_QUEUE, Bundle.EMPTY),
                Bundle.EMPTY
            )
        }
    }

    override fun togglePlayPause() {
        withController(startServiceIfNeeded = true) { controller ->
            if (controller.isPlaying) {
                controller.pause()
            } else if (_playbackState.value.errorMessage != null && _playbackState.value.currentTrack != null) {
                retryCurrentTrack()
            } else if (controller.mediaItemCount == 0 && _playbackState.value.currentTrack != null) {
                val track = _playbackState.value.currentTrack!!
                val resumePos = _playbackState.value.currentPositionMs.coerceAtLeast(0L)
                _playbackState.update { current ->
                    current.copy(
                        isBuffering = requiresStreamResolution(track),
                        errorMessage = null
                    )
                }
                val args = TrackMediaMapper.toBundle(track).apply {
                    putLong(HaloPlaybackService.EXTRA_START_POS_MS, resumePos)
                }
                controller.sendCustomCommand(
                    SessionCommand(HaloPlaybackService.CMD_PLAY_TRACK, Bundle.EMPTY),
                    args
                )
            } else {
                if (controller.playbackState == Player.STATE_IDLE) {
                    controller.prepare()
                }
                controller.play()
            }
        }
    }

    override fun pause() {
        withController(startServiceIfNeeded = false) { controller ->
            controller.pause()
        }
    }

    override fun playNext() {
        withController(startServiceIfNeeded = false) { controller ->
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
                controller.play()
            } else {
                controller.pause()
                controller.seekTo(0L)
            }
        }
    }

    override fun playPrevious() {
        withController(startServiceIfNeeded = false) { controller ->
            controller.seekToPrevious()
        }
    }

    override fun seekTo(positionMs: Long) {
        withController(startServiceIfNeeded = false) { controller ->
            val dur = controller.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
            val target = positionMs.coerceIn(0L, dur)
            controller.seekTo(target)
            _playbackState.update { it.copy(currentPositionMs = target) }
        }
    }

    override fun seekForward(intervalMs: Long) {
        withController(startServiceIfNeeded = false) { controller ->
            val dur = controller.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
            val target = (controller.currentPosition + intervalMs).coerceIn(0L, dur)
            controller.seekTo(target)
        }
    }

    override fun seekBackward(intervalMs: Long) {
        withController(startServiceIfNeeded = false) { controller ->
            val target = (controller.currentPosition - intervalMs).coerceAtLeast(0L)
            controller.seekTo(target)
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 2.0f)
        withController(startServiceIfNeeded = false) { controller ->
            controller.setPlaybackSpeed(safeSpeed)
        }
    }

    override fun setVolume(volume: Float) {
        val safeVolume = volume.coerceIn(0f, 1f)
        withController(startServiceIfNeeded = false) { controller ->
            val args = Bundle().apply {
                putFloat(HaloPlaybackService.EXTRA_VOLUME, safeVolume)
            }
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.CMD_SET_VOLUME, Bundle.EMPTY),
                args
            )
        }
    }

    override fun toggleShuffle() {
        withController(startServiceIfNeeded = false) { controller ->
            controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        }
    }

    override fun toggleRepeatMode() {
        withController(startServiceIfNeeded = false) { controller ->
            val nextMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            controller.repeatMode = nextMode
        }
    }

    override fun retryCurrentTrack() {
        val track = _playbackState.value.currentTrack ?: return
        val resumePos = _playbackState.value.currentPositionMs.coerceAtLeast(0L)
        _playbackState.update { current ->
            current.copy(
                isBuffering = requiresStreamResolution(track),
                errorMessage = null
            )
        }
        withController(startServiceIfNeeded = true) { controller ->
            val args = TrackMediaMapper.toBundle(track).apply {
                putLong(HaloPlaybackService.EXTRA_START_POS_MS, resumePos)
            }
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.CMD_PLAY_TRACK, Bundle.EMPTY),
                args
            )
        }
    }

    override fun stop() {
        pendingActions.clear()
        queueManager.clearQueue()
        stopProgressPolling()
        _playbackState.update { current ->
            PlaybackState(
                playbackSpeed = current.playbackSpeed,
                isShuffle = current.isShuffle,
                repeatMode = current.repeatMode
            )
        }
        val controller = mediaController
        if (controller != null && controller.isConnected) {
            controller.stop()
            controller.clearMediaItems()
            controller.sendCustomCommand(
                SessionCommand(HaloPlaybackService.ACTION_STOP_AND_CLOSE, Bundle.EMPTY),
                Bundle.EMPTY
            )
        } else {
            runCatching {
                context.stopService(Intent(context, HaloPlaybackService::class.java))
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                nm?.cancel(HaloPlaybackService.NOTIFICATION_ID)
            }
        }
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val state = _playbackState.value
                playbackStateDao.saveState(
                    com.halo.player.core.database.entity.PlaybackStateEntity(
                        id = 1,
                        lastTrackId = null,
                        lastPositionMs = 0L,
                        lastSpeed = state.playbackSpeed,
                        repeatMode = state.repeatMode.name,
                        isShuffle = state.isShuffle,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun requiresStreamResolution(track: Track?): Boolean {
        if (track == null || TrackMediaMapper.hasValidOfflineFile(track)) return false
        return track.sourceType == AudioSourceType.YOUTUBE || track.sourceType == AudioSourceType.TIKTOK
    }

    fun release() {
        stopProgressPolling()
        scope.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
