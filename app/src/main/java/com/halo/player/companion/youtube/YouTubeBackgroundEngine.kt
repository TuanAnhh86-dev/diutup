package com.halo.player.companion.youtube

import android.content.Context
import android.content.Intent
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

    // Hàng đợi phát bài tiếp theo (Auto-Next Queue) & Lịch sử bài đã nghe (History)
    private val nextQueue = CopyOnWriteArrayList<YouTubeTrackItem>()
    private val historyList = CopyOnWriteArrayList<YouTubeTrackItem>()
    private val relatedTracksCache = java.util.concurrent.ConcurrentHashMap<String, List<YouTubeTrackItem>>()

    private val YT_VIDEO_ID_REGEX = Pattern.compile("vi/([a-zA-Z0-9_-]{11})/")
    private val PAIRED_VIDEO_REGEX = Pattern.compile("\"videoRenderer\":\\{\"videoId\":\"([a-zA-Z0-9_-]{11})\".*?\"title\":\\{\"runs\":\\[\\{\"text\":\"([^\"]+)\"\\}")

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

    fun updateMetadata(
        title: String?,
        artist: String? = null,
        artworkUri: String? = null,
        videoId: String? = null
    ) {
        var titleChanged = false
        if (!title.isNullOrBlank() && title != _currentTitle.value && !title.lowercase().contains("quảng cáo")) {
            _currentTitle.value = title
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

        // Tự động phân giải và nạp danh sách gợi ý bài tiếp theo (Queue)
        val currentTitleVal = _currentTitle.value
        val currentArtistVal = _currentArtist.value
        if (titleChanged || nextQueue.isEmpty()) {
            if (!currentTitleVal.isNullOrBlank() && currentTitleVal != "Sẵn sàng đồng hành") {
                engineScope.launch(Dispatchers.IO) {
                    fetchRelatedTracks(currentTitleVal, currentArtistVal)
                }
            }
        }
    }

    private fun fetchRelatedTracks(title: String, artist: String?) {
        try {
            val queryText = "$title ${artist ?: ""}".trim()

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
                connectTimeout = 3000
                readTimeout = 3000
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
            var isFirst = true

            while (matcher.find()) {
                val vid = matcher.group(1) ?: continue
                val rawTitle = matcher.group(2) ?: "YouTube Track"

                // Bài đầu tiên trùng khớp chính là bài hiện tại
                if (isFirst) {
                    isFirst = false
                    if (_currentVideoId.value == null) {
                        _currentVideoId.value = vid
                        _currentArtworkUri.value = "https://img.youtube.com/vi/$vid/hqdefault.jpg"
                    }
                    continue
                }

                // Các bài tiếp theo được đưa vào hàng đợi tự động
                if (vid != _currentVideoId.value && newItems.none { it.videoId == vid }) {
                    newItems.add(
                        YouTubeTrackItem(
                            videoId = vid,
                            title = rawTitle,
                            artist = artist ?: "YouTube",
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

        // Lưu bài cũ vào lịch sử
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

            service.youTubeHeadlessPlayer?.playVideo(nextTrack.videoId)
            service.updateYouTubeNotification()

            // Nếu hàng đợi sắp hết, nạp thêm các bài liên quan mới
            if (nextQueue.size < 3) {
                engineScope.launch(Dispatchers.IO) {
                    fetchRelatedTracks(nextTrack.title, nextTrack.artist)
                }
            }
        } else {
            // Khi queue rỗng: tìm kiếm mix của bài hiện tại
            val currentTitleVal = _currentTitle.value ?: "Popular Hits"
            engineScope.launch(Dispatchers.IO) {
                fetchRelatedTracks("$currentTitleVal mix", _currentArtist.value)
                if (nextQueue.isNotEmpty()) {
                    val nextTrack = nextQueue.removeAt(0)
                    _currentVideoId.value = nextTrack.videoId
                    _currentTitle.value = nextTrack.title
                    _currentArtist.value = nextTrack.artist
                    _currentArtworkUri.value = nextTrack.artworkUrl
                    _isBackgroundPlaying.value = true

                    service.youTubeHeadlessPlayer?.playVideo(nextTrack.videoId)
                    service.updateYouTubeNotification()
                }
            }
        }
    }

    fun playPrevious() {
        val service = HaloPlaybackService.instance ?: return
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

            service.youTubeHeadlessPlayer?.playVideo(prevTrack.videoId)
            service.updateYouTubeNotification()
        } else {
            // Nếu chưa có lịch sử, phát lại từ đầu bài hiện tại
            val currentVid = _currentVideoId.value
            if (!currentVid.isNullOrBlank()) {
                service.youTubeHeadlessPlayer?.playVideo(currentVid)
            }
        }
    }

    fun onUserEnteredYouTube() {
        _isUserInYouTube.value = true
        if (_isBackgroundPlaying.value) {
            val service = HaloPlaybackService.instance
            service?.youTubeHeadlessPlayer?.pause()
            _isBackgroundPlaying.value = false
            service?.updateYouTubeNotification()
        }
    }

    fun onUserExitedYouTube(context: Context) {
        _isUserInYouTube.value = false
        if (!_isEngineEnabled.value || !_isBackgroundPlayEnabled.value) return

        val title = _currentTitle.value
        val videoId = _currentVideoId.value
        if (title.isNullOrBlank() || title == "Sẵn sàng đồng hành") return

        startBackgroundPlayback(context, videoId, title, _currentArtist.value, _currentArtworkUri.value)
    }

    fun startBackgroundPlayback(
        context: Context,
        videoId: String?,
        title: String?,
        artist: String?,
        artworkUri: String?
    ) {
        val intent = Intent(context, HaloPlaybackService::class.java).apply {
            action = HaloPlaybackService.ACTION_START_YOUTUBE_BACKGROUND
            putExtra("EXTRA_VIDEO_ID", videoId)
            putExtra("EXTRA_TITLE", title ?: "YouTube Audio")
            putExtra("EXTRA_ARTIST", artist ?: "YouTube")
            putExtra("EXTRA_ARTWORK_URI", artworkUri)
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
                _currentArtworkUri.value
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
