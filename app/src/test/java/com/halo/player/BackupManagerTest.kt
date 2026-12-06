package com.halo.player

import com.halo.player.core.backup.BackupManager
import com.halo.player.core.backup.BackupPayload
import com.halo.player.core.backup.BackupSettings
import com.halo.player.core.backup.BackupStore
import com.halo.player.core.database.entity.PlaylistEntity
import com.halo.player.core.database.entity.PlaylistTrackCrossRef
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    private val testJsonCodec = Json { ignoreUnknownKeys = true }

    private class InMemoryBackupStore(
        private val missingOfflinePaths: MutableSet<String> = hashSetOf()
    ) : BackupStore {
        val tracks = linkedMapOf<String, TrackEntity>()
        val playlists = linkedMapOf<Long, PlaylistEntity>()
        val crossRefs = mutableListOf<PlaylistTrackCrossRef>()
        var settings = BackupSettings()
        private var nextPlaylistId = 1L

        override suspend fun getAllTracks(): List<TrackEntity> = tracks.values.toList()

        override suspend fun getTrackById(id: String): TrackEntity? = tracks[id]

        override suspend fun upsertTrackPreservingUserState(track: TrackEntity) {
            val existing = tracks[track.id]
            tracks[track.id] = if (existing == null) {
                track
            } else {
                existing.copy(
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

        override suspend fun updateFavorite(trackId: String, isFavorite: Boolean) {
            tracks[trackId]?.let { tracks[trackId] = it.copy(isFavorite = isFavorite) }
        }

        override suspend fun clearDownload(trackId: String) {
            tracks[trackId]?.let {
                tracks[trackId] = it.copy(
                    localFilePath = null,
                    downloadStatus = DownloadStatus.NONE.name,
                    downloadProgress = 0,
                    fileSizeBytes = 0L
                )
            }
        }

        override suspend fun hasValidOfflineFile(localFilePath: String?): Boolean {
            val path = localFilePath?.takeIf { it.isNotBlank() } ?: return false
            return path !in missingOfflinePaths
        }

        override suspend fun getAllPlaylists(): List<PlaylistEntity> = playlists.values.toList()

        override suspend fun getPlaylistByName(name: String): PlaylistEntity? =
            playlists.values.firstOrNull { it.name == name }

        override suspend fun insertPlaylist(playlist: PlaylistEntity): Long {
            val id = if (playlist.id > 0L) playlist.id else nextPlaylistId++
            playlists[id] = playlist.copy(id = id)
            return id
        }

        override suspend fun getTrackIdsForPlaylist(playlistId: Long): List<String> =
            crossRefs.filter { it.playlistId == playlistId }
                .sortedBy { it.orderIndex }
                .map { it.trackId }

        override suspend fun getMaxOrderIndex(playlistId: Long): Int =
            crossRefs.filter { it.playlistId == playlistId }
                .maxOfOrNull { it.orderIndex }
                ?: -1

        override suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef) {
            val idx = crossRefs.indexOfFirst {
                it.playlistId == crossRef.playlistId && it.trackId == crossRef.trackId
            }
            if (idx >= 0) {
                crossRefs[idx] = crossRef
            } else {
                crossRefs.add(crossRef)
            }
        }

        override suspend fun getBackupSettings(): BackupSettings = settings

        override suspend fun applyBackupSettings(settings: BackupSettings) {
            this.settings = settings
        }

        override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
    }

    private fun sampleYouTubeTrack(
        id: String,
        title: String,
        isFavorite: Boolean = false,
        localFilePath: String? = null,
        downloadStatus: DownloadStatus = DownloadStatus.NONE
    ): TrackEntity = TrackEntity(
        id = id,
        title = title,
        artist = "Artist $id",
        album = "YouTube",
        durationMs = 210_000L,
        mediaUri = "https://www.youtube.com/watch?v=$id",
        artworkUri = "https://img.youtube.com/vi/$id/hqdefault.jpg",
        sourceType = AudioSourceType.YOUTUBE.name,
        dateAdded = 1_700_000_000_000L,
        isFavorite = isFavorite,
        localFilePath = localFilePath,
        downloadStatus = downloadStatus.name,
        downloadProgress = if (downloadStatus == DownloadStatus.DOWNLOADED) 100 else 0,
        fileSizeBytes = if (downloadStatus == DownloadStatus.DOWNLOADED) 1_500_000L else 0L
    )

    @Test
    fun serializeAndDeserialize_preservesMetadataOrderFavoriteAndExcludesLocalFilePath() = runTest {
        val store = InMemoryBackupStore()
        store.tracks["yt_1"] = sampleYouTubeTrack(
            id = "yt_1",
            title = "Song One",
            isFavorite = true,
            localFilePath = "/data/user/0/com.halo.player/files/offline_audio/yt_1.opus",
            downloadStatus = DownloadStatus.DOWNLOADED
        )
        store.tracks["yt_2"] = sampleYouTubeTrack(
            id = "yt_2",
            title = "Song Two",
            isFavorite = false
        )

        val playlistId = store.insertPlaylist(PlaylistEntity(name = "Focus Mix", createdAt = 123456L))
        // Deliberately store yt_2 at orderIndex 0 and yt_1 at orderIndex 1
        store.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, "yt_2", orderIndex = 0))
        store.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, "yt_1", orderIndex = 1))

        store.settings = BackupSettings(
            seekInterval = 15,
            defaultPlaybackSpeed = 1.25f,
            audioDownloadQuality = AudioQuality.ULTRA_LIGHT.name,
            wifiOnlyDownload = true,
            sleepTimerFading = false
        )

        val manager = BackupManager.createForTesting(store, appVersion = "1.0.0") { 999_000L }
        val jsonString = manager.createBackupJson()

        // Physical file path & offline download state MUST NOT leak into backup JSON
        assertFalse(jsonString.contains("localFilePath"))
        assertFalse(jsonString.contains("offline_audio"))
        assertFalse(jsonString.contains("DOWNLOADED"))

        val decoded = testJsonCodec.decodeFromString<BackupPayload>(jsonString)
        assertEquals(1, decoded.schemaVersion)
        assertEquals(999_000L, decoded.exportedAt)
        assertEquals(2, decoded.tracks.size)
        assertTrue(decoded.tracks.first { it.id == "yt_1" }.isFavorite)
        assertTrue(decoded.tracks.first { it.id == "yt_1" }.isOfflineDownloaded)
        assertFalse(decoded.tracks.first { it.id == "yt_2" }.isOfflineDownloaded)
        assertEquals(1, decoded.playlists.size)
        assertEquals("Focus Mix", decoded.playlists[0].name)
        assertEquals(listOf("yt_2", "yt_1"), decoded.playlists[0].trackIds)
        assertEquals(15, decoded.settings.seekInterval)
        assertEquals(AudioQuality.ULTRA_LIGHT.name, decoded.settings.audioDownloadQuality)
    }

    @Test
    fun restoreFromJson_case1_emptyDb_createsAllPlaylistsTracksAndSettings() = runTest {
        val sourceStore = InMemoryBackupStore()
        sourceStore.tracks["yt_a"] = sampleYouTubeTrack("yt_a", "Track A", isFavorite = true, localFilePath = "/tmp/a.opus", downloadStatus = DownloadStatus.DOWNLOADED)
        sourceStore.tracks["yt_b"] = sampleYouTubeTrack("yt_b", "Track B", isFavorite = false)
        val pid = sourceStore.insertPlaylist(PlaylistEntity(name = "Chill Night", createdAt = 5000L))
        sourceStore.addTrackToPlaylist(PlaylistTrackCrossRef(pid, "yt_b", orderIndex = 0))
        sourceStore.addTrackToPlaylist(PlaylistTrackCrossRef(pid, "yt_a", orderIndex = 1))
        sourceStore.settings = BackupSettings(
            seekInterval = 30,
            defaultPlaybackSpeed = 1.5f,
            audioDownloadQuality = AudioQuality.HIGH_BEST.name,
            wifiOnlyDownload = true,
            sleepTimerFading = true
        )

        val json = BackupManager.createForTesting(sourceStore).createBackupJson()

        val targetStore = InMemoryBackupStore()
        val restoreResult = BackupManager.createForTesting(targetStore).restoreFromJson(json)

        assertEquals(2, restoreResult.restoredTracksCount)
        assertEquals(1, restoreResult.restoredPlaylistsCount)
        assertEquals(listOf("yt_a"), restoreResult.pendingOfflineTrackIds)

        assertEquals(2, targetStore.tracks.size)
        val restoredA = targetStore.tracks["yt_a"]
        assertNotNull(restoredA)
        assertTrue(restoredA!!.isFavorite)
        assertNull(restoredA.localFilePath)
        assertEquals(DownloadStatus.NONE.name, restoredA.downloadStatus)

        val restoredPlaylist = targetStore.getPlaylistByName("Chill Night")
        assertNotNull(restoredPlaylist)
        assertEquals(listOf("yt_b", "yt_a"), targetStore.getTrackIdsForPlaylist(restoredPlaylist!!.id))
        assertEquals(30, targetStore.settings.seekInterval)
        assertEquals(AudioQuality.HIGH_BEST.name, targetStore.settings.audioDownloadQuality)
    }

    @Test
    fun restoreFromJson_case2_existingPlaylistAndDownloadedTrack_mergesAndPreservesOfflineCopy() = runTest {
        val sourceStore = InMemoryBackupStore()
        sourceStore.tracks["yt_1"] = sampleYouTubeTrack("yt_1", "Song 1", isFavorite = true)
        sourceStore.tracks["yt_2"] = sampleYouTubeTrack("yt_2", "Song 2", isFavorite = false)
        sourceStore.tracks["yt_3"] = sampleYouTubeTrack("yt_3", "Song 3", isFavorite = false)
        val srcPid = sourceStore.insertPlaylist(PlaylistEntity(name = "Workout", createdAt = 1000L))
        sourceStore.addTrackToPlaylist(PlaylistTrackCrossRef(srcPid, "yt_1", orderIndex = 0))
        sourceStore.addTrackToPlaylist(PlaylistTrackCrossRef(srcPid, "yt_2", orderIndex = 1))
        sourceStore.addTrackToPlaylist(PlaylistTrackCrossRef(srcPid, "yt_3", orderIndex = 2))
        val backupJson = BackupManager.createForTesting(sourceStore).createBackupJson()

        // Target device already has Workout playlist [yt_1] and yt_1 already downloaded offline
        val targetStore = InMemoryBackupStore()
        targetStore.tracks["yt_1"] = sampleYouTubeTrack(
            id = "yt_1",
            title = "Song 1 Old",
            isFavorite = false,
            localFilePath = "/offline_audio/yt_1.opus",
            downloadStatus = DownloadStatus.DOWNLOADED
        )
        val existingPid = targetStore.insertPlaylist(PlaylistEntity(name = "Workout", createdAt = 2000L))
        targetStore.addTrackToPlaylist(PlaylistTrackCrossRef(existingPid, "yt_1", orderIndex = 0))

        val result = BackupManager.createForTesting(targetStore).restoreFromJson(backupJson)

        assertEquals(1, targetStore.playlists.size) // No duplicate playlist created
        assertEquals(listOf("yt_1", "yt_2", "yt_3"), targetStore.getTrackIdsForPlaylist(existingPid))

        // Downloaded file & status on device MUST NOT be wiped out
        val yt1 = targetStore.tracks["yt_1"]!!
        assertEquals(DownloadStatus.DOWNLOADED.name, yt1.downloadStatus)
        assertEquals("/offline_audio/yt_1.opus", yt1.localFilePath)
        assertTrue(yt1.isFavorite) // Favorite from backup is restored safely

        // Tracks that were NEVER downloaded offline in source backup MUST NOT be queued
        assertTrue(result.pendingOfflineTrackIds.isEmpty())
    }

    @Test
    fun createBackup_excludesOrphanHistoryTracks_andLegacyBackupDoesNotAutoQueueDownloads() = runTest {
        val store = InMemoryBackupStore()
        store.tracks["orphan_hist"] = sampleYouTubeTrack("orphan_hist", "Old Search Track", isFavorite = false)
        store.tracks["fav_only"] = sampleYouTubeTrack("fav_only", "Liked Song", isFavorite = true)
        val json = BackupManager.createForTesting(store).createBackupJson()
        val decoded = testJsonCodec.decodeFromString<BackupPayload>(json)
        assertEquals(listOf("fav_only"), decoded.tracks.map { it.id })

        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "exportedAt": 1000,
              "appVersion": "1.0.0",
              "tracks": [
                {
                  "id": "old_1",
                  "title": "Legacy History Track",
                  "artist": "Artist",
                  "durationMs": 180000,
                  "mediaUri": "https://www.youtube.com/watch?v=old_1",
                  "sourceType": "YOUTUBE"
                }
              ],
              "playlists": []
            }
        """.trimIndent()
        val targetMissingFile = InMemoryBackupStore(missingOfflinePaths = hashSetOf("/offline_audio/ghost.m4a"))
        targetMissingFile.tracks["ghost"] = sampleYouTubeTrack(
            "ghost", "Ghost", localFilePath = "/offline_audio/ghost.m4a", downloadStatus = DownloadStatus.DOWNLOADED
        )
        val ghostBacked = InMemoryBackupStore()
        ghostBacked.tracks["ghost"] = sampleYouTubeTrack(
            "ghost", "Ghost", localFilePath = "/real/ghost.m4a", downloadStatus = DownloadStatus.DOWNLOADED
        )
        val ghostJson = BackupManager.createForTesting(ghostBacked).createBackupJson()
        val legacyResult = BackupManager.createForTesting(targetMissingFile).restoreFromJson(legacyV1Json)
        assertTrue(legacyResult.pendingOfflineTrackIds.isEmpty())

        val ghostRestoreResult = BackupManager.createForTesting(targetMissingFile).restoreFromJson(ghostJson)
        assertEquals(listOf("ghost"), ghostRestoreResult.pendingOfflineTrackIds)
        assertEquals(DownloadStatus.NONE.name, targetMissingFile.tracks["ghost"]?.downloadStatus)
        assertNull(targetMissingFile.tracks["ghost"]?.localFilePath)
    }

    @Test
    fun restoreFromJson_case3_invalidJsonOrUnsupportedSchema_throwsCleanlyWithoutCorruptingDb() = runTest {
        val store = InMemoryBackupStore()
        store.tracks["keep_me"] = sampleYouTubeTrack("keep_me", "Existing Track")
        val manager = BackupManager.createForTesting(store)

        val malformedThrown = runCatching { manager.restoreFromJson("{corrupted json") }.exceptionOrNull()
        assertTrue(malformedThrown is SerializationException || malformedThrown is IllegalArgumentException)
        assertEquals(1, store.tracks.size)

        val futureSchemaJson = """{"schemaVersion":99,"exportedAt":1,"appVersion":"2.0.0","tracks":[],"playlists":[]}"""
        val unsupportedThrown = runCatching { manager.restoreFromJson(futureSchemaJson) }.exceptionOrNull()
        assertTrue(unsupportedThrown is IllegalArgumentException)
        assertEquals(1, store.tracks.size)
    }
}
