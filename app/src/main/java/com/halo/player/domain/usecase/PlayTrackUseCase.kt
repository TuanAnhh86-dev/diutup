package com.halo.player.domain.usecase

import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository
import javax.inject.Inject

class PlayTrackUseCase @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val historyRepository: HistoryRepository,
    private val audioRepository: AudioRepository
) {
    suspend operator fun invoke(track: Track) {
        audioRepository.upsertTrack(track)
        val persistedTrack = audioRepository.getTrackById(track.id) ?: track
        playbackRepository.play(persistedTrack)
        historyRepository.recordHistory(persistedTrack)
    }
}
