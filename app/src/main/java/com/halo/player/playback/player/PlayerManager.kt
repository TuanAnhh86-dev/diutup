package com.halo.player.playback.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.playback.queue.QueueManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerManager(
    private val context: Context,
    val queueManager: QueueManager
) {
    val exoPlayer: ExoPlayer

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val coroutineScope = CoroutineScope(Dispatchers.Main + Job())
    private var progressTrackingJob: Job? = null

    private val audioFocusHelper = AudioFocusHelper(
        context = context,
        onPausePlayback = { pause() },
        onResumePlayback = { resume() },
        onSetVolume = { volume -> exoPlayer.volume = volume }
    )

    init {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        exoPlayer = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val isBuffering = state == Player.STATE_BUFFERING
                _playbackState.update { current ->
                    current.copy(
                        isBuffering = isBuffering,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L),
                        errorMessage = null
                    )
                }

                if (state == Player.STATE_READY) {
                    startProgressTracking()
                } else if (state == Player.STATE_ENDED) {
                    stopProgressTracking()
                    handleTrackEnded()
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

            override fun onPlayerError(error: PlaybackException) {
                _playbackState.update { current ->
                    current.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Playback error"
                    )
                }
                stopProgressTracking()
            }
        })
    }

    companion object {
        fun isDirectStreamUrl(uri: String): Boolean {
            if (uri.isBlank()) return false
            val lower = uri.lowercase()
            // Strictly disallow web/watch URLs
            if (lower.contains("youtube.com/watch") ||
                lower.contains("youtu.be/") ||
                lower.contains("youtube.com/shorts/") ||
                lower.contains("youtube.com/embed/") ||
                lower.contains("m.youtube.com/watch")
            ) {
                return false
            }
            if (lower.contains("googlevideo.com") ||
                lower.contains(".m3u8")
            ) return true
            return com.halo.player.integration.direct.DirectUrlValidator.isValidAudioUrl(uri)
        }
    }

    fun playTrack(track: Track, startPositionMs: Long = 0L) {
        if (!audioFocusHelper.requestAudioFocus()) return

        // Nếu là URL web YouTube thì không tải trực tiếp vào ExoPlayer
        if ((track.mediaUri.contains("youtube.com") || track.mediaUri.contains("youtu.be")) && !track.mediaUri.contains("googlevideo.com")) {
            _playbackState.update { current ->
                current.copy(
                    currentTrack = track,
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Phát YouTube qua ứng dụng chính thức hoặc Media Session Companion"
                )
            }
            return
        }

        playDirectTrack(track, startPositionMs)
    }

    fun playDirectTrack(track: Track, startPositionMs: Long = 0L) {
        // Guard: watch URLs or non-direct stream URLs must NEVER reach ExoPlayer
        if (!isDirectStreamUrl(track.mediaUri) && (track.mediaUri.contains("youtube.com") || track.mediaUri.contains("youtu.be"))) {
            _playbackState.update { current ->
                current.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "URL không hợp lệ: Không thể nạp trang web vào trình phát"
                )
            }
            return
        }

        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUri?.let { Uri.parse(it) })
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(track.mediaUri)
            .setMediaMetadata(mediaMetadata)
            .build()

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        if (startPositionMs > 0L) {
            exoPlayer.seekTo(startPositionMs)
        }
        exoPlayer.play()

        _playbackState.update { current ->
            current.copy(
                currentTrack = track,
                isPlaying = true,
                isBuffering = false,
                errorMessage = null,
                currentPositionMs = startPositionMs,
                queue = queueManager.getQueue(),
                queueIndex = queueManager.getCurrentIndex(),
                isShuffle = queueManager.isShuffle,
                repeatMode = queueManager.repeatMode
            )
        }
        startProgressTracking()
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        queueManager.setQueue(tracks, startIndex)
        queueManager.getCurrentTrack()?.let { track ->
            playTrack(track)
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
        if (audioFocusHelper.requestAudioFocus()) {
            exoPlayer.play()
        }
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun playNext() {
        val nextIndex = queueManager.getNextTrackIndex()
        if (nextIndex != null) {
            queueManager.setCurrentIndex(nextIndex)
            queueManager.getCurrentTrack()?.let { track ->
                playTrack(track)
            }
        } else {
            pause()
            seekTo(0L)
        }
    }

    fun playPrevious() {
        // Nếu đã phát quá 3 giây, nút previous sẽ tua lại đầu bài
        if (exoPlayer.currentPosition > 3000L) {
            seekTo(0L)
            return
        }

        val prevIndex = queueManager.getPreviousTrackIndex()
        if (prevIndex != null) {
            queueManager.setCurrentIndex(prevIndex)
            queueManager.getCurrentTrack()?.let { track ->
                playTrack(track)
            }
        } else {
            seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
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
        val isShuffle = queueManager.toggleShuffle()
        _playbackState.update { it.copy(isShuffle = isShuffle) }
    }

    fun toggleRepeatMode() {
        val mode = queueManager.toggleRepeatMode()
        _playbackState.update { it.copy(repeatMode = mode) }
    }

    fun setVolume(volume: Float) {
        exoPlayer.volume = volume.coerceIn(0f, 1f)
    }

    fun stop() {
        stopProgressTracking()
        exoPlayer.stop()
        audioFocusHelper.abandonAudioFocus()
        _playbackState.update { it.copy(isPlaying = false, currentPositionMs = 0L) }
    }

    fun release() {
        stopProgressTracking()
        audioFocusHelper.abandonAudioFocus()
        exoPlayer.release()
    }

    private fun handleTrackEnded() {
        if (queueManager.repeatMode == RepeatMode.ONE) {
            seekTo(0L)
            resume()
        } else {
            playNext()
        }
    }

    private fun startProgressTracking() {
        stopProgressTracking()
        progressTrackingJob = coroutineScope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    _playbackState.update { current ->
                        current.copy(
                            currentPositionMs = exoPlayer.currentPosition,
                            durationMs = exoPlayer.duration.coerceAtLeast(0L)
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
}
