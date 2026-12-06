package com.halo.player.core.backup

import androidx.room.withTransaction
import com.halo.player.core.database.AppDatabase
import com.halo.player.core.database.dao.PlaylistDao
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.PlaylistEntity
import com.halo.player.core.database.entity.PlaylistTrackCrossRef
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.core.datastore.HaloPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface BackupStore {
    suspend fun getAllTracks(): List<TrackEntity>
    suspend fun getTrackById(id: String): TrackEntity?
    suspend fun upsertTrackPreservingUserState(track: TrackEntity)
    suspend fun updateFavorite(trackId: String, isFavorite: Boolean)
    suspend fun clearDownload(trackId: String)
    suspend fun hasValidOfflineFile(localFilePath: String?): Boolean

    suspend fun getAllPlaylists(): List<PlaylistEntity>
    suspend fun getPlaylistByName(name: String): PlaylistEntity?
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long
    suspend fun getTrackIdsForPlaylist(playlistId: Long): List<String>
    suspend fun getMaxOrderIndex(playlistId: Long): Int
    suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef)

    suspend fun getBackupSettings(): BackupSettings
    suspend fun applyBackupSettings(settings: BackupSettings)

    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

@Singleton
class RoomBackupStore @Inject constructor(
    private val appDatabase: AppDatabase,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val preferences: HaloPreferences
) : BackupStore {

    override suspend fun getAllTracks(): List<TrackEntity> = trackDao.getAllTracksSync()

    override suspend fun getTrackById(id: String): TrackEntity? = trackDao.getTrackById(id)

    override suspend fun upsertTrackPreservingUserState(track: TrackEntity) {
        trackDao.upsertTrackPreservingUserState(track)
    }

    override suspend fun updateFavorite(trackId: String, isFavorite: Boolean) {
        trackDao.updateFavorite(trackId, isFavorite)
    }

    override suspend fun clearDownload(trackId: String) {
        trackDao.clearDownload(trackId)
    }

    override suspend fun hasValidOfflineFile(localFilePath: String?): Boolean {
        val path = localFilePath?.takeIf { it.isNotBlank() } ?: return false
        return withContext(Dispatchers.IO) {
            File(path).let { it.exists() && it.isFile && it.length() > 0L }
        }
    }

    override suspend fun getAllPlaylists(): List<PlaylistEntity> = playlistDao.getAllPlaylistsSync()

    override suspend fun getPlaylistByName(name: String): PlaylistEntity? =
        playlistDao.getPlaylistByNameSync(name)

    override suspend fun insertPlaylist(playlist: PlaylistEntity): Long =
        playlistDao.insertPlaylist(playlist)

    override suspend fun getTrackIdsForPlaylist(playlistId: Long): List<String> =
        playlistDao.getTrackIdsForPlaylistSync(playlistId)

    override suspend fun getMaxOrderIndex(playlistId: Long): Int =
        playlistDao.getMaxOrderIndexSync(playlistId)

    override suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef) {
        playlistDao.addTrackToPlaylist(crossRef)
    }

    override suspend fun getBackupSettings(): BackupSettings =
        preferences.getBackupSettingsSnapshot()

    override suspend fun applyBackupSettings(settings: BackupSettings) {
        preferences.applyBackupSettings(settings)
    }

    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        appDatabase.withTransaction { block() }
}
