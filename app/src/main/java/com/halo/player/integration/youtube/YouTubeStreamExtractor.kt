package com.halo.player.integration.youtube

import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ResolvedYouTubeStream(
    val videoId: String,
    val streamUrl: String,
    val track: Track,
    val relatedTracks: List<Track> = emptyList(),
    val extractedAtMs: Long = System.currentTimeMillis()
)

@Singleton
class YouTubeStreamExtractor @Inject constructor(
    private val downloader: OkHttpDownloader
) {
    private val streamCache = ConcurrentHashMap<String, ResolvedYouTubeStream>()

    init {
        ensureNewPipeInitialized()
    }

    private fun ensureNewPipeInitialized() {
        try {
            if (NewPipe.getDownloader() == null) {
                NewPipe.init(downloader)
            }
        } catch (_: Exception) {
            try {
                NewPipe.init(downloader)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun resolveStream(
        urlOrId: String,
        forceRefresh: Boolean = false
    ): ResolvedYouTubeStream = withContext(Dispatchers.IO) {
        ensureNewPipeInitialized()

        val videoId = YouTubeUrlParser.extractVideoId(urlOrId)
            ?: throw IllegalArgumentException("URL hoặc ID YouTube không hợp lệ: $urlOrId")

        if (!forceRefresh) {
            val cached = streamCache[videoId]
            if (cached != null && (System.currentTimeMillis() - cached.extractedAtMs) < STREAM_CACHE_TTL_MS) {
                return@withContext cached
            }
        } else {
            streamCache.remove(videoId)
        }

        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)

        val streamUrl = selectBestAudioUrl(streamInfo)
            ?: throw IOException("Không tìm thấy luồng âm thanh khả dụng cho video: $videoId")

        val artworkUrl = streamInfo.thumbnails
            .orEmpty()
            .maxByOrNull { it.width * it.height }
            ?.url
            ?.takeIf { it.isNotBlank() }
            ?: YouTubeUrlParser.getThumbnailUrl(videoId)

        val title = streamInfo.name?.takeIf { it.isNotBlank() } ?: "YouTube Audio ($videoId)"
        val artist = streamInfo.uploaderName?.takeIf { it.isNotBlank() } ?: "YouTube"
        val durationMs = if (streamInfo.duration > 0L) streamInfo.duration * 1000L else 0L

        val track = Track(
            id = videoId,
            title = title,
            artist = artist,
            album = "YouTube Audio",
            durationMs = durationMs,
            mediaUri = watchUrl,
            artworkUri = artworkUrl,
            sourceType = AudioSourceType.YOUTUBE,
            dateAdded = System.currentTimeMillis()
        )

        val relatedTracks = streamInfo.relatedItems
            .orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { item ->
                val relUrl = item.url.orEmpty()
                val relId = YouTubeUrlParser.extractVideoId(relUrl) ?: return@mapNotNull null
                if (relId == videoId) return@mapNotNull null

                val relThumb = item.thumbnails
                    .orEmpty()
                    .maxByOrNull { it.width * it.height }
                    ?.url
                    ?.takeIf { it.isNotBlank() }
                    ?: YouTubeUrlParser.getThumbnailUrl(relId)

                Track(
                    id = relId,
                    title = item.name?.takeIf { it.isNotBlank() } ?: "YouTube Track",
                    artist = item.uploaderName?.takeIf { it.isNotBlank() } ?: "YouTube",
                    album = "YouTube Related",
                    durationMs = if (item.duration > 0L) item.duration * 1000L else 0L,
                    mediaUri = "https://www.youtube.com/watch?v=$relId",
                    artworkUri = relThumb,
                    sourceType = AudioSourceType.YOUTUBE,
                    dateAdded = System.currentTimeMillis()
                )
            }
            .distinctBy { it.id }
            .take(MAX_RELATED_TRACKS)

        val resolved = ResolvedYouTubeStream(
            videoId = videoId,
            streamUrl = streamUrl,
            track = track,
            relatedTracks = relatedTracks,
            extractedAtMs = System.currentTimeMillis()
        )
        streamCache[videoId] = resolved
        resolved
    }

    suspend fun resolveTrack(
        urlOrId: String,
        forceRefresh: Boolean = false
    ): Track? {
        return try {
            resolveStream(urlOrId, forceRefresh).track
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun getPlayableAudioUrl(
        urlOrId: String,
        forceRefresh: Boolean = false
    ): String {
        return resolveStream(urlOrId, forceRefresh).streamUrl
    }

    fun getCachedStream(urlOrId: String): ResolvedYouTubeStream? {
        val videoId = YouTubeUrlParser.extractVideoId(urlOrId) ?: return null
        val cached = streamCache[videoId] ?: return null
        return if ((System.currentTimeMillis() - cached.extractedAtMs) < STREAM_CACHE_TTL_MS) {
            cached
        } else {
            streamCache.remove(videoId)
            null
        }
    }

    fun invalidateCache(urlOrId: String) {
        val videoId = YouTubeUrlParser.extractVideoId(urlOrId)
        if (videoId != null) {
            streamCache.remove(videoId)
        }
    }

    suspend fun searchYouTube(query: String): List<YouTubeItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        ensureNewPipeInitialized()

        try {
            val youtube = ServiceList.YouTube
            val queryHandler = youtube.searchQHFactory.fromQuery(query.trim())
            val searchInfo = SearchInfo.getInfo(youtube, queryHandler)

            searchInfo.relatedItems
                .orEmpty()
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { item ->
                    val videoId = YouTubeUrlParser.extractVideoId(item.url.orEmpty()) ?: return@mapNotNull null
                    val thumb = item.thumbnails
                        .orEmpty()
                        .maxByOrNull { it.width * it.height }
                        ?.url
                        ?.takeIf { it.isNotBlank() }
                        ?: YouTubeUrlParser.getThumbnailUrl(videoId)
                    val durationText = formatSeconds(item.duration)
                    YouTubeItem(
                        videoId = videoId,
                        title = item.name?.takeIf { it.isNotBlank() } ?: "YouTube Video",
                        channelTitle = item.uploaderName?.takeIf { it.isNotBlank() } ?: "YouTube",
                        thumbnailUrl = thumb,
                        description = if (durationText.isNotBlank()) "Thời lượng: $durationText" else ""
                    )
                }
                .distinctBy { it.videoId }
                .take(MAX_SEARCH_RESULTS)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private fun selectBestAudioUrl(streamInfo: StreamInfo): String? {
        val audioStreams = streamInfo.audioStreams
            .orEmpty()
            .filter { stream ->
                val url = stream.content
                !url.isNullOrBlank() && (url.startsWith("https://") || url.startsWith("http://"))
            }

        val bestAudio = audioStreams
            .sortedWith(
                compareByDescending<AudioStream> { formatPriority(it.format) }
                    .thenByDescending { it.averageBitrate }
                    .thenByDescending { it.bitrate }
            )
            .firstOrNull()

        if (bestAudio != null) {
            return bestAudio.content
        }

        return streamInfo.videoStreams
            .orEmpty()
            .firstOrNull { !it.content.isNullOrBlank() }
            ?.content
    }

    private fun formatPriority(format: MediaFormat?): Int = when (format) {
        MediaFormat.WEBMA_OPUS, MediaFormat.OPUS -> 3
        MediaFormat.M4A -> 2
        MediaFormat.MP3, MediaFormat.WEBMA -> 1
        else -> 0
    }

    private fun formatSeconds(seconds: Long): String {
        if (seconds <= 0L) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, m, s)
        } else {
            String.format("%02d:%02d", m, s)
        }
    }

    companion object {
        private const val STREAM_CACHE_TTL_MS = 4 * 60 * 60 * 1000L // 4 hours
        private const val MAX_RELATED_TRACKS = 15
        private const val MAX_SEARCH_RESULTS = 20
    }
}
