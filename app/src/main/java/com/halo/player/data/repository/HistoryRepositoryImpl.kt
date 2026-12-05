package com.halo.player.data.repository

import com.halo.player.core.database.dao.HistoryDao
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.HistoryEntity
import com.halo.player.data.mapper.toDomain
import com.halo.player.data.mapper.toEntity
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepositoryImpl @Inject constructor(
    private val historyDao: HistoryDao,
    private val trackDao: TrackDao
) : HistoryRepository {

    override fun getRecentHistory(limit: Int): Flow<List<Track>> {
        return historyDao.getRecentHistory(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun recordHistory(track: Track) {
        trackDao.upsertTrackPreservingUserState(track.toEntity())
        historyDao.insertHistory(
            HistoryEntity(
                trackId = track.id,
                playedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun clearHistory() {
        historyDao.clearHistory()
    }
}
