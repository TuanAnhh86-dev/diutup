package com.halo.player.domain.repository

import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.StateFlow

interface PlaybackRepository {
    val playbackState: StateFlow<PlaybackState>
    fun play(track: Track)
    fun playQueue(tracks: List<Track>, startIndex: Int)
    fun togglePlayPause()
    fun pause() {
        if (playbackState.value.isPlaying) {
            togglePlayPause()
        }
    }
    fun playNext()
    fun playPrevious()
    fun seekTo(positionMs: Long)
    fun seekForward(intervalMs: Long)
    fun seekBackward(intervalMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setVolume(volume: Float) {}
    fun toggleShuffle()
    fun toggleRepeatMode()
    fun movePlaylistTrackInQueue(movedTrackId: String, orderedPlaylistTrackIds: List<String>) {}
    fun removeTrackFromQueue(trackId: String) {}
    fun retryCurrentTrack() {}
    fun resyncSessionState() {}
    fun stop()
}
