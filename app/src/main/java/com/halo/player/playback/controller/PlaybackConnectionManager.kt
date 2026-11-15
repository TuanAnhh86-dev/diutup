package com.halo.player.playback.controller

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.playback.service.HaloPlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PlaybackConnectionManager(private val context: Context) : PlaybackRepository {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private val fallbackState = MutableStateFlow(PlaybackState())

    override val playbackState: StateFlow<PlaybackState>
        get() = HaloPlaybackService.instance?.playerManager?.playbackState ?: fallbackState.asStateFlow()

    init {
        connectToSession()
    }

    fun ensureServiceStarted() {
        try {
            val intent = Intent(context, HaloPlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun connectToSession() {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, HaloPlaybackService::class.java)
        )
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture?.addListener({
            try {
                mediaController = controllerFuture?.get()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, MoreExecutors.directExecutor())
    }

    override fun play(track: Track) {
        ensureServiceStarted()
        HaloPlaybackService.instance?.playerManager?.playTrack(track)
    }

    override fun playQueue(tracks: List<Track>, startIndex: Int) {
        ensureServiceStarted()
        HaloPlaybackService.instance?.playerManager?.playQueue(tracks, startIndex)
    }

    override fun togglePlayPause() {
        HaloPlaybackService.instance?.playerManager?.togglePlayPause()
    }

    override fun playNext() {
        HaloPlaybackService.instance?.playerManager?.playNext()
    }

    override fun playPrevious() {
        HaloPlaybackService.instance?.playerManager?.playPrevious()
    }

    override fun seekTo(positionMs: Long) {
        HaloPlaybackService.instance?.playerManager?.seekTo(positionMs)
    }

    override fun seekForward(intervalMs: Long) {
        HaloPlaybackService.instance?.playerManager?.seekForward(intervalMs)
    }

    override fun seekBackward(intervalMs: Long) {
        HaloPlaybackService.instance?.playerManager?.seekBackward(intervalMs)
    }

    override fun setPlaybackSpeed(speed: Float) {
        HaloPlaybackService.instance?.playerManager?.setPlaybackSpeed(speed)
    }

    override fun toggleShuffle() {
        HaloPlaybackService.instance?.playerManager?.toggleShuffle()
    }

    override fun toggleRepeatMode() {
        HaloPlaybackService.instance?.playerManager?.toggleRepeatMode()
    }

    override fun stop() {
        HaloPlaybackService.instance?.playerManager?.stop()
    }

    fun release() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
    }
}
