package com.halo.player.playback.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track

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
        }
    }

    fun fromBundle(bundle: Bundle?): Track? {
        if (bundle == null) return null
        val id = bundle.getString(KEY_ID) ?: return null
        val mediaUri = bundle.getString(KEY_MEDIA_URI) ?: return null
        val sourceTypeName = bundle.getString(KEY_SOURCE_TYPE) ?: AudioSourceType.LOCAL.name
        val sourceType = runCatching { AudioSourceType.valueOf(sourceTypeName) }
            .getOrDefault(AudioSourceType.LOCAL)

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
            dateAdded = bundle.getLong(KEY_DATE_ADDED, 0L)
        )
    }

    fun toMediaItem(track: Track): MediaItem {
        val extras = toBundle(track)
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(track.mediaUri)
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
