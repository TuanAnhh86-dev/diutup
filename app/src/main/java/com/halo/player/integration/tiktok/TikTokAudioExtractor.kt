package com.halo.player.integration.tiktok

import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ResolvedTikTokStream(
    val track: Track,
    val streamUrl: String,
    val audioExtension: String,
    val mimeType: String?
)

class TikTokExtractionException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Resolves full or shortened TikTok links (`vt.tiktok.com`, `vm.tiktok.com`, `tiktok.com/...`)
 * into playable and downloadable audio streams with metadata, caching, and dual-layer fallback.
 */
@Singleton
class TikTokAudioExtractor @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val jsonCodec = Json { ignoreUnknownKeys = true }
    private val cacheLock = Any()
    private val streamCache = ConcurrentHashMap<String, CachedTikTokEntry>()
    private val inFlightExtractions = ConcurrentHashMap<String, Deferred<CachedTikTokEntry>>()
    private val extractionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun resolveStream(
        rawUrlOrText: String,
        forceRefresh: Boolean = false
    ): ResolvedTikTokStream = withContext(Dispatchers.IO) {
        val initialUrl = TikTokUrlParser.extractTikTokUrl(rawUrlOrText)
            ?: throw TikTokExtractionException("Liên kết TikTok không hợp lệ")

        val canonicalUrl = resolveCanonicalUrl(initialUrl)
        val videoId = TikTokUrlParser.extractVideoId(canonicalUrl)
        val trackId = TikTokUrlParser.buildTrackId(canonicalUrl, videoId)

        val entry = fetchOrReuseEntry(
            trackId = trackId,
            canonicalUrl = canonicalUrl,
            forceRefresh = forceRefresh
        )
        ResolvedTikTokStream(
            track = entry.track,
            streamUrl = entry.streamUrl,
            audioExtension = entry.audioExtension,
            mimeType = entry.mimeType
        )
    }

    suspend fun resolveTrack(rawUrlOrText: String, forceRefresh: Boolean = false): Track {
        return resolveStream(rawUrlOrText, forceRefresh = forceRefresh).track
    }

    suspend fun getPlayableAudioUrl(rawUrlOrText: String, forceRefresh: Boolean = false): String {
        return resolveStream(rawUrlOrText, forceRefresh = forceRefresh).streamUrl
    }

    fun invalidateCache(url: String) {
        val candidate = TikTokUrlParser.extractTikTokUrl(url) ?: return
        val key = TikTokUrlParser.buildTrackId(TikTokUrlParser.canonicalizeUrl(candidate))
        streamCache.remove(key)
    }

    fun invalidateAllCache() {
        streamCache.clear()
    }

    private suspend fun fetchOrReuseEntry(
        trackId: String,
        canonicalUrl: String,
        forceRefresh: Boolean
    ): CachedTikTokEntry {
        val deferred = synchronized(cacheLock) {
            if (forceRefresh) {
                streamCache.remove(trackId)
            } else {
                val cached = streamCache[trackId]
                if (cached != null && (System.currentTimeMillis() - cached.extractedAtMs) < STREAM_CACHE_TTL_MS) {
                    return cached
                }
                inFlightExtractions[trackId]?.takeIf { !it.isCompleted }?.let { existing ->
                    return@synchronized existing
                }
            }

            lateinit var newDeferred: Deferred<CachedTikTokEntry>
            newDeferred = extractionScope.async(start = CoroutineStart.LAZY) {
                try {
                    val extracted = extractTikTokAudio(trackId, canonicalUrl)
                    streamCache[trackId] = extracted
                    extracted
                } finally {
                    synchronized(cacheLock) {
                        inFlightExtractions.remove(trackId, newDeferred)
                    }
                }
            }
            inFlightExtractions[trackId] = newDeferred
            newDeferred
        }
        return deferred.await()
    }

    private fun resolveCanonicalUrl(url: String): String {
        if (!TikTokUrlParser.isShortUrl(url)) {
            return TikTokUrlParser.canonicalizeUrl(url)
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept-Language", ACCEPT_LANGUAGE)
            .get()
            .build()

        return runCatching {
            okHttpClient.newCall(req).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (TikTokUrlParser.extractVideoId(finalUrl) != null) {
                    return@use TikTokUrlParser.canonicalizeUrl(finalUrl)
                }
                val html = response.body?.string().orEmpty()
                val canonicalHref = CANONICAL_LINK_REGEX.find(html)?.groupValues?.getOrNull(1)
                if (!canonicalHref.isNullOrBlank() && TikTokUrlParser.isTikTokUrl(canonicalHref)) {
                    TikTokUrlParser.canonicalizeUrl(canonicalHref)
                } else {
                    TikTokUrlParser.canonicalizeUrl(finalUrl)
                }
            }
        }.getOrDefault(url)
    }

    private fun extractTikTokAudio(trackId: String, canonicalUrl: String): CachedTikTokEntry {
        var primaryError: Throwable? = null
        try {
            val htmlEntry = extractViaWebHtml(trackId, canonicalUrl)
            if (htmlEntry != null) return htmlEntry
        } catch (e: TikTokExtractionException) {
            throw e
        } catch (e: Exception) {
            primaryError = e
        }

        try {
            val apiEntry = extractViaTikwmApi(trackId, canonicalUrl)
            if (apiEntry != null) return apiEntry
        } catch (e: TikTokExtractionException) {
            throw e
        } catch (e: Exception) {
            if (primaryError == null) primaryError = e
        }

        throw TikTokExtractionException(
            "Không thể trích xuất âm thanh từ link TikTok này. Hãy kiểm tra lại liên kết hoặc thử lại sau.",
            primaryError
        )
    }

    private fun extractViaWebHtml(trackId: String, canonicalUrl: String): CachedTikTokEntry? {
        val request = Request.Builder()
            .url(canonicalUrl)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", ACCEPT_LANGUAGE)
            .get()
            .build()

        val html = okHttpClient.newCall(request).execute().use { response ->
            if (response.code == 404) {
                throw TikTokExtractionException("Video TikTok không tồn tại hoặc đã bị xóa")
            }
            if (!response.isSuccessful) return null
            response.body?.string().orEmpty()
        }

        val jsonPayload = REHYDRATION_SCRIPT_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null
        val root = runCatching { jsonCodec.parseToJsonElement(jsonPayload).jsonObject }.getOrNull() ?: return null
        val defaultScope = root["__DEFAULT_SCOPE__"]?.jsonObject ?: return null
        val videoDetail = defaultScope["webapp.video-detail"]?.jsonObject ?: return null

        val statusCode = videoDetail["statusCode"]?.jsonPrimitive?.intOrNull ?: 0
        if (statusCode != 0 && statusCode != 200) {
            throw mapTikTokStatusError(statusCode, videoDetail["statusMsg"]?.jsonPrimitive?.contentOrNull)
        }

        val itemStruct = videoDetail["itemInfo"]?.jsonObject?.get("itemStruct")?.jsonObject ?: return null
        val musicObj = itemStruct["music"]?.jsonObject
        val videoObj = itemStruct["video"]?.jsonObject
        val authorObj = itemStruct["author"]?.jsonObject

        val musicPlayUrl = musicObj?.get("playUrl")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
        val videoPlayUrl = videoObj?.get("playAddr")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: videoObj?.get("downloadAddr")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: extractFirstBitrateUrl(videoObj?.get("bitrateInfo")?.jsonArray)

        val streamUrl = musicPlayUrl ?: videoPlayUrl ?: return null

        val desc = itemStruct["desc"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val musicTitle = musicObj?.get("title")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = when {
            desc.isNotBlank() -> desc
            musicTitle.isNotBlank() -> musicTitle
            else -> "TikTok Audio"
        }

        val authorNick = authorObj?.get("nickname")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val authorUnique = authorObj?.get("uniqueId")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val musicAuthor = musicObj?.get("authorName")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val artist = when {
            authorNick.isNotBlank() -> authorNick
            musicAuthor.isNotBlank() -> musicAuthor
            authorUnique.isNotBlank() -> "@$authorUnique"
            else -> "TikTok"
        }

        val cover = videoObj?.get("originCover")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: videoObj?.get("cover")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: musicObj?.get("coverLarge")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: musicObj?.get("coverMedium")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }

        val durationSec = videoObj?.get("duration")?.jsonPrimitive?.longOrNull
            ?: musicObj?.get("duration")?.jsonPrimitive?.longOrNull
            ?: 0L
        val durationMs = (durationSec * 1000L).coerceAtLeast(0L)

        val (ext, mime) = inferStreamFormat(streamUrl, defaultToMp3 = musicPlayUrl != null && !streamUrl.contains("mime_type=video_mp4", ignoreCase = true))

        val track = Track(
            id = trackId,
            title = title,
            artist = artist,
            album = "TikTok Audio",
            durationMs = durationMs,
            mediaUri = canonicalUrl,
            artworkUri = cover,
            sourceType = AudioSourceType.TIKTOK,
            dateAdded = System.currentTimeMillis()
        )
        return CachedTikTokEntry(
            track = track,
            streamUrl = streamUrl,
            audioExtension = ext,
            mimeType = mime,
            extractedAtMs = System.currentTimeMillis()
        )
    }

    private fun extractViaTikwmApi(trackId: String, canonicalUrl: String): CachedTikTokEntry? {
        val encodedUrl = URLEncoder.encode(canonicalUrl, "UTF-8")
        val apiUrl = "https://www.tikwm.com/api/?url=$encodedUrl&hd=1"
        val request = Request.Builder()
            .url(apiUrl)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val root = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("TikTok API HTTP ${response.code}")
            }
            val bodyStr = response.body?.string().orEmpty()
            if (bodyStr.isBlank()) return null
            jsonCodec.parseToJsonElement(bodyStr).jsonObject
        }

        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 0) {
            val msg = root["msg"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (msg.contains("private", ignoreCase = true) ||
                msg.contains("not exist", ignoreCase = true) ||
                msg.contains("deleted", ignoreCase = true) ||
                msg.contains("url", ignoreCase = true)
            ) {
                throw TikTokExtractionException("Không tìm thấy video TikTok hoặc video ở chế độ riêng tư")
            }
            return null
        }

        val data = root["data"]?.jsonObject ?: return null
        val musicInfo = data["music_info"]?.jsonObject
        val authorObj = data["author"]?.jsonObject

        val musicUrl = data["music"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: musicInfo?.get("play")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
        val videoUrl = data["play"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: data["hdplay"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }

        val streamUrl = musicUrl ?: videoUrl
            ?: throw TikTokExtractionException("Video TikTok này không có luồng âm thanh khả dụng")

        val rawTitle = data["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val musicTitle = musicInfo?.get("title")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = when {
            rawTitle.isNotBlank() -> rawTitle
            musicTitle.isNotBlank() -> musicTitle
            else -> "TikTok Audio"
        }

        val authorNick = authorObj?.get("nickname")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val authorUnique = authorObj?.get("unique_id")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val musicAuthor = musicInfo?.get("author")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val artist = when {
            authorNick.isNotBlank() -> authorNick
            musicAuthor.isNotBlank() -> musicAuthor
            authorUnique.isNotBlank() -> "@$authorUnique"
            else -> "TikTok"
        }

        val cover = data["origin_cover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: data["cover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: musicInfo?.get("cover")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }

        val durationSec = data["duration"]?.jsonPrimitive?.longOrNull
            ?: musicInfo?.get("duration")?.jsonPrimitive?.longOrNull
            ?: 0L
        val durationMs = (durationSec * 1000L).coerceAtLeast(0L)

        val (ext, mime) = inferStreamFormat(streamUrl, defaultToMp3 = musicUrl != null)

        val track = Track(
            id = trackId,
            title = title,
            artist = artist,
            album = "TikTok Audio",
            durationMs = durationMs,
            mediaUri = canonicalUrl,
            artworkUri = cover,
            sourceType = AudioSourceType.TIKTOK,
            dateAdded = System.currentTimeMillis()
        )
        return CachedTikTokEntry(
            track = track,
            streamUrl = streamUrl,
            audioExtension = ext,
            mimeType = mime,
            extractedAtMs = System.currentTimeMillis()
        )
    }

    private fun extractFirstBitrateUrl(bitrateInfo: JsonArray?): String? {
        if (bitrateInfo == null) return null
        for (entry in bitrateInfo) {
            val urls = entry.jsonObject["PlayAddr"]?.jsonObject?.get("UrlList")?.jsonArray ?: continue
            val first = urls.firstOrNull()?.jsonPrimitive?.contentOrNull
            if (!first.isNullOrBlank() && first.startsWith("http")) return first
        }
        return null
    }

    private fun inferStreamFormat(url: String, defaultToMp3: Boolean): Pair<String, String> {
        val lower = url.lowercase()
        return when {
            lower.contains("mime_type=audio_mpeg") || lower.contains(".mp3") -> "mp3" to "audio/mpeg"
            lower.contains("mime_type=audio_mp4") || lower.contains(".m4a") -> "m4a" to "audio/mp4"
            lower.contains("mime_type=video_mp4") || lower.contains(".mp4") -> "mp4" to "video/mp4"
            defaultToMp3 -> "mp3" to "audio/mpeg"
            else -> "m4a" to "audio/mp4"
        }
    }

    private fun mapTikTokStatusError(statusCode: Int, statusMsg: String?): TikTokExtractionException {
        val message = when (statusCode) {
            10204, 10216, 10222 -> "Video TikTok này đang ở chế độ riêng tư hoặc không thể truy cập"
            10217, 10221 -> "Video TikTok không tồn tại hoặc đã bị xóa"
            else -> statusMsg?.takeIf { it.isNotBlank() }
                ?: "Không thể truy cập video TikTok này (mã $statusCode)"
        }
        return TikTokExtractionException(message)
    }

    private data class CachedTikTokEntry(
        val track: Track,
        val streamUrl: String,
        val audioExtension: String,
        val mimeType: String?,
        val extractedAtMs: Long
    )

    companion object {
        const val TIKTOK_REFERER = "https://www.tiktok.com/"
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val ACCEPT_LANGUAGE = "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7"
        private const val STREAM_CACHE_TTL_MS = 15 * 60 * 1000L

        private val REHYDRATION_SCRIPT_REGEX =
            Regex("<script id=\"__UNIVERSAL_DATA_FOR_REHYDRATION__\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
        private val CANONICAL_LINK_REGEX =
            Regex("<link[^>]+rel=[\"']canonical[\"'][^>]+href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    }
}
