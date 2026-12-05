package com.halo.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase
import com.halo.player.domain.usecase.ScanLocalMediaUseCase
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.youtube.ClipboardLinkState
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    historyRepository: HistoryRepository,
    private val scanLocalMediaUseCase: ScanLocalMediaUseCase,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val importYouTubePlaylistUseCase: ImportYouTubePlaylistUseCase,
    private val preferences: HaloPreferences,
    private val clipboardLinkState: ClipboardLinkState
) : ViewModel() {

    val detectedClipboardUrl: StateFlow<String?> = clipboardLinkState.detectedClipboardUrl

    val tracks: StateFlow<List<Track>> = audioRepository.getAllTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackStatesById: StateFlow<Map<String, Track>> = audioRepository.getAllTracks()
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val downloadedTracks: StateFlow<List<Track>> = audioRepository.getDownloadedTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<Track>> = historyRepository.getRecentHistory(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _youtubeSearchResults = MutableStateFlow<List<YouTubeItem>>(emptyList())
    val youtubeSearchResults: StateFlow<List<YouTubeItem>> = _youtubeSearchResults.asStateFlow()

    private val _isSearchingYouTube = MutableStateFlow(false)
    val isSearchingYouTube: StateFlow<Boolean> = _isSearchingYouTube.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun scanLocalMusic() {
        viewModelScope.launch {
            _isScanning.value = true
            scanLocalMediaUseCase()
            _isScanning.value = false
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            audioRepository.upsertTrack(track)
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.downloadTrack(track)
            _statusMessage.value = "Đang tải âm thanh: ${track.title}"
        }
    }

    fun downloadYouTubeUrl(
        url: String,
        onPlaylistImported: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSearchingYouTube.value = true
            _statusMessage.value = null
            if (YouTubeUrlParser.isPlaylistUrl(url)) {
                try {
                    val imported = importYouTubePlaylistUseCase(url, autoDownload = true)
                    if (imported != null) {
                        _isSearchingYouTube.value = false
                        _statusMessage.value = "Đã lưu & bắt đầu tải playlist \"${imported.title}\" (${imported.tracks.size} bài)"
                        onPlaylistImported(imported.playlistId)
                        return@launch
                    }
                } catch (_: Exception) {
                }
            }

            val quality = preferences.audioDownloadQualityFlow.first()
            val resolved = youTubeStreamExtractor.resolveTrack(url, audioQuality = quality)
            _isSearchingYouTube.value = false
            if (resolved != null) {
                offlineDownloadManager.downloadTrack(resolved)
                _statusMessage.value = "Đã thêm vào hàng đợi tải: ${resolved.title}"
            } else {
                _statusMessage.value = "Không thể trích xuất âm thanh từ liên kết YouTube này."
            }
        }
    }

    fun downloadYouTubeItem(item: YouTubeItem) {
        viewModelScope.launch {
            offlineDownloadManager.downloadTrack(item.toTrack())
            _statusMessage.value = "Đã đưa vào hàng đợi tải: ${item.title}"
        }
    }

    fun cancelDownload(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.cancelDownload(trackId)
        }
    }

    fun deleteDownloadedTrack(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.deleteDownloadedTrack(trackId)
            _statusMessage.value = "Đã xóa bản tải ngoại tuyến"
        }
    }

    fun searchOrResolveYouTube(
        input: String,
        onTrackReady: (Track) -> Unit,
        onPlaylistReady: (playlistId: Long, tracks: List<Track>) -> Unit = { _, _ -> }
    ) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch {
            _isSearchingYouTube.value = true
            _statusMessage.value = null

            if (YouTubeUrlParser.isPlaylistUrl(trimmed)) {
                try {
                    val imported = importYouTubePlaylistUseCase(trimmed, autoDownload = false)
                    if (imported != null) {
                        _isSearchingYouTube.value = false
                        _statusMessage.value = "Đã tạo playlist \"${imported.title}\" (${imported.tracks.size} bài)"
                        onPlaylistReady(imported.playlistId, imported.tracks)
                        return@launch
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    if (YouTubeUrlParser.extractVideoId(trimmed) == null) {
                        _isSearchingYouTube.value = false
                        _statusMessage.value = "Không thể trích xuất playlist YouTube này."
                        return@launch
                    }
                }
            }

            if (YouTubeUrlParser.extractVideoId(trimmed) != null) {
                val resolved = youTubeStreamExtractor.resolveTrack(trimmed)
                _isSearchingYouTube.value = false
                if (resolved != null) {
                    onTrackReady(resolved)
                } else {
                    _statusMessage.value = "Không thể trích xuất âm thanh từ liên kết YouTube này."
                }
            } else {
                val results = youTubeStreamExtractor.searchYouTube(trimmed)
                _youtubeSearchResults.value = results
                _isSearchingYouTube.value = false
                if (results.isEmpty()) {
                    _statusMessage.value = "Không tìm thấy kết quả phù hợp trên YouTube."
                }
            }
        }
    }

    fun playSearchResult(
        item: YouTubeItem,
        onTrackReady: (Track) -> Unit
    ) {
        viewModelScope.launch {
            _isSearchingYouTube.value = true
            _statusMessage.value = null
            val resolved = youTubeStreamExtractor.resolveTrack(item.videoId)
            _isSearchingYouTube.value = false
            if (resolved != null) {
                onTrackReady(resolved)
            } else {
                _statusMessage.value = "Không thể phát bài hát: ${item.title}"
            }
        }
    }

    fun evaluateClipboard(rawText: String?, clipTimestampMs: Long = 0L) {
        clipboardLinkState.evaluateClipboard(rawText = rawText, clipTimestampMs = clipTimestampMs)
    }

    fun dismissClipboardBanner() {
        clipboardLinkState.dismissCurrent()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
