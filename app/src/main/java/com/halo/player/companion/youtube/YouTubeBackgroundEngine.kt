package com.halo.player.companion.youtube

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.halo.player.playback.service.HaloPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.regex.Pattern

data class YouTubeTrackItem(
    val videoId: String,
    val title: String,
    val artist: String = "YouTube",
    val artworkUrl: String = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
)

object YouTubeBackgroundEngine {

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _isEngineEnabled = MutableStateFlow(true)
    val isEngineEnabled: StateFlow<Boolean> = _isEngineEnabled.asStateFlow()

    private val _isAutoSkipAds = MutableStateFlow(true)
    val isAutoSkipAds: StateFlow<Boolean> = _isAutoSkipAds.asStateFlow()

    private val _isBackgroundPlayEnabled = MutableStateFlow(true)
    val isBackgroundPlayEnabled: StateFlow<Boolean> = _isBackgroundPlayEnabled.asStateFlow()

    private val _isOledBlackScreenEnabled = MutableStateFlow(false)
    val isOledBlackScreenEnabled: StateFlow<Boolean> = _isOledBlackScreenEnabled.asStateFlow()

    private val _skippedAdsCount = MutableStateFlow(0)
    val skippedAdsCount: StateFlow<Int> = _skippedAdsCount.asStateFlow()

    private val _currentTitle = MutableStateFlow<String?>("Sẵn sàng đồng hành")
    val currentTitle: StateFlow<String?> = _currentTitle.asStateFlow()

    private val _currentArtist = MutableStateFlow<String?>("YouTube")
    val currentArtist: StateFlow<String?> = _currentArtist.asStateFlow()

    private val _currentArtworkUri = MutableStateFlow<String?>(null)
    val currentArtworkUri: StateFlow<String?> = _currentArtworkUri.asStateFlow()

    private val _currentVideoId = MutableStateFlow<String?>(null)
    val currentVideoId: StateFlow<String?> = _currentVideoId.asStateFlow()

    private val _isBackgroundPlaying = MutableStateFlow(false)
    val isBackgroundPlaying: StateFlow<Boolean> = _isBackgroundPlaying.asStateFlow()

    private val _isUserInYouTube = MutableStateFlow(false)
    val isUserInYouTube: StateFlow<Boolean> = _isUserInYouTube.asStateFlow()

    // Tiến trình phát hiện tại và tổng thời lượng (tính bằng giây)
    private val _currentTimeSeconds = MutableStateFlow(0)
    val currentTimeSeconds: StateFlow<Int> = _currentTimeSeconds.asStateFlow()

    private val _durationSeconds = MutableStateFlow(0)
    val durationSeconds: StateFlow<Int> = _durationSeconds.asStateFlow()

    // Hàng đợi phát bài tiếp theo (Auto-Next Queue) & Lịch sử bài đã nghe (History)
    private val nextQueue = CopyOnWriteArrayList<YouTubeTrackItem>()
    private val historyList = CopyOnWriteArrayList<YouTubeTrackItem>()
    private val relatedTracksCache = java.util.concurrent.ConcurrentHashMap<String, List<YouTubeTrackItem>>()

    private val YT_VIDEO_ID_REGEX = Pattern.compile("vi/([a-zA-Z0-9_-]{11})/")
    private val PAIRED_VIDEO_REGEX = Pattern.compile("\"videoRenderer\":\\{\"videoId\":\"([a-zA-Z0-9_-]{11})\".*?\"title\":\\{\"runs\":\\[\\{\"text\":\"([^\"]+)\"\\}", Pattern.DOTALL)
    private val FIRST_VID_REGEX = Pattern.compile("\"videoId\":\"([a-zA-Z0-9_-]{11})\"")

    fun setEngineEnabled(enabled: Boolean) {
        _isEngineEnabled.value = enabled
    }

    fun setAutoSkipAds(enabled: Boolean) {
        _isAutoSkipAds.value = enabled
    }

    fun setBackgroundPlayEnabled(enabled: Boolean) {
        _isBackgroundPlayEnabled.value = enabled
    }

    fun setOledBlackScreenEnabled(enabled: Boolean) {
        _isOledBlackScreenEnabled.value = enabled
    }

