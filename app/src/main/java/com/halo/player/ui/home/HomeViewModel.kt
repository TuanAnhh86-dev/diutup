package com.halo.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.usecase.ScanLocalMediaUseCase
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    historyRepository: HistoryRepository,
    private val scanLocalMediaUseCase: ScanLocalMediaUseCase,
    private val youTubeStreamExtractor: YouTubeStreamExtractor
) : ViewModel() {

    val tracks: StateFlow<List<Track>> = audioRepository.getAllTracks()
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
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun searchOrResolveYouTube(
        input: String,
        onTrackReady: (Track) -> Unit
    ) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch {
            _isSearchingYouTube.value = true
            _statusMessage.value = null
            if (YouTubeUrlParser.isYouTubeUrl(trimmed)) {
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

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
