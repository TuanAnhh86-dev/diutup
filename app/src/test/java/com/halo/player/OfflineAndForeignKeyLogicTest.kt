package com.halo.player

import com.halo.player.data.mapper.toDomain
import com.halo.player.data.mapper.toEntity
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.domain.usecase.PlayQueueUseCase
import com.halo.player.domain.usecase.PlayTrackUseCase
import com.halo.player.download.AudioDownloadExecutor
import com.halo.player.playback.player.TrackMediaMapper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OfflineAndForeignKeyLogicTest {

    private class InMemoryAudioRepository : AudioRepository {
        val tracksById = linkedMapOf<String, Track>()
        val operationLog = mutableListOf<String>()

        override fun getAllTracks(): Flow<List<Track>> = flowOf(tracksById.values.toList())
        override fun getFavoriteTracks(): Flow<List<Track>> =
            flowOf(tracksById.values.filter { it.isFavorite })
        override fun getDownloadedTracks(): Flow<List<Track>> =
            flowOf(tracksById.values.filter { it.downloadStatus == DownloadStatus.DOWNLOADED })

        override suspend fun toggleFavorite(trackId: String, isFavorite: Boolean) {
            tracksById[trackId]?.let { tracksById[trackId] = it.copy(isFavorite = isFavorite) }
        }

        override fun searchTracks(query: String): Flow<List<Track>> = flowOf(emptyList())

        override suspend fun upsertTrack(track: Track) {
            operationLog.add("upsert:${track.id}")
            val existing = tracksById[track.id]
            tracksById[track.id] = if (existing == null) {
                track
            } else {
                track.copy(
                    isFavorite = existing.isFavorite,
                    localFilePath = existing.localFilePath,
                    downloadStatus = existing.downloadStatus,
                    downloadProgress = existing.downloadProgress,
                    fileSizeBytes = existing.fileSizeBytes
                )
            }
        }

        override suspend fun upsertTracksPreservingUserState(tracks: List<Track>) {
            tracks.forEach { upsertTrack(it) }
        }

        override suspend fun getTrackById(trackId: String): Track? = tracksById[trackId]

        override suspend fun getTracksByIds(trackIds: List<String>): List<Track> {
            operationLog.add("batchGet:${trackIds.size}")
            return trackIds.distinct().mapNotNull { tracksById[it] }
        }
        override fun observeTrackById(trackId: String): Flow<Track?> = flowOf(tracksById[trackId])

        override suspend fun updateDownloadStatus(trackId: String, status: DownloadStatus, progress: Int) {
            tracksById[trackId]?.let {
                tracksById[trackId] = it.copy(downloadStatus = status, downloadProgress = progress)
            }
        }

        override suspend fun updateDownloadProgress(trackId: String, progress: Int) {
            updateDownloadStatus(trackId, DownloadStatus.DOWNLOADING, progress)
        }

        override suspend fun markDownloaded(trackId: String, localFilePath: String, fileSizeBytes: Long) {
            tracksById[trackId]?.let {
                tracksById[trackId] = it.copy(
                    localFilePath = localFilePath,
                    downloadStatus = DownloadStatus.DOWNLOADED,
                    downloadProgress = 100,
                    fileSizeBytes = fileSizeBytes
                )
            }
        }

        override suspend fun clearDownload(trackId: String) {
            tracksById[trackId]?.let {
                tracksById[trackId] = it.copy(
                    localFilePath = null,
                    downloadStatus = DownloadStatus.NONE,
                    downloadProgress = 0,
                    fileSizeBytes = 0L
                )
            }
        }

        override suspend fun clearAllDownloads() {
            tracksById.keys.toList().forEach { clearDownload(it) }
        }
    }

    private class EnforcingHistoryRepository(
        private val audioRepository: InMemoryAudioRepository
    ) : HistoryRepository {
        override fun getRecentHistory(limit: Int): Flow<List<Track>> = flowOf(emptyList())

        override suspend fun recordHistory(track: Track) {
            audioRepository.operationLog.add("history:${track.id}")
            check(audioRepository.tracksById.containsKey(track.id)) {
                "FOREIGN KEY constraint failed: track ${track.id} missing in tracks table"
            }
        }

        override suspend fun clearHistory() {}
    }

    private class FakePlaybackRepository(
        private val log: MutableList<String>
    ) : PlaybackRepository {
        private val _state = MutableStateFlow(PlaybackState())
        override val playbackState: StateFlow<PlaybackState> = _state.asStateFlow()
        var lastPlayedTrack: Track? = null

        override fun play(track: Track) {
            log.add("play:${track.id}")
            lastPlayedTrack = track
            _state.value = _state.value.copy(currentTrack = track)
        }

        override fun playQueue(tracks: List<Track>, startIndex: Int) {
            log.add("playQueue:${tracks.getOrNull(startIndex)?.id}")
            lastPlayedTrack = tracks.getOrNull(startIndex)
            _state.value = _state.value.copy(queue = tracks, queueIndex = startIndex, currentTrack = lastPlayedTrack)
        }

        override fun togglePlayPause() {}
        override fun pause() {}
        override fun playNext() {}
        override fun playPrevious() {}
        override fun seekTo(positionMs: Long) {}
        override fun seekForward(intervalMs: Long) {}
        override fun seekBackward(intervalMs: Long) {}
        override fun setPlaybackSpeed(speed: Float) {}
        override fun setVolume(volume: Float) {}
        override fun toggleShuffle() {}
        override fun toggleRepeatMode() {}
        override fun stop() {}
    }

    @Test
    fun playTrackUseCase_upsertsTrackBeforeRecordingHistory_andPreservesUserState() = runTest {
        val audioRepo = InMemoryAudioRepository()
        audioRepo.tracksById["yt_123"] = Track(
            id = "yt_123",
            title = "Old Title",
            artist = "Artist",
            mediaUri = "https://www.youtube.com/watch?v=yt_123",
            sourceType = AudioSourceType.YOUTUBE,
            isFavorite = true,
            localFilePath = "/data/user/0/com.halo.player/files/offline_audio/yt_123.m4a",
            downloadStatus = DownloadStatus.DOWNLOADED,
            downloadProgress = 100,
            fileSizeBytes = 1024L
        )
        val historyRepo = EnforcingHistoryRepository(audioRepo)
        val playbackRepo = FakePlaybackRepository(audioRepo.operationLog)
        val useCase = PlayTrackUseCase(playbackRepo, historyRepo, audioRepo)

        val freshYouTubeTrack = Track(
            id = "yt_123",
            title = "Updated Title",
            artist = "Artist",
            mediaUri = "https://www.youtube.com/watch?v=yt_123",
            sourceType = AudioSourceType.YOUTUBE,
            isFavorite = false
        )
        useCase(freshYouTubeTrack)

        assertEquals(listOf("upsert:yt_123", "play:yt_123", "history:yt_123"), audioRepo.operationLog)
        assertTrue(playbackRepo.lastPlayedTrack?.isFavorite == true)
        assertEquals(DownloadStatus.DOWNLOADED, playbackRepo.lastPlayedTrack?.downloadStatus)
        assertEquals("Updated Title", audioRepo.tracksById["yt_123"]?.title)
    }

    @Test
    fun playQueueUseCase_upsertsUnsavedTracksBeforeRecordingHistory() = runTest {
        val audioRepo = InMemoryAudioRepository()
        val historyRepo = EnforcingHistoryRepository(audioRepo)
        val playbackRepo = FakePlaybackRepository(audioRepo.operationLog)
        val useCase = PlayQueueUseCase(playbackRepo, historyRepo, audioRepo)

        val queue = listOf(
            YouTubeItem("vidA", "Track A", "Channel A", "https://img/a.jpg").toTrack(),
            YouTubeItem("vidB", "Track B", "Channel B", "https://img/b.jpg").toTrack()
        )
        useCase(queue, startIndex = 1)

        assertTrue(audioRepo.tracksById.containsKey("vidA"))
        assertTrue(audioRepo.tracksById.containsKey("vidB"))
        assertEquals(
            listOf("upsert:vidA", "upsert:vidB", "batchGet:2", "playQueue:vidB", "history:vidB"),
            audioRepo.operationLog
        )
    }

    @Test
    fun getTracksByIds_returnsDistinctSavedTracksForQueueLookup() = runTest {
        val audioRepo = InMemoryAudioRepository()
        val track1 = YouTubeItem("v1", "Song 1", "Artist 1", "https://img/1.jpg").toTrack()
        val track2 = YouTubeItem("v2", "Song 2", "Artist 2", "https://img/2.jpg").toTrack()
        audioRepo.upsertTracksPreservingUserState(listOf(track1, track2))

        val fetched = audioRepo.getTracksByIds(listOf("v1", "missing", "v2", "v1"))
        assertEquals(listOf("v1", "v2"), fetched.map { it.id })
    }

    @Test
    fun trackMapper_roundTripsDownloadFieldsAndHandlesUnknownValues() {
        val track = Track(
            id = "abc_1",
            title = "Offline Song",
            artist = "Singer",
            durationMs = 185000L,
            mediaUri = "https://www.youtube.com/watch?v=abc_1",
            sourceType = AudioSourceType.YOUTUBE,
            isFavorite = true,
            localFilePath = "/offline/abc_1.m4a",
            downloadStatus = DownloadStatus.DOWNLOADED,
            downloadProgress = 100,
            fileSizeBytes = 4_200_000L
        )
        val entity = track.toEntity()
        val mapped = entity.toDomain()
        assertEquals(track, mapped)
        assertTrue(mapped.hasOfflineCopy)

        val corruptEntity = entity.copy(downloadStatus = "INVALID_STATUS", sourceType = "UNKNOWN_SRC")
        val fallbackDomain = corruptEntity.toDomain()
        assertEquals(DownloadStatus.NONE, fallbackDomain.downloadStatus)
        assertEquals(AudioSourceType.LOCAL, fallbackDomain.sourceType)
        assertFalse(fallbackDomain.hasOfflineCopy)
    }

    @Test
    fun resolvePlayableUri_prefersExistingOfflineFileOverRemoteUrl() {
        val tempFile = File.createTempFile("offline_test", ".m4a")
        tempFile.writeBytes(byteArrayOf(1, 2, 3, 4))
        try {
            val offlineTrack = Track(
                id = "yt_off",
                title = "Offline Track",
                artist = "Creator",
                mediaUri = "https://www.youtube.com/watch?v=yt_off",
                sourceType = AudioSourceType.YOUTUBE,
                localFilePath = tempFile.absolutePath,
                downloadStatus = DownloadStatus.DOWNLOADED,
                fileSizeBytes = 4L
            )
            val resolved = TrackMediaMapper.resolvePlayableUri(offlineTrack)
            assertTrue(resolved.startsWith("file:") || resolved == tempFile.absolutePath)
            assertTrue(TrackMediaMapper.hasValidOfflineFile(offlineTrack))

            tempFile.delete()
            assertEquals(
                "https://www.youtube.com/watch?v=yt_off",
                TrackMediaMapper.resolvePlayableUri(offlineTrack)
            )
            assertFalse(TrackMediaMapper.hasValidOfflineFile(offlineTrack))
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    @Test
    fun safeFileBaseName_sanitizesSpecialCharacters() {
        assertEquals("dQw4w9WgXcQ", AudioDownloadExecutor.safeFileBaseName("dQw4w9WgXcQ"))
        assertEquals(
            "https___example.com_audio.mp3",
            AudioDownloadExecutor.safeFileBaseName("https://example.com/audio.mp3")
        )
    }
}
