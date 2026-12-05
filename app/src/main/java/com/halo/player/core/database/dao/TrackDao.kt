package com.halo.player.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.halo.player.core.database.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title ASC")
    fun getAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY dateAdded DESC")
    suspend fun getAllTracksSync(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY dateAdded DESC")
    fun getFavoriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE downloadStatus = 'DOWNLOADED' AND localFilePath IS NOT NULL ORDER BY dateAdded DESC")
    fun getDownloadedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    fun observeTrackById(id: String): Flow<TrackEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity)

    @Query("""
        UPDATE tracks
        SET title = :title,
            artist = :artist,
            album = :album,
            durationMs = :durationMs,
            mediaUri = :mediaUri,
            artworkUri = :artworkUri,
            sourceType = :sourceType
        WHERE id = :id
    """)
    suspend fun updateTrackMetadata(
        id: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        mediaUri: String,
        artworkUri: String?,
        sourceType: String
    )

    @Transaction
    suspend fun upsertTrackPreservingUserState(track: TrackEntity) {
        val existing = getTrackById(track.id)
        if (existing == null) {
            insertTrack(track)
        } else {
            updateTrackMetadata(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album.ifBlank { existing.album },
                durationMs = if (track.durationMs > 0L) track.durationMs else existing.durationMs,
                mediaUri = track.mediaUri,
                artworkUri = track.artworkUri ?: existing.artworkUri,
                sourceType = track.sourceType
            )
        }
    }

    @Transaction
    suspend fun upsertTracksPreservingUserState(tracks: List<TrackEntity>) {
        tracks.forEach { upsertTrackPreservingUserState(it) }
    }

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE tracks SET downloadStatus = :status, downloadProgress = :progress WHERE id = :id")
    suspend fun updateDownloadStatus(id: String, status: String, progress: Int)

    @Query("UPDATE tracks SET downloadStatus = :status, downloadProgress = :progress WHERE id = :id")
    suspend fun updateDownloadProgress(id: String, status: String, progress: Int)

    @Query("UPDATE tracks SET downloadStatus = 'DOWNLOADING', downloadProgress = :progress WHERE id = :id")
    suspend fun updateDownloadProgress(id: String, progress: Int)

    @Query("UPDATE tracks SET localFilePath = :localFilePath, downloadStatus = 'DOWNLOADED', downloadProgress = 100, fileSizeBytes = :fileSizeBytes WHERE id = :id")
    suspend fun markDownloaded(id: String, localFilePath: String, fileSizeBytes: Long)

    @Query("UPDATE tracks SET localFilePath = NULL, downloadStatus = 'NONE', downloadProgress = 0, fileSizeBytes = 0 WHERE id = :id")
    suspend fun clearDownload(id: String)

    @Query("UPDATE tracks SET localFilePath = NULL, downloadStatus = 'NONE', downloadProgress = 0, fileSizeBytes = 0 WHERE downloadStatus != 'NONE' OR localFilePath IS NOT NULL")
    suspend fun clearAllDownloads()

    @Query("SELECT * FROM tracks WHERE title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%'")
    fun searchTracks(query: String): Flow<List<TrackEntity>>

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteTrack(id: String)
}
