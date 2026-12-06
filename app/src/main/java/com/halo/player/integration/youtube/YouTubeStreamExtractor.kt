package com.halo.player.integration.youtube

import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class ResolvedYouTubeStream(
    val videoId: String,
    val streamUrl: String,
    val audioExtension: String = "m4a",
    val mimeType: String? = null,
    val track: Track,
    val relatedTracks: List<Track> = emptyList(),
    val extractedAtMs: Long = System.currentTimeMillis()
)

data class ResolvedYouTubePlaylist(
    val playlistId: String,
    val title: String,
    val tracks: List<Track>
)

class YouTubeBlockedException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

@Singleton
class YouTubeStreamExtractor internal constructor(
    private val downloader: OkHttpDownloader,
    private val videoFetcher: (suspend (String) -> CachedYouTubeVideo)? = null,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    @Inject
    constructor(downloader: OkHttpDownloader) : this(
        downloader = downloader,
        videoFetcher = null,
        clockMs = System::currentTimeMillis
    )

    private val streamCache = ConcurrentHashMap<String, CachedYouTubeVideo>()
    private val inFlightExtractions = ConcurrentHashMap<String, Deferred<CachedYouTubeVideo>>()
    private val extractionLock = Any()
    private val extractionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        if (videoFetcher == null) {
            ensureNewPipeInitialized()
        }
    }

    private fun ensureNewPipeInitialized() {
        try {
            val loc = Localization("vi", "VN")
            val country = ContentCountry("VN")
            if (NewPipe.getDownloader() == null) {
                NewPipe.init(downloader, loc, country)
            } else {
                NewPipe.setupLocalization(loc, country)
            }
            YoutubeParsingHelper.setConsentAccepted(true)
        } catch (_: Exception) {
            try {
                NewPipe.init(downloader, Localization("vi", "VN"), ContentCountry("VN"))
                YoutubeParsingHelper.setConsentAccepted(true)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun resolveStream(
        urlOrId: String,
        forceRefresh: Boolean = false,
        audioQuality: AudioQuality = AudioQuality.MEDIUM_128K
    ): ResolvedYouTubeStream = withContext(Dispatchers.IO) {
        val videoId = YouTubeUrlParser.extractVideoId(urlOrId)
            ?: throw IllegalArgumentException("URL hoặc ID YouTube không hợp lệ: $urlOrId")

        val entry = fetchOrReuseVideoEntry(videoId, forceRefresh)
        buildResolvedStream(entry, audioQuality)
    }

    private suspend fun fetchOrReuseVideoEntry(
        videoId: String,
        forceRefresh: Boolean
    ): CachedYouTubeVideo {
        val deferred = synchronized(extractionLock) {
            if (forceRefresh) {
                streamCache.remove(videoId)
            } else {
                getValidCachedVideo(videoId)?.let { return it }
                inFlightExtractions[videoId]?.takeIf { !it.isCompleted }?.let { existing ->
                    return@synchronized existing
                }
            }

            lateinit var newDeferred: Deferred<CachedYouTubeVideo>
            newDeferred = extractionScope.async(start = CoroutineStart.LAZY) {
                try {
                    val extracted = videoFetcher?.invoke(videoId) ?: extractVideoFromYouTube(videoId)
                    streamCache[videoId] = extracted
                    extracted
                } finally {
                    synchronized(extractionLock) {
                        inFlightExtractions.remove(videoId, newDeferred)
                    }
                }
            }
            inFlightExtractions[videoId] = newDeferred
            newDeferred
        }
        return deferred.await()
    }

    private fun extractVideoFromYouTube(videoId: String): CachedYouTubeVideo {
        ensureNewPipeInitialized()
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val streamInfo = try {
            StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        } catch (e: Exception) {
            throw classifyExtractionError(e)
        }

        val candidates = collectAudioCandidates(streamInfo)
        if (candidates.isEmpty()) {
            throw IOException("Không tìm thấy luồng âm thanh khả dụng cho video: $videoId")
        }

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
            dateAdded = clockMs()
        )

        val relatedTracks = streamInfo.relatedItems
            .orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { item -> streamInfoItemToTrack(item, albumLabel = "YouTube Related", excludeId = videoId) }
            .distinctBy { it.id }
            .take(MAX_RELATED_TRACKS)

        return CachedYouTubeVideo(
            videoId = videoId,
            track = track,
            relatedTracks = relatedTracks,
            audioCandidates = candidates,
            extractedAtMs = clockMs()
        )
    }

    private fun buildResolvedStream(
        entry: CachedYouTubeVideo,
        audioQuality: AudioQuality
    ): ResolvedYouTubeStream {
        val selectedAudio = pickBestAudioCandidate(entry.audioCandidates, audioQuality)
            ?: throw IOException("Không tìm thấy luồng âm thanh khả dụng cho video: ${entry.videoId}")

        return ResolvedYouTubeStream(
            videoId = entry.videoId,
            streamUrl = selectedAudio.url,
            audioExtension = selectedAudio.extension,
            mimeType = selectedAudio.mimeType,
            track = entry.track,
            relatedTracks = entry.relatedTracks,
            extractedAtMs = entry.extractedAtMs
        )
    }

    private fun getValidCachedVideo(videoId: String): CachedYouTubeVideo? {
        val cached = streamCache[videoId] ?: return null
        return if ((clockMs() - cached.extractedAtMs) < STREAM_CACHE_TTL_MS) {
            cached
        } else {
            streamCache.remove(videoId, cached)
            null
        }
    }

    suspend fun resolveTrack(
        urlOrId: String,
        forceRefresh: Boolean = false,
        audioQuality: AudioQuality = AudioQuality.MEDIUM_128K
    ): Track? {
        return try {
            resolveStream(urlOrId, forceRefresh, audioQuality).track
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getPlayableAudioUrl(
        urlOrId: String,
        forceRefresh: Boolean = false,
        audioQuality: AudioQuality = AudioQuality.MEDIUM_128K
    ): String {
        return resolveStream(urlOrId, forceRefresh, audioQuality).streamUrl
    }

    suspend fun resolvePlaylist(playlistUrl: String): List<Track> {
        return resolvePlaylistWithInfo(playlistUrl).tracks
    }

    suspend fun resolvePlaylistWithInfo(playlistUrl: String): ResolvedYouTubePlaylist =
        withContext(Dispatchers.IO) {
            ensureNewPipeInitialized()

            val playlistId = YouTubeUrlParser.extractPlaylistId(playlistUrl)
                ?: throw IllegalArgumentException("URL Playlist YouTube không hợp lệ: $playlistUrl")
            val normalizedUrl = YouTubeUrlParser.normalizePlaylistUrl(playlistUrl) ?: playlistUrl

            val info = try {
                PlaylistInfo.getInfo(ServiceList.YouTube, normalizedUrl)
            } catch (e: Exception) {
                throw classifyExtractionError(e)
            }
            val tracks = mutableListOf<Track>()

            info.relatedItems
                .orEmpty()
                .filterIsInstance<StreamInfoItem>()
                .mapNotNullTo(tracks) { streamInfoItemToTrack(it, albumLabel = info.name ?: "YouTube Playlist") }

            var nextPage = info.nextPage
            var pageCount = 0
            while (nextPage != null && tracks.size < MAX_PLAYLIST_TRACKS && pageCount < 3) {
                pageCount += 1
                val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, info.url, nextPage)
                more.items
                    .orEmpty()
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNullTo(tracks) { streamInfoItemToTrack(it, albumLabel = info.name ?: "YouTube Playlist") }
                nextPage = if (more.hasNextPage()) more.nextPage else null
            }

            ResolvedYouTubePlaylist(
                playlistId = playlistId,
                title = info.name?.takeIf { it.isNotBlank() } ?: "YouTube Playlist ($playlistId)",
                tracks = tracks.distinctBy { it.id }.take(MAX_PLAYLIST_TRACKS)
            )
        }

    fun getCachedStream(
        urlOrId: String,
        audioQuality: AudioQuality = AudioQuality.MEDIUM_128K
    ): ResolvedYouTubeStream? {
        val videoId = YouTubeUrlParser.extractVideoId(urlOrId) ?: return null
        val cached = getValidCachedVideo(videoId) ?: return null
        return runCatching { buildResolvedStream(cached, audioQuality) }.getOrNull()
    }

    fun invalidateCache(urlOrId: String) {
        val videoId = YouTubeUrlParser.extractVideoId(urlOrId) ?: return
        synchronized(extractionLock) {
            streamCache.remove(videoId)
            inFlightExtractions.remove(videoId)
        }
    }

    fun invalidateAllCache() {
        synchronized(extractionLock) {
            streamCache.clear()
            inFlightExtractions.clear()
        }
    }

    suspend fun searchYouTube(query: String): List<YouTubeItem> {
        return try {
            searchYouTubeOrThrow(query)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchYouTubeOrThrow(query: String): List<YouTubeItem> = withContext(Dispatchers.IO) {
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
            throw classifyExtractionError(e)
        }
    }

    private fun classifyExtractionError(error: Throwable): Exception {
        val rawMsg = buildString {
            var current: Throwable? = error
            while (current != null) {
                append(current.message.orEmpty()).append(' ')
                current = current.cause
            }
        }
        val isBotOrLoginBlocked = error is ReCaptchaException ||
            rawMsg.contains("LOGIN_REQUIRED", ignoreCase = true) ||
            rawMsg.contains("Sign in to confirm", ignoreCase = true) ||
            rawMsg.contains("not a bot", ignoreCase = true) ||
            rawMsg.contains("reCaptcha", ignoreCase = true) ||
            rawMsg.contains("HTTP 429", ignoreCase = true) ||
            rawMsg.contains("Too Many Requests", ignoreCase = true)

        val isHttp403 = rawMsg.contains("HTTP 403", ignoreCase = true) ||
            rawMsg.contains("response code 403", ignoreCase = true) ||
            rawMsg.contains("403 Forbidden", ignoreCase = true)

        val isInvalidPlayerResponse = rawMsg.contains("player response is not valid", ignoreCase = true) ||
            rawMsg.contains("VISIONOS", ignoreCase = true)

        return when {
            isBotOrLoginBlocked -> YouTubeBlockedException(
                "YouTube đang yêu cầu xác minh từ mạng hiện tại. Hãy đăng nhập tài khoản YouTube, chuyển sang Wi-Fi hoặc thử lại sau.",
                error
            )
            isInvalidPlayerResponse -> IOException(
                "Phản hồi luồng phát YouTube không hợp lệ từ mạng hiện tại. Hãy nhấn Thử lại hoặc đổi kết nối mạng.",
                error
            )
            error is ContentNotAvailableException -> IOException(
                "Video không khả dụng hoặc bị giới hạn truy cập trên YouTube.",
                error
            )
            isHttp403 -> IOException(
                "Không thể truy cập luồng phát lúc này. Hãy nhấn Thử lại hoặc đổi kết nối mạng.",
                error
            )
            error is Exception -> error
            else -> IOException(error.localizedMessage ?: "Không thể trích xuất dữ liệu từ YouTube", error)
        }
    }

    private fun streamInfoItemToTrack(
        item: StreamInfoItem,
        albumLabel: String,
        excludeId: String? = null
    ): Track? {
        val videoId = YouTubeUrlParser.extractVideoId(item.url.orEmpty()) ?: return null
        if (excludeId != null && videoId == excludeId) return null

        val thumb = item.thumbnails
            .orEmpty()
            .maxByOrNull { it.width * it.height }
            ?.url
            ?.takeIf { it.isNotBlank() }
            ?: YouTubeUrlParser.getThumbnailUrl(videoId)

        return Track(
            id = videoId,
            title = item.name?.takeIf { it.isNotBlank() } ?: "YouTube Track",
            artist = item.uploaderName?.takeIf { it.isNotBlank() } ?: "YouTube",
            album = albumLabel,
            durationMs = if (item.duration > 0L) item.duration * 1000L else 0L,
            mediaUri = "https://www.youtube.com/watch?v=$videoId",
            artworkUri = thumb,
            sourceType = AudioSourceType.YOUTUBE,
            dateAdded = System.currentTimeMillis()
        )
    }

    private fun collectAudioCandidates(streamInfo: StreamInfo): List<AudioStreamCandidate> {
        val validUrlStreams = streamInfo.audioStreams
            .orEmpty()
            .filter { stream ->
                val url = stream.content
                stream.isUrl &&
                    !url.isNullOrBlank() &&
                    (url.startsWith("https://") || url.startsWith("http://"))
            }

        val progressiveStreams = validUrlStreams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }.ifEmpty { validUrlStreams }

        return progressiveStreams.map { stream ->
            val format = stream.format
            AudioStreamCandidate(
                url = stream.content,
                isOpus = format == MediaFormat.WEBMA_OPUS || format == MediaFormat.OPUS,
                isM4a = format == MediaFormat.M4A,
                kbps = estimateKbps(stream),
                extension = formatExtension(format),
                mimeType = format?.mimeType
            )
        }
    }

    private fun estimateKbps(stream: AudioStream): Int {
        return when {
            stream.averageBitrate > 0 -> stream.averageBitrate
            stream.bitrate > 1000 -> stream.bitrate / 1000
            stream.bitrate > 0 -> stream.bitrate
            else -> 128
        }
    }

    private fun formatExtension(format: MediaFormat?): String = when (format) {
        MediaFormat.M4A -> "m4a"
        MediaFormat.OPUS -> "opus"
        MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA -> "webm"
        MediaFormat.MP3 -> "mp3"
        else -> "m4a"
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
        private const val MAX_PLAYLIST_TRACKS = 100
        private const val ULTRA_LIGHT_MIN_KBPS = 48

        internal data class CachedYouTubeVideo(
            val videoId: String,
            val track: Track,
            val relatedTracks: List<Track>,
            val audioCandidates: List<AudioStreamCandidate>,
            val extractedAtMs: Long
        )

        internal data class AudioStreamCandidate(
            val url: String,
            val isOpus: Boolean,
            val isM4a: Boolean,
            val kbps: Int,
            val extension: String,
            val mimeType: String? = null
        )

        /**
         * Selects the optimal audio-only stream without ever picking video streams.
         * For ULTRA_LIGHT: prefers Opus >= 48kbps with the lowest bitrate (~1.2-1.8 MB/song).
         */
        internal fun pickBestAudioCandidate(
            audioCandidates: List<AudioStreamCandidate>,
            audioQuality: AudioQuality
        ): AudioStreamCandidate? {
            if (audioCandidates.isEmpty()) return null
            return when (audioQuality) {
                AudioQuality.ULTRA_LIGHT -> {
                    val eligible = audioCandidates.filter { it.kbps >= ULTRA_LIGHT_MIN_KBPS }
                        .ifEmpty { audioCandidates }
                    eligible.sortedWith(
                        compareByDescending<AudioStreamCandidate> { it.isOpus }
                            .thenBy { it.kbps }
                            .thenByDescending { it.isM4a }
                    ).firstOrNull()
                }
                AudioQuality.MEDIUM_128K -> {
                    audioCandidates.sortedWith(
                        compareBy<AudioStreamCandidate> { abs(it.kbps - 128) }
                            .thenByDescending { it.isM4a || it.isOpus }
                    ).firstOrNull()
                }
                AudioQuality.HIGH_BEST -> {
                    audioCandidates.sortedWith(
                        compareByDescending<AudioStreamCandidate> { it.isM4a || it.isOpus }
                            .thenByDescending { it.kbps }
                    ).firstOrNull()
                }
            }
        }
    }
}
