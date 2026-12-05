package com.halo.player

import com.halo.player.core.backup.cloud.DriveUnauthorizedException
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveSyncManagerTest {

    private data class RecordedCall(
        val method: String,
        val url: String,
        val authorization: String?,
        val contentType: String?,
        val body: String
    )

    private fun mockHttpClient(
        handler: (RecordedCall) -> Pair<Int, String>
    ): Pair<OkHttpClient, MutableList<RecordedCall>> {
        val calls = mutableListOf<RecordedCall>()
        val interceptor = Interceptor { chain ->
            val request: Request = chain.request()
            val buffer = Buffer()
            request.body?.writeTo(buffer)
            val recorded = RecordedCall(
                method = request.method,
                url = request.url.toString(),
                authorization = request.header("Authorization"),
                contentType = request.body?.contentType()?.toString(),
                body = buffer.readUtf8()
            )
            calls.add(recorded)
            val (code, jsonBody) = handler(recorded)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(jsonBody.toResponseBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build() to calls
    }

    @Test
    fun uploadBackup_whenNoFileExists_usesMultipartRelatedPostWithAppDataParent() = runTest {
        var syncedTimestamp = 0L
        val (client, calls) = mockHttpClient { call ->
            when {
                call.method == "GET" && call.url.contains("spaces=appDataFolder") ->
                    200 to """{"files":[]}"""
                call.method == "POST" && call.url.contains("uploadType=multipart") ->
                    200 to """{"id":"drive_file_01","name":"playit_backup.json","modifiedTime":"2026-12-05T12:00:00Z","size":"512"}"""
                else -> 404 to "{}"
            }
        }
        val manager = GoogleDriveSyncManager.createForTesting(client) { ts -> syncedTimestamp = ts }

        val meta = manager.uploadBackup("token_abc", """{"schemaVersion":1}""")

        assertEquals("drive_file_01", meta.id)
        assertEquals(512L, meta.size)
        assertTrue(syncedTimestamp > 0L)

        assertEquals(2, calls.size)
        assertEquals("Bearer token_abc", calls[0].authorization)
        assertEquals("POST", calls[1].method)
        assertTrue(calls[1].contentType?.startsWith("multipart/related") == true)
        assertTrue(calls[1].body.contains("\"appDataFolder\""))
        assertTrue(calls[1].body.contains("""{"schemaVersion":1}"""))
    }

    @Test
    fun uploadBackup_whenFileAlreadyExists_usesMediaPatchToOverwrite() = runTest {
        val (client, calls) = mockHttpClient { call ->
            when {
                call.method == "GET" ->
                    200 to """{"files":[{"id":"existing_99","name":"playit_backup.json","size":"200"}]}"""
                call.method == "PATCH" && call.url.contains("existing_99") && call.url.contains("uploadType=media") ->
                    200 to """{"id":"existing_99","name":"playit_backup.json","size":"245"}"""
                else -> 500 to "{}"
            }
        }
        val manager = GoogleDriveSyncManager.createForTesting(client)

        val meta = manager.uploadBackup("token_xyz", """{"schemaVersion":1,"tracks":[]}""")

        assertEquals("existing_99", meta.id)
        assertEquals(245L, meta.size)
        assertEquals("PATCH", calls[1].method)
        assertEquals("""{"schemaVersion":1,"tracks":[]}""", calls[1].body)
    }

    @Test
    fun downloadBackup_returnsContentOrNullAndThrowsUnauthorizedOn401() = runTest {
        val (emptyClient, _) = mockHttpClient { 200 to """{"files":[]}""" }
        val emptyManager = GoogleDriveSyncManager.createForTesting(emptyClient)
        assertNull(emptyManager.downloadBackup("token_1"))

        val (validClient, calls) = mockHttpClient { call ->
            when {
                call.url.contains("spaces=appDataFolder") ->
                    200 to """{"files":[{"id":"file_42","name":"playit_backup.json"}]}"""
                call.url.contains("/files/file_42?alt=media") ->
                    200 to """{"schemaVersion":1,"playlists":[]}"""
                else -> 404 to "{}"
            }
        }
        var downloadedTs = 0L
        val validManager = GoogleDriveSyncManager.createForTesting(validClient) { downloadedTs = it }
        val content = validManager.downloadBackup("token_2")
        assertEquals("""{"schemaVersion":1,"playlists":[]}""", content)
        assertTrue(downloadedTs > 0L)
        assertEquals(2, calls.size)

        val (expiredClient, _) = mockHttpClient { 401 to """{"error":{"code":401}}""" }
        val expiredManager = GoogleDriveSyncManager.createForTesting(expiredClient)
        val thrown = runCatching { expiredManager.findBackupFile("expired") }.exceptionOrNull()
        assertNotNull(thrown)
        assertTrue(thrown is DriveUnauthorizedException)
    }
}