    fun incrementSkippedAds() {
        _skippedAdsCount.value += 1
    }

    fun setDetectedCurrentTime(seconds: Int) {
        if (seconds > 0) {
            _currentTimeSeconds.value = seconds
        }
    }

    fun updateProgress(currentSec: Int, durSec: Int) {
        _currentTimeSeconds.value = currentSec
        if (durSec > 0) {
            _durationSeconds.value = durSec
        }
        HaloPlaybackService.instance?.notifyProgressChanged(currentSec * 1000L, durSec * 1000L)
    }

    fun seekTo(positionMs: Long) {
        val sec = (positionMs / 1000).toInt()
        _currentTimeSeconds.value = sec
        HaloPlaybackService.instance?.youTubeHeadlessPlayer?.seekTo(sec)
    }

    fun updateMetadata(
        title: String?,
        artist: String? = null,
        artworkUri: String? = null,
        videoId: String? = null
    ) {
        var titleChanged = false
        if (!title.isNullOrBlank() && title != _currentTitle.value && !title.lowercase().contains("quảng cáo")) {
            _currentTitle.value = title
            // Khi bài hát trên YouTube đổi sang bài mới, reset videoId để phân giải chính xác đúng bài mới
            if (videoId.isNullOrBlank()) {
                _currentVideoId.value = null
            }
            titleChanged = true
        }
        if (!artist.isNullOrBlank()) {
            _currentArtist.value = artist
        }
        if (!artworkUri.isNullOrBlank()) {
            _currentArtworkUri.value = artworkUri
            val matcher = YT_VIDEO_ID_REGEX.matcher(artworkUri)
            if (matcher.find()) {
                _currentVideoId.value = matcher.group(1)
            }
        }
        if (!videoId.isNullOrBlank()) {
            _currentVideoId.value = videoId
            _currentArtworkUri.value = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
        }

        // Tự động phân giải ID chuẩn xác và nạp danh sách gợi ý bài tiếp theo (Queue)
        val currentTitleVal = _currentTitle.value
        val currentArtistVal = _currentArtist.value
        if (titleChanged || _currentVideoId.value == null || nextQueue.isEmpty()) {
            if (!currentTitleVal.isNullOrBlank() && currentTitleVal != "Sẵn sàng đồng hành") {
                engineScope.launch(Dispatchers.IO) {
                    // Phân giải videoId chuẩn xác 100% theo tiêu đề bài hát thật
                    if (_currentVideoId.value == null) {
                        val exactId = resolveExactVideoId(currentTitleVal)
                        if (!exactId.isNullOrBlank()) {
                            _currentVideoId.value = exactId
                            _currentArtworkUri.value = "https://img.youtube.com/vi/$exactId/hqdefault.jpg"
                        }
                    }
                    fetchRelatedTracks(currentTitleVal, currentArtistVal)
                }
            }
        }
    }

