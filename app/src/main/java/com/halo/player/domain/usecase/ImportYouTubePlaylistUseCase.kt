package com.halo.player.domain.usecase

import com.halo.player.domain.model.Track
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import javax.inject.Inject

data class ImportedPlaylistResult(
    val playlistId: Long,
    val title: String,
    val tracks: List<Track>
)

class ImportYouTubePlaylistUseCase @Inject constructor(
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val playlistUseCases: PlaylistUseCases
) {
    suspend operator fun invoke(playlistUrl: String): ImportedPlaylistResult? {
        val resolved = youTubeStreamExtractor.resolvePlaylistWithInfo(playlistUrl)
        if (resolved.tracks.isEmpty()) return null

        val playlistId = playlistUseCases.createPlaylist(resolved.title)
        resolved.tracks.forEach { track ->
            playlistUseCases.addTrackToPlaylist(playlistId, track)
        }

        return ImportedPlaylistResult(
            playlistId = playlistId,
            title = resolved.title,
            tracks = resolved.tracks
        )
    }
}
