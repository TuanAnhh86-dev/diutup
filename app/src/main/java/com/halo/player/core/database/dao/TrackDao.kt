package com.halo.player.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.core.database.entity.TrackDownloadProgressUpdate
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

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<String>): List<TrackEntity>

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

    @Update
    suspend fun updateTracksMetadata(tracks: List<TrackEntity>)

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
        if (tracks.isEmpty()) return
        val existingById = tracks.map { it.id }
            .distinct()
            .chunked(500)
            .flatMap { chunk -> getTracksByIds(chunk) }
            .associateBy { it.id }
            .toMutableMap()

        val toInsert = mutableListOf<TrackEntity>()
        val toUpdate = mutableListOf<TrackEntity>()
        for (track in tracks) {
            val existing = existingById[track.id]
            if (existing == null) {
                toInsert.add(track)
                existingById[track.id] = track
            } else {
                toUpdate.add(
                    existing.copy(
                        title = track.title,
                        artist = track.artist,
                        album = track.album.ifBlank { existing.album },
                        durationMs = if (track.durationMs > 0L) track.durationMs else existing.durationMs,
                        mediaUri = track.mediaUri,
                        artworkUri = track.artworkUri ?: existing.artworkUri,
                        sourceType = track.sourceType
                    )
                )
            }
        }
        if (toUpdate.isNotEmpty()) {
            updateTracksMetadata(toUpdate)
        }
        if (toInsert.isNotEmpty()) {
            insertTracks(toInsert)
        }
    }

    @Query("UPDATE tracks SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE tracks SET downloadStatus = :status, downloadProgress = :progress WHERE id = :id")
    suspend fun updateDownloadStatus(id: String, status: String, progress: Int)

    @Query("UPDATE tracks SET downloadStatus = :status, downloadProgress = :progress, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes WHERE id = :id")
    suspend fun updateDownloadProgressBytes(
        id: String,
        status: String,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long
    )

    @Update(entity = TrackEntity::class)
    suspend fun updateDownloadProgressBytesBatch(updates: List<TrackDownloadProgressUpdate>)

    @Query("UPDATE tracks SET downloadStatus = 'DOWNLOADING', downloadProgress = :progress WHERE id = :id")
    suspend fun updateDownloadProgress(id: String, progress: Int)

    @Query("UPDATE tracks SET downloadStatus = 'PAUSED', downloadProgress = :progress, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes WHERE id = :id")
    suspend fun markPaused(id: String, progress: Int, downloadedBytes: Long, totalBytes: Long)

    @Query("UPDATE tracks SET downloadStatus = 'PAUSED' WHERE downloadStatus IN ('QUEUED', 'DOWNLOADING')")
    suspend fun pauseActiveDownloads()

    @Query("UPDATE tracks SET localFilePath = :localFilePath, downloadStatus = 'DOWNLOADED', downloadProgress = 100, fileSizeBytes = :fileSizeBytes, downloadedBytes = :fileSizeBytes, totalBytes = :fileSizeBytes WHERE id = :id")
    suspend fun markDownloaded(id: String, localFilePath: String, fileSizeBytes: Long)

    @Query("UPDATE tracks SET localFilePath = NULL, downloadStatus = 'NONE', downloadProgress = 0, fileSizeBytes = 0, downloadedBytes = 0, totalBytes = 0 WHERE id = :id")
    suspend fun clearDownload(id: String)

    @Query("UPDATE tracks SET localFilePath = NULL, downloadStatus = 'NONE', downloadProgress = 0, fileSizeBytes = 0, downloadedBytes = 0, totalBytes = 0 WHERE downloadStatus != 'NONE' OR localFilePath IS NOT NULL OR downloadedBytes > 0")
    suspend fun clearAllDownloads()

    @Query("SELECT * FROM tracks WHERE downloadStatus != 'NONE' OR localFilePath IS NOT NULL OR fileSizeBytes > 0 OR downloadedBytes > 0")
    suspend fun getTracksWithDownloadArtifacts(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE downloadStatus IN (:statuses)")
    suspend fun getTracksByDownloadStatuses(statuses: List<String>): List<TrackEntity>

    @Query("SELECT id FROM tracks WHERE downloadStatus = 'QUEUED'")
    suspend fun getQueuedTrackIds(): List<String>

    @Query("UPDATE tracks SET downloadStatus = 'NONE', downloadProgress = 0, downloadedBytes = 0, totalBytes = 0 WHERE downloadStatus = 'QUEUED'")
    suspend fun resetAllQueuedDownloads()

    @Query("UPDATE tracks SET downloadStatus = 'NONE', downloadProgress = 0, downloadedBytes = 0, totalBytes = 0 WHERE downloadStatus = 'QUEUED' AND id NOT IN (:allowedIds)")
    suspend fun resetQueuedOutsideIds(allowedIds: List<String>)

    @Query("SELECT COUNT(*) FROM tracks WHERE id != :excludeTrackId AND isFavorite = 0 AND downloadStatus NOT IN ('DOWNLOADED', 'QUEUED', 'DOWNLOADING', 'PAUSED') AND id NOT IN (SELECT DISTINCT trackId FROM playlist_tracks)")
    suspend fun countOrphanedJunkTracks(excludeTrackId: String = ""): Int

    @Query("DELETE FROM tracks WHERE id != :excludeTrackId AND isFavorite = 0 AND downloadStatus NOT IN ('DOWNLOADED', 'QUEUED', 'DOWNLOADING', 'PAUSED') AND id NOT IN (SELECT DISTINCT trackId FROM playlist_tracks)")
    suspend fun deleteOrphanedJunkTracks(excludeTrackId: String = ""): Int

    @Query("UPDATE tracks SET downloadStatus = 'NONE', downloadProgress = 0, downloadedBytes = 0, totalBytes = 0 WHERE downloadStatus IN ('QUEUED', 'DOWNLOADING')")
    suspend fun resetInterruptedDownloads()

    @Query("SELECT * FROM tracks WHERE title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%'")
    fun searchTracks(query: String): Flow<List<TrackEntity>>

}
