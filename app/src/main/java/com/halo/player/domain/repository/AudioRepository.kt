package com.halo.player.domain.repository

import com.halo.player.common.result.Resource
import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface AudioRepository {
    fun getAllTracks(): Flow<List<Track>>
    fun getFavoriteTracks(): Flow<List<Track>>
    suspend fun scanLocalMedia(): Resource<List<Track>>
    suspend fun toggleFavorite(trackId: String, isFavorite: Boolean)
    fun searchTracks(query: String): Flow<List<Track>>
    suspend fun saveTrack(track: Track)
}
