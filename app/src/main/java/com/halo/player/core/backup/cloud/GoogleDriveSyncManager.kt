package com.halo.player.core.backup.cloud

import com.halo.player.core.datastore.HaloPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class DriveBackupMeta(
    val id: String,
    val name: String = GoogleDriveSyncManager.BACKUP_FILE_NAME,
    val modifiedTime: String? = null,
    val size: Long = 0L
)

class DriveUnauthorizedException(message: String = "Phiên đăng nhập Google đã hết hạn") : IOException(message)

class DriveApiException(val code: Int, message: String) : IOException(message)

@Singleton
class GoogleDriveSyncManager private constructor(
    private val okHttpClient: OkHttpClient,
    private val onSyncTimestampUpdated: suspend (Long) -> Unit
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        preferences: HaloPreferences
    ) : this(
        okHttpClient = okHttpClient,
        onSyncTimestampUpdated = { timestamp -> preferences.setLastCloudSyncAt(timestamp) }
    )

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val multipartRelatedMediaType = "multipart/related".toMediaType()

    suspend fun findBackupFile(accessToken: String): DriveBackupMeta? = withContext(Dispatchers.IO) {
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("fields", "files(id,name,modifiedTime,size)")
            .addQueryParameter("q", "name='$BACKUP_FILE_NAME' and trashed=false")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            ensureSuccess(response.code, bodyStr)
            val parsed = jsonCodec.decodeFromString<DriveFilesResponse>(bodyStr)
            parsed.files.firstOrNull()?.toMeta()
        }
    }

    suspend fun uploadBackup(
        accessToken: String,
        jsonContent: String
    ): DriveBackupMeta = withContext(Dispatchers.IO) {
        val existing = findBackupFile(accessToken)

        val request = if (existing == null) {
            val uploadUrl = DRIVE_UPLOAD_URL.toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,size")
                .build()

            val metadataJson = jsonCodec.encodeToString(
                DriveCreateMetadata(
                    name = BACKUP_FILE_NAME,
                    parents = listOf("appDataFolder")
                )
            )

            val multipartBody = MultipartBody.Builder()
                .setType(multipartRelatedMediaType)
                .addPart(metadataJson.toRequestBody(jsonMediaType))
                .addPart(jsonContent.toRequestBody(jsonMediaType))
                .build()

            Request.Builder()
                .url(uploadUrl)
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()
        } else {
            val patchUrl = "$DRIVE_UPLOAD_URL/${existing.id}".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "media")
                .addQueryParameter("fields", "id,name,modifiedTime,size")
                .build()

            Request.Builder()
                .url(patchUrl)
                .header("Authorization", "Bearer $accessToken")
                .patch(jsonContent.toRequestBody(jsonMediaType))
                .build()
        }

        val meta = okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            ensureSuccess(response.code, bodyStr)
            jsonCodec.decodeFromString<DriveFileDto>(bodyStr).toMeta()
        }

        onSyncTimestampUpdated(System.currentTimeMillis())
        meta
    }

    suspend fun downloadBackup(accessToken: String): String? = withContext(Dispatchers.IO) {
        val meta = findBackupFile(accessToken) ?: return@withContext null
        val content = downloadFileContentById(accessToken, meta.id)
        onSyncTimestampUpdated(System.currentTimeMillis())
        content
    }

    suspend fun findSyncQueueFile(accessToken: String): DriveBackupMeta? = withContext(Dispatchers.IO) {
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name,modifiedTime,size)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "5")
            .addQueryParameter("q", "name='$SYNC_QUEUE_FILE_NAME' and trashed=false")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            ensureSuccess(response.code, bodyStr)
            val parsed = jsonCodec.decodeFromString<DriveFilesResponse>(bodyStr)
            parsed.files.firstOrNull()?.toMeta()
        }
    }

    suspend fun downloadFileContentById(accessToken: String, fileId: String): String = withContext(Dispatchers.IO) {
        val downloadUrl = "$DRIVE_FILES_URL/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("alt", "media")
            .build()

        val request = Request.Builder()
            .url(downloadUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            ensureSuccess(response.code, bodyStr)
            bodyStr
        }
    }

    suspend fun updateSyncQueueFile(
        accessToken: String,
        fileId: String,
        jsonContent: String
    ): DriveBackupMeta = withContext(Dispatchers.IO) {
        val patchUrl = "$DRIVE_UPLOAD_URL/$fileId".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "media")
            .addQueryParameter("fields", "id,name,modifiedTime,size")
            .build()

        val request = Request.Builder()
            .url(patchUrl)
            .header("Authorization", "Bearer $accessToken")
            .patch(jsonContent.toRequestBody(jsonMediaType))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            ensureSuccess(response.code, bodyStr)
            jsonCodec.decodeFromString<DriveFileDto>(bodyStr).toMeta()
        }
    }

    suspend fun fetchUserInfo(accessToken: String): GoogleAccountInfo? = withContext(Dispatchers.IO) {
        val url = DRIVE_ABOUT_URL.toHttpUrl().newBuilder()
            .addQueryParameter("fields", "user(displayName,emailAddress,photoLink)")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bodyStr = response.body?.string().orEmpty()
                val user = jsonCodec.decodeFromString<DriveAboutResponse>(bodyStr).user
                    ?: return@use null
                val email = user.emailAddress?.takeIf { it.isNotBlank() } ?: return@use null
                val normalizedPhoto = user.photoLink?.takeIf { it.isNotBlank() }?.let { link ->
                    if (link.startsWith("//")) "https:$link" else link
                }
                GoogleAccountInfo(
                    email = email,
                    displayName = user.displayName,
                    photoUrl = normalizedPhoto
                )
            }
        }.getOrNull()
    }

    private fun ensureSuccess(code: Int, bodyStr: String) {
        if (code == 401) {
            throw DriveUnauthorizedException("Phiên Google Drive đã hết hạn (401). Vui lòng thử lại.")
        }
        if (code !in 200..299) {
            throw DriveApiException(
                code = code,
                message = "Lỗi Google Drive API ($code): ${bodyStr.take(180)}"
            )
        }
    }

    @Serializable
    private data class DriveFilesResponse(
        val files: List<DriveFileDto> = emptyList()
    )

    @Serializable
    private data class DriveFileDto(
        val id: String,
        val name: String = BACKUP_FILE_NAME,
        val modifiedTime: String? = null,
        val size: String? = null
    ) {
        fun toMeta(): DriveBackupMeta = DriveBackupMeta(
            id = id,
            name = name,
            modifiedTime = modifiedTime,
            size = size?.toLongOrNull() ?: 0L
        )
    }

    @Serializable
    private data class DriveCreateMetadata(
        val name: String,
        val parents: List<String>
    )

    @Serializable
    private data class DriveAboutResponse(
        val user: DriveUserDto? = null
    )

    @Serializable
    private data class DriveUserDto(
        val displayName: String? = null,
        val emailAddress: String? = null,
        val photoLink: String? = null
    )

    companion object {
        const val BACKUP_FILE_NAME = "playit_backup.json"
        const val SYNC_QUEUE_FILE_NAME = "playit_sync_queue.json"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val DRIVE_ABOUT_URL = "https://www.googleapis.com/drive/v3/about"

        fun createForTesting(
            okHttpClient: OkHttpClient,
            onSyncTimestampUpdated: suspend (Long) -> Unit = {}
        ): GoogleDriveSyncManager = GoogleDriveSyncManager(okHttpClient, onSyncTimestampUpdated)
    }
}