    /**
     * Phân giải chính xác videoId tương ứng với tiêu đề bài hát thật đang phát trên YouTube
     */
    fun resolveExactVideoId(titleQuery: String): String? {
        try {
            val cleanQuery = titleQuery.replace(Regex("[\\[\\]()|]"), " ").trim()
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val url = URL("https://www.youtube.com/results?search_query=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            }
            val reader = BufferedReader(InputStreamReader(conn.inputStream), 8192)
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line).append("\n")
                if (sb.length > 250000) break
            }
            reader.close()
            val content = sb.toString()

            val matcher = PAIRED_VIDEO_REGEX.matcher(content)
            if (matcher.find()) {
                val vid = matcher.group(1)
                if (!vid.isNullOrBlank()) return vid
            }

            val fallbackMatcher = FIRST_VID_REGEX.matcher(content)
            if (fallbackMatcher.find()) {
                val vid = fallbackMatcher.group(1)
                if (!vid.isNullOrBlank()) return vid
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun enqueueDetectedTitles(titles: List<String>) {
        if (titles.isEmpty()) return
        engineScope.launch(Dispatchers.IO) {
            val curTitle = _currentTitle.value ?: ""
            for (t in titles) {
                if (t.isNotBlank() && !t.equals(curTitle, ignoreCase = true) && nextQueue.none { it.title.equals(t, ignoreCase = true) }) {
                    val vid = resolveVideoIdByTitle(t)
                    if (!vid.isNullOrBlank() && vid != _currentVideoId.value) {
                        nextQueue.add(
                            YouTubeTrackItem(
                                videoId = vid,
                                title = t,
                                artist = _currentArtist.value ?: "YouTube",
                                artworkUrl = "https://img.youtube.com/vi/$vid/hqdefault.jpg"
                            )
                        )
                    }
                }
            }
        }
    }

    private fun resolveVideoIdByTitle(query: String): String? {
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://www.youtube.com/results?search_query=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            }
            val reader = BufferedReader(InputStreamReader(conn.inputStream), 4096)
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line)
                if (sb.length > 50000) break
            }
            reader.close()
            val matcher = PAIRED_VIDEO_REGEX.matcher(sb.toString())
            if (matcher.find()) {
                return matcher.group(1)
            }
        } catch (e: Exception) {
            // ignore
        }
        return null
    }

    /**
     * Tách nghệ sĩ và bài hát từ tiêu đề video để tìm kiếm danh sách phát liên quan chuẩn xác nhất
     */
    private fun extractArtistAndSong(rawTitle: String): Pair<String, String> {
        val separators = listOf(" - ", " – ", " | ", ": ")
        for (sep in separators) {
            if (rawTitle.contains(sep)) {
                val parts = rawTitle.split(sep, limit = 2)
                return Pair(parts[0].trim(), parts[1].trim())
            }
        }
        return Pair("YouTube", rawTitle.trim())
    }

    private fun fetchRelatedTracks(title: String, artist: String?) {
        try {
            val (extractedArtist, songName) = extractArtistAndSong(title)
            val effectiveArtist = if (artist.isNullOrBlank() || artist == "YouTube") extractedArtist else artist

            // Truy vấn playlist hoặc tuyển tập bài hát liên quan của ca sĩ / chủ đề
            val queryText = if (effectiveArtist != "YouTube" && effectiveArtist.length > 2) {
                "$effectiveArtist playlist"
            } else {
                "$songName mix"
            }

            // 1. Kiểm tra RAM cache trước - tốc độ 0ms không cần mạng
            val cachedList = relatedTracksCache[queryText]
            if (!cachedList.isNullOrEmpty()) {
                nextQueue.clear()
                nextQueue.addAll(cachedList)
                return
            }

            val query = URLEncoder.encode(queryText, "UTF-8")
            val url = URL("https://www.youtube.com/results?search_query=$query")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            }
            val reader = BufferedReader(InputStreamReader(conn.inputStream), 8192)
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line)
            }
            reader.close()

            val html = sb.toString()
            val matcher = PAIRED_VIDEO_REGEX.matcher(html)
            val newItems = mutableListOf<YouTubeTrackItem>()

            // Chuẩn hóa tên bài hát hiện tại để loại bỏ các bản trùng lặp (karaoke, speedup, remix cùng bài)
            val cleanCurrentSong = songName.lowercase().replace(Regex("[^a-zA-Z0-9à-ỹÀ-Ỹ ]"), " ").trim()

            while (matcher.find()) {
                val vid = matcher.group(1) ?: continue
                val rawTitle = matcher.group(2) ?: "YouTube Track"
                val rawTitleLower = rawTitle.lowercase()

                // Đảm bảo không nạp lại video đang phát
                if (vid == _currentVideoId.value) continue
                if (cleanCurrentSong.length > 5 && rawTitleLower.contains(cleanCurrentSong)) continue

                // Đưa bài hát mới vào danh sách phát tiếp theo
                if (newItems.none { it.videoId == vid }) {
                    newItems.add(
                        YouTubeTrackItem(
                            videoId = vid,
                            title = rawTitle,
                            artist = effectiveArtist,
                            artworkUrl = "https://img.youtube.com/vi/$vid/hqdefault.jpg"
                        )
                    )
                }
            }

            if (newItems.isNotEmpty()) {
                nextQueue.clear()
                nextQueue.addAll(newItems)
                relatedTracksCache[queryText] = newItems
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun playNext() {
        val service = HaloPlaybackService.instance ?: return
        val currentVid = _currentVideoId.value
        val currentTtl = _currentTitle.value
        val currentArt = _currentArtist.value

        // Lưu bài cũ vào lịch sử phát để có thể quay lại bất cứ lúc nào
        if (!currentVid.isNullOrBlank() && !currentTtl.isNullOrBlank()) {
            historyList.add(
                YouTubeTrackItem(
                    videoId = currentVid,
                    title = currentTtl,
                    artist = currentArt ?: "YouTube",
                    artworkUrl = _currentArtworkUri.value ?: "https://img.youtube.com/vi/$currentVid/hqdefault.jpg"
                )
            )
        }

        // Lấy bài tiếp theo từ Queue
        if (nextQueue.isNotEmpty()) {
            val nextTrack = nextQueue.removeAt(0)
            _currentVideoId.value = nextTrack.videoId
            _currentTitle.value = nextTrack.title
            _currentArtist.value = nextTrack.artist
            _currentArtworkUri.value = nextTrack.artworkUrl
            _isBackgroundPlaying.value = true
            _currentTimeSeconds.value = 0

            service.youTubeHeadlessPlayer?.loadVideoById(nextTrack.videoId, 0)
            service.updateYouTubeNotification()

            // Nếu hàng đợi sắp hết, nạp thêm các bài liên quan mới
            if (nextQueue.size < 3) {
                engineScope.launch(Dispatchers.IO) {
                    fetchRelatedTracks(nextTrack.title, nextTrack.artist)
                }
            }
        } else {
            // Khi queue rỗng: tìm kiếm playlist tiếp theo
            val currentTitleVal = _currentTitle.value ?: "Popular Hits"
            engineScope.launch(Dispatchers.IO) {
                fetchRelatedTracks("$currentTitleVal playlist", _currentArtist.value)
                if (nextQueue.isNotEmpty()) {
                    val nextTrack = nextQueue.removeAt(0)
                    _currentVideoId.value = nextTrack.videoId
                    _currentTitle.value = nextTrack.title
                    _currentArtist.value = nextTrack.artist
                    _currentArtworkUri.value = nextTrack.artworkUrl
                    _isBackgroundPlaying.value = true
                    _currentTimeSeconds.value = 0

                    service.youTubeHeadlessPlayer?.loadVideoById(nextTrack.videoId, 0)
                    service.updateYouTubeNotification()
                }
            }
        }
    }

    fun playPrevious() {
        val service = HaloPlaybackService.instance ?: return

        // Nếu đã phát hơn 3 giây, nút quay lại sẽ tua về đầu bài hiện tại (chuẩn Spotify/YouTube)
        if (_currentTimeSeconds.value > 3) {
            seekTo(0L)
            return
        }

        // Nếu ở đầu bài hát và có lịch sử, quay lại bài trước đó
        if (historyList.isNotEmpty()) {
            val prevTrack = historyList.removeAt(historyList.size - 1)
            // Đưa bài hiện tại trở lại đầu queue
            val currentVid = _currentVideoId.value
            val currentTtl = _currentTitle.value
            if (!currentVid.isNullOrBlank() && !currentTtl.isNullOrBlank()) {
                nextQueue.add(
                    0,
                    YouTubeTrackItem(
                        videoId = currentVid,
                        title = currentTtl,
                        artist = _currentArtist.value ?: "YouTube",
                        artworkUrl = _currentArtworkUri.value ?: "https://img.youtube.com/vi/$currentVid/hqdefault.jpg"
                    )
                )
            }

            _currentVideoId.value = prevTrack.videoId
            _currentTitle.value = prevTrack.title
            _currentArtist.value = prevTrack.artist
            _currentArtworkUri.value = prevTrack.artworkUrl
            _isBackgroundPlaying.value = true
            _currentTimeSeconds.value = 0

            service.youTubeHeadlessPlayer?.loadVideoById(prevTrack.videoId, 0)
            service.updateYouTubeNotification()
        } else {
            // Chưa có lịch sử thì tua về đầu bài
            seekTo(0L)
        }
    }

    fun onUserEnteredYouTube(context: Context? = null) {
        _isUserInYouTube.value = true
        val wasPlaying = _isBackgroundPlaying.value
        val currentSec = _currentTimeSeconds.value
        val vid = _currentVideoId.value

        if (wasPlaying) {
            val service = HaloPlaybackService.instance
            service?.youTubeHeadlessPlayer?.pause()
            _isBackgroundPlaying.value = false
            service?.updateYouTubeNotification()

            // Khi người dùng quay lại YouTube, đồng bộ vị trí phát tức thì không độ trễ
            if (context != null && !vid.isNullOrBlank() && currentSec > 0) {
                syncToOfficialYouTube(context, vid, currentSec)
            }
        }
    }

    fun onUserExitedYouTube(context: Context) {
        _isUserInYouTube.value = false
        if (!_isEngineEnabled.value || !_isBackgroundPlayEnabled.value) return

        val title = _currentTitle.value
        val startSec = _currentTimeSeconds.value
        val videoId = _currentVideoId.value

        // BẮT BUỘC khởi động Foreground Service ngay tức thì (0ms) trên Main thread
        // để không vi phạm chính sách Background Service Start của Android 12-14!
        val effectiveTitle = if (title.isNullOrBlank() || title == "Sẵn sàng đồng hành") {
            nextQueue.firstOrNull()?.title ?: "YouTube Audio"
        } else {
            title
        }

        startBackgroundPlayback(
            context,
            videoId,
            effectiveTitle,
            _currentArtist.value,
            _currentArtworkUri.value,
            startSec
        )
    }

    fun onTrackPlaybackFailed(errorCode: Int) {
        // Tự động nhảy bài tiếp theo nếu gặp lỗi chặn phát từ phía máy chủ YouTube (Error 150/101/100)
        if (nextQueue.isNotEmpty()) {
            playNext()
        }
    }

    /**
     * Đồng bộ vị trí bài hát sang ứng dụng YouTube chính thức không một chút độ trễ
     */
    fun syncToOfficialYouTube(context: Context, videoId: String, timestampSeconds: Int) {
        try {
            val uri = Uri.parse("https://www.youtube.com/watch?v=$videoId&t=$timestampSeconds")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.youtube")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                val uri = Uri.parse("https://www.youtube.com/watch?v=$videoId&t=$timestampSeconds")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (e2: Exception) {
                e2.printStackTrace()
            }
        }
    }

    fun startBackgroundPlayback(
        context: Context,
        videoId: String?,
        title: String?,
        artist: String?,
        artworkUri: String?,
        startSeconds: Int = 0
    ) {
        val intent = Intent(context, HaloPlaybackService::class.java).apply {
            action = HaloPlaybackService.ACTION_START_YOUTUBE_BACKGROUND
            putExtra("EXTRA_VIDEO_ID", videoId)
            putExtra("EXTRA_TITLE", title ?: "YouTube Audio")
            putExtra("EXTRA_ARTIST", artist ?: "YouTube")
            putExtra("EXTRA_ARTWORK_URI", artworkUri)
            putExtra("EXTRA_START_SECONDS", startSeconds)
        }
        try {
            ContextCompat.startForegroundService(context, intent)
            _isBackgroundPlaying.value = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun togglePlayPause(context: Context) {
        val service = HaloPlaybackService.instance
        if (service != null && service.isYouTubeModeActive) {
            if (_isBackgroundPlaying.value) {
                service.youTubeHeadlessPlayer?.pause()
                _isBackgroundPlaying.value = false
            } else {
                service.youTubeHeadlessPlayer?.play()
                _isBackgroundPlaying.value = true
            }
            service.updateYouTubeNotification()
        } else {
            startBackgroundPlayback(
                context,
                _currentVideoId.value,
                _currentTitle.value,
                _currentArtist.value,
                _currentArtworkUri.value,
                _currentTimeSeconds.value
            )
        }
    }

    fun pause() {
        val service = HaloPlaybackService.instance
        service?.youTubeHeadlessPlayer?.pause()
        _isBackgroundPlaying.value = false
        service?.updateYouTubeNotification()
    }

    fun resume() {
        val service = HaloPlaybackService.instance
        service?.youTubeHeadlessPlayer?.play()
        _isBackgroundPlaying.value = true
        service?.updateYouTubeNotification()
    }

    fun setBackgroundPlayingState(playing: Boolean) {
        _isBackgroundPlaying.value = playing
        HaloPlaybackService.instance?.updateYouTubeNotification()
    }
}
