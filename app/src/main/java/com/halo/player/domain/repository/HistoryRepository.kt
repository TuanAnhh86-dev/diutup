package com.halo.player.domain.repository

import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface HistoryRepository {
    fun getRecentHistory(limit: Int = 50): Flow<List<Track>>
    suspend fun recordHistory(track: Track)
    suspend fun clearHistory()
}
