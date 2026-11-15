package com.halo.player.domain.usecase

import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository

class PlayTrackUseCase(
    private val playbackRepository: PlaybackRepository,
    private val historyRepository: HistoryRepository
) {
    suspend operator fun invoke(track: Track) {
        playbackRepository.play(track)
        historyRepository.recordHistory(track)
    }
}
