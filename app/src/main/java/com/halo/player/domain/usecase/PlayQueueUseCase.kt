package com.halo.player.domain.usecase

import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository
import javax.inject.Inject

class PlayQueueUseCase @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val historyRepository: HistoryRepository
) {
    suspend operator fun invoke(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        playbackRepository.playQueue(tracks, startIndex)
        val currentTrack = tracks.getOrNull(startIndex)
        if (currentTrack != null) {
            historyRepository.recordHistory(currentTrack)
        }
    }
}
