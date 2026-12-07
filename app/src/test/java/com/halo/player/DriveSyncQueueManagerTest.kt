package com.halo.player

import com.halo.player.core.backup.cloud.DriveSyncQueueManager
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager
import com.halo.player.core.backup.cloud.SyncQueuePayload
import com.halo.player.core.backup.cloud.SyncQueueResult
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaylistRepository
import com.halo.player.share.ShareImportCoordinator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveSyncQueueManagerTest {

    private val jsonCodec = Json { ignoreUnknownKeys = true }

    private class InMemoryPlaylistRepository : PlaylistRepository {
        val playlists = linkedMapOf<Long, Playlist>()
        val tracksByPlaylist = linkedMapOf<Long, MutableList<Track>>()
        private var nextId = 10L

        override fun getPlaylists(): Flow<List<Playlist>> = flowOf(playlists.values.toList())
        override fun getPlaylistById(playlistId: Long): Flow<Playlist?> = flowOf(playlists[playlistId])

        override suspend fun getPlaylistByIdSync(playlistId: Long): Playlist? = playlists[playlistId]

        override suspend fun getOrCreatePlaylistByName(name: String): Playlist {
            playlists.values.firstOrNull { it.name == name }?.let { return it }
            val id = nextId++
            val created = Playlist(id = id, name = name, trackCount = 0)
            playlists[id] = created
            tracksByPlaylist[id] = mutableListOf()
            return created
        }

        override suspend fun createPlaylist(name: String): Long = getOrCreatePlaylistByName(name).id

        override suspend fun deletePlaylist(playlistId: Long) {
            playlists.remove(playlistId)
            tracksByPlaylist.remove(playlistId)
        }

        override suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) = Unit

        override suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
            val list = tracksByPlaylist.getOrPut(playlistId) { mutableListOf() }
            if (list.none { it.id == track.id }) {
                list.add(track)
            }
        }

        override suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
            tracksByPlaylist[playlistId]?.removeAll { it.id == trackId }
        }

        override suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>) = Unit

        override fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>> =
            flowOf(tracksByPlaylist[playlistId].orEmpty())
    }

    private data class HttpTrace(
        val method: String,
        val url: String,
        val body: String
    )

    private fun mockClient(handler: (HttpTrace) -> Pair<Int, String>): Pair<OkHttpClient, MutableList<HttpTrace>> {
        val traces = mutableListOf<HttpTrace>()
        val interceptor = Interceptor { chain ->
            val req: Request = chain.request()
            val buf = Buffer()
            req.body?.writeTo(buf)
            val trace = HttpTrace(req.method, req.url.toString(), buf.readUtf8())
            traces.add(trace)
            val (code, body) = handler(trace)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build() to traces
    }

    @Test
    fun syncFromDrive_importsPendingYouTubeAndTikTokWithoutDownloading_andMarksSyncedOnDrive() = runTest {
        val queueJson = """
            {
              "version": 1,
              "updatedAt": "2026-12-07T09:40:00.000Z",
              "items": [
                {
                  "id": "dQw4w9WgXcQ",
                  "platform": "youtube",
                  "url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                  "title": "Never Gonna Give You Up",
                  "author": "Rick Astley",
                  "thumbnail": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                  "playlist": "Mặc định",
                  "addedAt": "2026-12-07T09:40:00.000Z",
                  "synced": false
                },
                {
                  "id": "7106594312292453675",
                  "platform": "tiktok",
                  "url": "https://www.tiktok.com/@tiktok/video/7106594312292453675",
                  "title": "TikTok Frogs",
                  "author": "TikTok",
                  "thumbnail": "https://p16.tiktokcdn-us.com/cover.jpg",
                  "playlist": "Chill Mix",
                  "addedAt": "2026-12-07T09:41:00.000Z",
                  "synced": false
                },
                {
                  "id": "already_done",
                  "platform": "youtube",
                  "url": "https://youtu.be/jfKfPfyJRdk",
                  "title": "Lofi Hip Hop",
                  "author": "Lofi Girl",
                  "playlist": "Chill Mix",
                  "synced": true
                }
              ]
            }
        """.trimIndent()

        var patchedBody = ""
        val (client, traces) = mockClient { trace ->
            when {
                trace.method == "GET" && trace.url.contains("spaces=drive") ->
                    200 to """{"files":[{"id":"queue_01","name":"playit_sync_queue.json","size":"900"}]}"""
                trace.method == "GET" && trace.url.contains("/files/queue_01?alt=media") ->
                    200 to queueJson
                trace.method == "PATCH" && trace.url.contains("/files/queue_01") -> {
                    patchedBody = trace.body
                    200 to """{"id":"queue_01","name":"playit_sync_queue.json","size":"920"}"""
                }
                else -> 404 to "{}"
            }
        }

        val driveSync = GoogleDriveSyncManager.createForTesting(client)
        val playlistRepo = InMemoryPlaylistRepository()
        var recordedTs = 0L
        val manager = DriveSyncQueueManager.createForTesting(
            googleDriveSyncManager = driveSync,
            playlistRepository = playlistRepo,
            onSyncTimestampUpdated = { recordedTs = it }
        )

        val result = manager.syncFromDrive("token_ok")

        assertTrue(result is SyncQueueResult.Imported)
        val imported = result as SyncQueueResult.Imported
        assertEquals(2, imported.addedCount)
        assertTrue(imported.targetPlaylists.contains(ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME))
        assertTrue(imported.targetPlaylists.contains("Chill Mix"))
        assertTrue(recordedTs > 0L)

        // Default playlist mapped to "Nhạc từ Chia sẻ" with YouTube track for streaming only
        val defaultPlaylist = playlistRepo.getOrCreatePlaylistByName(ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME)
        val defaultTracks = playlistRepo.tracksByPlaylist[defaultPlaylist.id].orEmpty()
        assertEquals(1, defaultTracks.size)
        assertEquals("dQw4w9WgXcQ", defaultTracks[0].id)
        assertEquals(AudioSourceType.YOUTUBE, defaultTracks[0].sourceType)
        assertEquals(DownloadStatus.NONE, defaultTracks[0].downloadStatus)

        // Custom playlist created with TikTok track prefixed tt_ and DownloadStatus.NONE
        val chillPlaylist = playlistRepo.getOrCreatePlaylistByName("Chill Mix")
        val chillTracks = playlistRepo.tracksByPlaylist[chillPlaylist.id].orEmpty()
        assertEquals(1, chillTracks.size)
        assertEquals("tt_7106594312292453675", chillTracks[0].id)
        assertEquals(AudioSourceType.TIKTOK, chillTracks[0].sourceType)
        assertEquals(DownloadStatus.NONE, chillTracks[0].downloadStatus)

        // Drive JSON patched with synced=true for imported items
        assertTrue(traces.any { it.method == "PATCH" })
        val patchedPayload = jsonCodec.decodeFromString<SyncQueuePayload>(patchedBody)
        assertTrue(patchedPayload.items.all { it.synced })
    }

    @Test
    fun syncFromDrive_preservesConcurrentlyAddedItemsWhenReFetchingBeforePatch() = runTest {
        val firstReadJson = """
            {
              "version": 1,
              "updatedAt": "2026-12-07T09:40:00.000Z",
              "items": [
                {
                  "id": "abc12345678",
                  "platform": "youtube",
                  "url": "https://youtu.be/abc12345678",
                  "title": "First Song",
                  "author": "Channel A",
                  "playlist": "Mặc định",
                  "synced": false
                }
              ]
            }
        """.trimIndent()
        val concurrentSecondReadJson = """
            {
              "version": 1,
              "updatedAt": "2026-12-07T09:40:05.000Z",
              "items": [
                {
                  "id": "abc12345678",
                  "platform": "youtube",
                  "url": "https://youtu.be/abc12345678",
                  "title": "First Song",
                  "author": "Channel A",
                  "playlist": "Mặc định",
                  "synced": false
                },
                {
                  "id": "xyz98765432",
                  "platform": "youtube",
                  "url": "https://youtu.be/xyz98765432",
                  "title": "Added During Sync",
                  "author": "Channel B",
                  "playlist": "Mặc định",
                  "synced": false
                }
              ]
            }
        """.trimIndent()

        var mediaGetCount = 0
        var patchedBody = ""
        val (client, _) = mockClient { trace ->
            when {
                trace.method == "GET" && trace.url.contains("spaces=drive") ->
                    200 to """{"files":[{"id":"queue_02","name":"playit_sync_queue.json"}]}"""
                trace.method == "GET" && trace.url.contains("/files/queue_02?alt=media") -> {
                    mediaGetCount++
                    200 to if (mediaGetCount == 1) firstReadJson else concurrentSecondReadJson
                }
                trace.method == "PATCH" -> {
                    patchedBody = trace.body
                    200 to """{"id":"queue_02","name":"playit_sync_queue.json"}"""
                }
                else -> 404 to "{}"
            }
        }

        val manager = DriveSyncQueueManager.createForTesting(
            googleDriveSyncManager = GoogleDriveSyncManager.createForTesting(client),
            playlistRepository = InMemoryPlaylistRepository()
        )
        val result = manager.syncFromDrive("token_ok")
        assertTrue(result is SyncQueueResult.Imported)

        val patched = jsonCodec.decodeFromString<SyncQueuePayload>(patchedBody)
        assertEquals(2, patched.items.size)
        val first = patched.items.firstOrNull { it.id == "abc12345678" }
        val second = patched.items.firstOrNull { it.id == "xyz98765432" }
        assertNotNull(first)
        assertNotNull(second)
        assertTrue(first!!.synced)
        assertFalse(second!!.synced)
    }

    @Test
    fun syncFromDrive_returnsNoQueueFileWhenMissing_andUnauthorizedOn403() = runTest {
        val (missingClient, _) = mockClient { 200 to """{"files":[]}""" }
        val missingMgr = DriveSyncQueueManager.createForTesting(
            GoogleDriveSyncManager.createForTesting(missingClient),
            InMemoryPlaylistRepository()
        )
        assertEquals(SyncQueueResult.NoQueueFile, missingMgr.syncFromDrive("t"))

        val (forbiddenClient, _) = mockClient { 403 to """{"error":{"code":403}}""" }
        val forbiddenMgr = DriveSyncQueueManager.createForTesting(
            GoogleDriveSyncManager.createForTesting(forbiddenClient),
            InMemoryPlaylistRepository()
        )
        val err = forbiddenMgr.syncFromDrive("t")
        assertTrue(err is SyncQueueResult.Error && err.isUnauthorized)
    }

    @Test
    fun syncFromDrive_restoresDeletedSharedPlaylistAndTracksOnManualResyncWithoutDuplicates() = runTest {
        val initialQueueJson = """
            {
              "version": 1,
              "updatedAt": "2026-12-07T09:40:00.000Z",
              "items": [
                {
                  "id": "dQw4w9WgXcQ",
                  "platform": "youtube",
                  "url": "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                  "title": "Song One",
                  "author": "Artist One",
                  "playlist": "Mặc định",
                  "synced": false
                },
                {
                  "id": "7106594312292453675",
                  "platform": "tiktok",
                  "url": "https://www.tiktok.com/@user/video/7106594312292453675",
                  "title": "Song Two",
                  "author": "Artist Two",
                  "playlist": "Mặc định",
                  "synced": false
                }
              ]
            }
        """.trimIndent()

        var remoteJson = initialQueueJson
        var patchCount = 0
        val (client, _) = mockClient { trace ->
            when {
                trace.method == "GET" && trace.url.contains("spaces=drive") ->
                    200 to """{"files":[{"id":"queue_03","name":"playit_sync_queue.json"}]}"""
                trace.method == "GET" && trace.url.contains("/files/queue_03?alt=media") ->
                    200 to remoteJson
                trace.method == "PATCH" -> {
                    patchCount++
                    remoteJson = trace.body
                    200 to """{"id":"queue_03","name":"playit_sync_queue.json"}"""
                }
                else -> 404 to "{}"
            }
        }

        val playlistRepo = InMemoryPlaylistRepository()
        val manager = DriveSyncQueueManager.createForTesting(
            googleDriveSyncManager = GoogleDriveSyncManager.createForTesting(client),
            playlistRepository = playlistRepo
        )

        // 1. First sync imports both tracks and patches synced=true on Drive
        val firstResult = manager.syncFromDrive("token_ok", includeSyncedMissingLocally = false)
        assertTrue(firstResult is SyncQueueResult.Imported)
        assertEquals(2, (firstResult as SyncQueueResult.Imported).addedCount)
        assertEquals(1, patchCount)

        // Delete the entire default share playlist locally
        val sharePlaylist = playlistRepo.playlists.values.first {
            it.name == ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME
        }
        playlistRepo.deletePlaylist(sharePlaylist.id)
        assertTrue(playlistRepo.playlists.isEmpty())

        // 2. Passive background sync ignores already-synced items
        val passiveResult = manager.syncFromDrive("token_ok", includeSyncedMissingLocally = false)
        assertEquals(SyncQueueResult.UpToDate, passiveResult)
        assertTrue(playlistRepo.playlists.isEmpty())

        // 3. Manual resync recreates the playlist and recovers all deleted shared tracks
        val manualRestore = manager.syncFromDrive("token_ok", includeSyncedMissingLocally = true)
        assertTrue(manualRestore is SyncQueueResult.Imported)
        assertEquals(2, (manualRestore as SyncQueueResult.Imported).addedCount)
        assertEquals(1, patchCount) // No redundant PATCH when nothing changed from false->true

        val recreated = playlistRepo.playlists.values.first {
            it.name == ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME
        }
        val restoredTracks = playlistRepo.tracksByPlaylist[recreated.id].orEmpty()
        assertEquals(2, restoredTracks.size)
        assertTrue(restoredTracks.all { it.downloadStatus == DownloadStatus.NONE })

        // 4. Delete just 1 track; manual resync restores ONLY the missing track (no duplicates)
        playlistRepo.removeTrackFromPlaylist(recreated.id, "dQw4w9WgXcQ")
        val partialRestore = manager.syncFromDrive("token_ok", includeSyncedMissingLocally = true)
        assertTrue(partialRestore is SyncQueueResult.Imported)
        assertEquals(1, (partialRestore as SyncQueueResult.Imported).addedCount)
        assertEquals(2, playlistRepo.tracksByPlaylist[recreated.id].orEmpty().size)

        // 5. Subsequent manual resync when everything exists reports UpToDate
        val upToDate = manager.syncFromDrive("token_ok", includeSyncedMissingLocally = true)
        assertEquals(SyncQueueResult.UpToDate, upToDate)
    }
}
