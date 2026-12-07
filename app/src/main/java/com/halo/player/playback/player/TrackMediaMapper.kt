package com.halo.player.playback.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import java.io.File

internal object TrackMediaMapper {

    private const val KEY_ID = "extra_track_id"
    private const val KEY_TITLE = "extra_track_title"
    private const val KEY_ARTIST = "extra_track_artist"
    private const val KEY_ALBUM = "extra_track_album"
    private const val KEY_DURATION_MS = "extra_track_duration_ms"
    private const val KEY_MEDIA_URI = "extra_track_media_uri"
    private const val KEY_ARTWORK_URI = "extra_track_artwork_uri"
    private const val KEY_SOURCE_TYPE = "extra_track_source_type"
    private const val KEY_IS_FAVORITE = "extra_track_is_favorite"
    private const val KEY_DATE_ADDED = "extra_track_date_added"
    private const val KEY_LOCAL_FILE_PATH = "extra_track_local_file_path"
    private const val KEY_DOWNLOAD_STATUS = "extra_track_download_status"
    private const val KEY_DOWNLOAD_PROGRESS = "extra_track_download_progress"
    private const val KEY_FILE_SIZE_BYTES = "extra_track_file_size_bytes"
    private const val KEY_DOWNLOADED_BYTES = "extra_track_downloaded_bytes"
    private const val KEY_TOTAL_BYTES = "extra_track_total_bytes"

    fun resolvePlayableUri(track: Track): String {
        val localPath = track.localFilePath
        if (!localPath.isNullOrBlank()) {
            val offlineFile = File(localPath)
            if (offlineFile.exists() && offlineFile.length() > 0L) {
                return Uri.fromFile(offlineFile)?.toString() ?: offlineFile.toURI().toString()
            }
        }
        return track.mediaUri
    }

    fun hasValidOfflineFile(track: Track): Boolean {
        val localPath = track.localFilePath ?: return false
        if (localPath.isBlank()) return false
        val offlineFile = File(localPath)
        return offlineFile.exists() && offlineFile.length() > 0L
    }

    fun toBundle(track: Track): Bundle {
        return Bundle().apply {
            putString(KEY_ID, track.id)
            putString(KEY_TITLE, track.title)
            putString(KEY_ARTIST, track.artist)
            putString(KEY_ALBUM, track.album)
            putLong(KEY_DURATION_MS, track.durationMs)
            putString(KEY_MEDIA_URI, track.mediaUri)
            putString(KEY_ARTWORK_URI, track.artworkUri)
            putString(KEY_SOURCE_TYPE, track.sourceType.name)
            putBoolean(KEY_IS_FAVORITE, track.isFavorite)
            putLong(KEY_DATE_ADDED, track.dateAdded)
            putString(KEY_LOCAL_FILE_PATH, track.localFilePath)
            putString(KEY_DOWNLOAD_STATUS, track.downloadStatus.name)
            putInt(KEY_DOWNLOAD_PROGRESS, track.downloadProgress)
            putLong(KEY_FILE_SIZE_BYTES, track.fileSizeBytes)
            putLong(KEY_DOWNLOADED_BYTES, track.downloadedBytes)
            putLong(KEY_TOTAL_BYTES, track.totalBytes)
        }
    }

    fun fromBundle(bundle: Bundle?): Track? {
        if (bundle == null) return null
        val id = bundle.getString(KEY_ID) ?: return null
        val mediaUri = bundle.getString(KEY_MEDIA_URI) ?: return null
        val sourceTypeName = bundle.getString(KEY_SOURCE_TYPE) ?: AudioSourceType.LOCAL.name
        val sourceType = runCatching { AudioSourceType.valueOf(sourceTypeName) }
            .getOrDefault(AudioSourceType.LOCAL)
        val downloadStatusName = bundle.getString(KEY_DOWNLOAD_STATUS) ?: DownloadStatus.NONE.name
        val downloadStatus = runCatching { DownloadStatus.valueOf(downloadStatusName) }
            .getOrDefault(DownloadStatus.NONE)

        return Track(
            id = id,
            title = bundle.getString(KEY_TITLE) ?: "Unknown Title",
            artist = bundle.getString(KEY_ARTIST) ?: "Unknown Artist",
            album = bundle.getString(KEY_ALBUM) ?: "",
            durationMs = bundle.getLong(KEY_DURATION_MS, 0L),
            mediaUri = mediaUri,
            artworkUri = bundle.getString(KEY_ARTWORK_URI),
            sourceType = sourceType,
            isFavorite = bundle.getBoolean(KEY_IS_FAVORITE, false),
            dateAdded = bundle.getLong(KEY_DATE_ADDED, 0L),
            localFilePath = bundle.getString(KEY_LOCAL_FILE_PATH),
            downloadStatus = downloadStatus,
            downloadProgress = bundle.getInt(KEY_DOWNLOAD_PROGRESS, 0),
            fileSizeBytes = bundle.getLong(KEY_FILE_SIZE_BYTES, 0L),
            downloadedBytes = bundle.getLong(KEY_DOWNLOADED_BYTES, 0L),
            totalBytes = bundle.getLong(KEY_TOTAL_BYTES, 0L)
        )
    }

    fun toMediaItem(
        track: Track,
        overrideStreamUri: String? = null,
        overrideMimeType: String? = null
    ): MediaItem {
        val extras = toBundle(track)
        val hasOffline = hasValidOfflineFile(track)
        val playableUri = if (!hasOffline && !overrideStreamUri.isNullOrBlank()) {
            overrideStreamUri
        } else {
            resolvePlayableUri(track)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(playableUri)
            .apply {
                if (!overrideMimeType.isNullOrBlank() && !hasOffline) {
                    setMimeType(overrideMimeType)
                }
            }
            .setMediaMetadata(metadata)
            .build()
    }

    fun fromMediaItem(mediaItem: MediaItem?): Track? {
        if (mediaItem == null) return null
        val fromExtras = fromBundle(mediaItem.mediaMetadata.extras)
        if (fromExtras != null) return fromExtras

        val title = mediaItem.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val mediaUri = mediaItem.localConfiguration?.uri?.toString() ?: ""
        return Track(
            id = mediaItem.mediaId.ifBlank { mediaUri },
            title = title,
            artist = mediaItem.mediaMetadata.artist?.toString() ?: "Unknown Artist",
            album = mediaItem.mediaMetadata.albumTitle?.toString() ?: "",
            durationMs = 0L,
            mediaUri = mediaUri,
            artworkUri = mediaItem.mediaMetadata.artworkUri?.toString(),
            sourceType = AudioSourceType.LOCAL
        )
    }
}
