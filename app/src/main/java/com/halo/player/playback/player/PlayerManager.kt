package com.halo.player.playback.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.playback.queue.QueueManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ServiceScoped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(UnstableApi::class)
@ServiceScoped
class PlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    val queueManager: QueueManager,
    dataSourceFactory: DataSource.Factory,
    audioAttributes: AudioAttributes,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val preferences: HaloPreferences
) {
    val exoPlayer: ExoPlayer

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var resolveJob: Job? = null
    private var progressTrackingJob: Job? = null
    private var hasRetriedHttp403 = false

    init {
        exoPlayer = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        coroutineScope.launch {
            preferences.pauseOnHeadphoneDisconnectFlow.collect { enabled ->
                exoPlayer.setHandleAudioBecomingNoisy(enabled)
            }
        }

        coroutineScope.launch {
            val defaultSpeed = preferences.defaultPlaybackSpeedFlow.first().coerceIn(0.25f, 2.0f)
            if (defaultSpeed != 1.0f) {
                exoPlayer.playbackParameters = PlaybackParameters(defaultSpeed)
                _playbackState.update { it.copy(playbackSpeed = defaultSpeed) }
            }
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val isBuffering = state == Player.STATE_BUFFERING
                val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: _playbackState.value.currentTrack?.durationMs ?: 0L

                _playbackState.update { current ->
                    current.copy(
                        isBuffering = isBuffering,
                        durationMs = duration,
                        errorMessage = if (state == Player.STATE_READY) null else current.errorMessage
                    )
                }

                if (state == Player.STATE_READY) {
                    hasRetriedHttp403 = false
                    startProgressTracking()
                } else if (state == Player.STATE_ENDED) {
                    stopProgressTracking()
                    if (exoPlayer.repeatMode == Player.REPEAT_MODE_OFF && !exoPlayer.hasNextMediaItem()) {
                        _playbackState.update { it.copy(isPlaying = false, isBuffering = false, currentPositionMs = 0L) }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { current ->
                    current.copy(isPlaying = isPlaying)
                }
                if (isPlaying) {
                    startProgressTracking()
                } else {
                    stopProgressTracking()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                hasRetriedHttp403 = false
                val currentIdx = exoPlayer.currentMediaItemIndex
                if (currentIdx in queueManager.getQueue().indices) {
                    queueManager.setCurrentIndex(currentIdx)
                }
                val activeTrack = queueManager.getCurrentTrack() ?: TrackMediaMapper.fromMediaItem(mediaItem)
                val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: activeTrack?.durationMs ?: 0L

                _playbackState.update { current ->
                    current.copy(
                        currentTrack = activeTrack,
                        queue = queueManager.getQueue(),
                        queueIndex = currentIdx,
                        durationMs = duration,
                        currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        errorMessage = null
                    )
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                queueManager.setShuffleEnabled(shuffleModeEnabled)
                _playbackState.update { it.copy(isShuffle = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                val mappedMode = when (repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                }
                queueManager.setRepeatMode(mappedMode)
                _playbackState.update { it.copy(repeatMode = mappedMode) }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                _playbackState.update { it.copy(playbackSpeed = playbackParameters.speed) }
            }

            override fun onPlayerError(error: PlaybackException) {
                val activeTrack = _playbackState.value.currentTrack
                if (activeTrack != null && isYouTubeTrack(activeTrack) && isHttp403Error(error) && !hasRetriedHttp403) {
                    hasRetriedHttp403 = true
                    refreshExpiredYouTubeStream(activeTrack)
                    return
                }

                _playbackState.update { current ->
                    current.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Lỗi phát nhạc"
                    )
                }
                stopProgressTracking()
            }
        })
    }

    fun playTrack(track: Track, startPositionMs: Long = 0L) {
        resolveJob?.cancel()
        queueManager.setQueue(listOf(track), 0)

        if (isYouTubeTrack(track)) {
            _playbackState.update { current ->
                current.copy(
                    currentTrack = track,
                    isPlaying = false,
                    isBuffering = true,
                    errorMessage = null,
                    currentPositionMs = startPositionMs,
                    durationMs = track.durationMs,
                    queue = queueManager.getQueue(),
                    queueIndex = 0,
                    isShuffle = queueManager.isShuffle,
                    repeatMode = queueManager.repeatMode
                )
            }

            resolveJob = coroutineScope.launch {
                try {
                    val resolved = youTubeStreamExtractor.resolveStream(track.mediaUri)
                    val enrichedTrack = resolved.track.copy(isFavorite = track.isFavorite)
                    val fullQueue = listOf(enrichedTrack) + resolved.relatedTracks
                    queueManager.setQueue(fullQueue, 0)

                    loadQueueIntoExoPlayer(fullQueue, startIndex = 0, startPositionMs = startPositionMs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _playbackState.update { current ->
                        current.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = e.localizedMessage ?: "Không thể trích xuất luồng YouTube"
                        )
                    }
                }
            }
        } else {
            loadQueueIntoExoPlayer(listOf(track), startIndex = 0, startPositionMs = startPositionMs)
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        resolveJob?.cancel()
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        queueManager.setQueue(tracks, safeIndex)

        val targetTrack = tracks[safeIndex]
        if (isYouTubeTrack(targetTrack)) {
            _playbackState.update { current ->
                current.copy(
                    currentTrack = targetTrack,
                    isPlaying = false,
                    isBuffering = true,
                    errorMessage = null,
                    currentPositionMs = 0L,
                    durationMs = targetTrack.durationMs,
                    queue = tracks,
                    queueIndex = safeIndex,
                    isShuffle = queueManager.isShuffle,
                    repeatMode = queueManager.repeatMode
                )
            }

            resolveJob = coroutineScope.launch {
                try {
                    val resolved = youTubeStreamExtractor.resolveStream(targetTrack.mediaUri)
                    val updatedList = tracks.toMutableList()
                    updatedList[safeIndex] = resolved.track.copy(isFavorite = targetTrack.isFavorite)
                    queueManager.setQueue(updatedList, safeIndex)
                    loadQueueIntoExoPlayer(updatedList, startIndex = safeIndex, startPositionMs = 0L)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _playbackState.update { current ->
                        current.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = e.localizedMessage ?: "Không thể phát hàng đợi YouTube"
                        )
                    }
                }
            }
        } else {
            loadQueueIntoExoPlayer(tracks, startIndex = safeIndex, startPositionMs = 0L)
        }
    }

    fun playCurrentQueue() {
        val queue = queueManager.getQueue()
        if (queue.isEmpty()) return
        val index = queueManager.getCurrentIndex().coerceIn(0, queue.lastIndex)
        playQueue(queue, index)
    }

    private fun loadQueueIntoExoPlayer(tracks: List<Track>, startIndex: Int, startPositionMs: Long) {
        val mediaItems = tracks.map { TrackMediaMapper.toMediaItem(it) }
        val activeTrack = tracks[startIndex]

        exoPlayer.setMediaItems(mediaItems, startIndex, startPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.play()

        _playbackState.update { current ->
            current.copy(
                currentTrack = activeTrack,
                isPlaying = true,
                isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
                errorMessage = null,
                currentPositionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = activeTrack.durationMs,
                queue = tracks,
                queueIndex = startIndex,
                isShuffle = exoPlayer.shuffleModeEnabled,
                repeatMode = when (exoPlayer.repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                }
            )
        }
        startProgressTracking()
    }

    private fun refreshExpiredYouTubeStream(track: Track) {
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val currentIdx = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)

        _playbackState.update { current ->
            current.copy(isBuffering = true, errorMessage = null)
        }

        resolveJob?.cancel()
        resolveJob = coroutineScope.launch {
            try {
                youTubeStreamExtractor.invalidateCache(track.mediaUri)
                youTubeStreamExtractor.resolveStream(track.mediaUri, forceRefresh = true)
                exoPlayer.seekTo(currentIdx, resumePos)
                exoPlayer.prepare()
                exoPlayer.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _playbackState.update { current ->
                    current.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = e.localizedMessage ?: "Luồng phát YouTube đã hết hạn (403)"
                    )
                }
            }
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun resume() {
        if (exoPlayer.playbackState == Player.STATE_IDLE && _playbackState.value.currentTrack != null) {
            exoPlayer.prepare()
        }
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun playNext() {
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
            exoPlayer.play()
        } else {
            pause()
            seekTo(0L)
        }
    }

    fun playPrevious() {
        exoPlayer.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, duration)
        exoPlayer.seekTo(target)
        _playbackState.update { it.copy(currentPositionMs = target) }
    }

    fun seekForward(intervalMs: Long = 10000L) {
        seekTo(exoPlayer.currentPosition + intervalMs)
    }

    fun seekBackward(intervalMs: Long = 10000L) {
        seekTo(exoPlayer.currentPosition - intervalMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 2.0f)
        exoPlayer.playbackParameters = PlaybackParameters(safeSpeed)
        _playbackState.update { it.copy(playbackSpeed = safeSpeed) }
    }

    fun toggleShuffle() {
        val nextShuffle = !exoPlayer.shuffleModeEnabled
        exoPlayer.shuffleModeEnabled = nextShuffle
        queueManager.setShuffleEnabled(nextShuffle)
        _playbackState.update { it.copy(isShuffle = nextShuffle) }
    }

    fun toggleRepeatMode() {
        val nextExoRepeat = when (exoPlayer.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        exoPlayer.repeatMode = nextExoRepeat
        val nextDomainMode = when (nextExoRepeat) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        queueManager.setRepeatMode(nextDomainMode)
        _playbackState.update { it.copy(repeatMode = nextDomainMode) }
    }

    fun setVolume(volume: Float) {
        exoPlayer.volume = volume.coerceIn(0f, 1f)
    }

    fun stop() {
        resolveJob?.cancel()
        stopProgressTracking()
        exoPlayer.stop()
        _playbackState.update { it.copy(isPlaying = false, isBuffering = false, currentPositionMs = 0L) }
    }

    fun release() {
        resolveJob?.cancel()
        stopProgressTracking()
        coroutineScope.cancel()
        exoPlayer.release()
    }

    private fun startProgressTracking() {
        stopProgressTracking()
        progressTrackingJob = coroutineScope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                        ?: _playbackState.value.currentTrack?.durationMs ?: 0L
                    _playbackState.update { current ->
                        current.copy(
                            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                            durationMs = dur
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressTracking() {
        progressTrackingJob?.cancel()
        progressTrackingJob = null
    }

    private fun isYouTubeTrack(track: Track): Boolean {
        return track.sourceType == AudioSourceType.YOUTUBE || YouTubeUrlParser.isYouTubeUrl(track.mediaUri)
    }

    private fun isHttp403Error(error: PlaybackException): Boolean {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException && cause.responseCode == 403) {
                return true
            }
            cause = cause.cause
        }
        return false
    }
}
