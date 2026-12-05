package com.halo.player.domain.usecase

import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository
import javax.inject.Inject

class PlayQueueUseCase @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val historyRepository: HistoryRepository,
    private val audioRepository: AudioRepository
) {
    suspend operator fun invoke(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        tracks.forEach { audioRepository.upsertTrack(it) }
        val persistedTracks = tracks.map { track ->
            audioRepository.getTrackById(track.id) ?: track
        }
        playbackRepository.playQueue(persistedTracks, startIndex)
        val currentTrack = persistedTracks.getOrNull(startIndex)
        if (currentTrack != null) {
            historyRepository.recordHistory(currentTrack)
        }
    }
}
