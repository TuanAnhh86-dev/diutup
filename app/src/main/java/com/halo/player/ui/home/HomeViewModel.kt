package com.halo.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.youtube.ClipboardLinkState
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    historyRepository: HistoryRepository,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val importYouTubePlaylistUseCase: ImportYouTubePlaylistUseCase,
    private val preferences: HaloPreferences,
    private val clipboardLinkState: ClipboardLinkState
) : ViewModel() {

    val detectedClipboardUrl: StateFlow<String?> = clipboardLinkState.detectedClipboardUrl

    val tracks: StateFlow<List<Track>> = audioRepository.getAllTracks()
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackStatesById: StateFlow<Map<String, Track>> = tracks
        .map { list -> list.associateBy { it.id } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val downloadedTracks: StateFlow<List<Track>> = audioRepository.getDownloadedTracks()
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<Track>> = historyRepository.getRecentHistory(10)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _youtubeSearchResults = MutableStateFlow<List<YouTubeItem>>(emptyList())
    val youtubeSearchResults: StateFlow<List<YouTubeItem>> = _youtubeSearchResults.asStateFlow()

    private val _isSearchingYouTube = MutableStateFlow(false)
    val isSearchingYouTube: StateFlow<Boolean> = _isSearchingYouTube.asStateFlow()

    fun refreshHome(
        clipboardText: String? = null,
        clipboardTimestampMs: Long = 0L,
        activeQuery: String = ""
    ) {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                clipboardLinkState.evaluateClipboard(clipboardText, clipboardTimestampMs)
                if (activeQuery.isNotBlank() && !YouTubeUrlParser.isYouTubeUrl(activeQuery)) {
                    runCatching {
                        val results = youTubeStreamExtractor.searchYouTubeOrThrow(activeQuery.trim())
                        _youtubeSearchResults.value = results
                    }
                }
                delay(550L)
            } finally {
                _isRefreshing.value = false
            }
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
            offlineDownloadManager.downloadSingleTrack(track)
        }
    }

    fun downloadYouTubeUrl(
        url: String,
        onPlaylistImported: (Long) -> Unit = {}
    ) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            _isSearchingYouTube.value = true
            val hasVideoId = YouTubeUrlParser.extractVideoId(trimmed) != null
            if (!hasVideoId && YouTubeUrlParser.isPlaylistUrl(trimmed)) {
                try {
                    val imported = importYouTubePlaylistUseCase(trimmed)
                    if (imported != null) {
                        _isSearchingYouTube.value = false
                        onPlaylistImported(imported.playlistId)
                        return@launch
                    }
                } catch (_: Exception) {
                    _isSearchingYouTube.value = false
                    return@launch
                }
            }

            val quality = preferences.audioDownloadQualityFlow.first()
            try {
                val resolved = youTubeStreamExtractor.resolveStream(trimmed, audioQuality = quality).track
                _isSearchingYouTube.value = false
                offlineDownloadManager.downloadSingleTrack(resolved)
            } catch (_: Exception) {
                _isSearchingYouTube.value = false
            }
        }
    }

    fun downloadYouTubeItem(item: YouTubeItem) {
        viewModelScope.launch {
            offlineDownloadManager.downloadSingleTrack(item.toTrack())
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

            val hasVideoId = YouTubeUrlParser.extractVideoId(trimmed) != null
            if (!hasVideoId && YouTubeUrlParser.isPlaylistUrl(trimmed)) {
                try {
                    val imported = importYouTubePlaylistUseCase(trimmed)
                    if (imported != null) {
                        _isSearchingYouTube.value = false
                        onPlaylistReady(imported.playlistId, imported.tracks)
                        return@launch
                    }
                } catch (_: Exception) {
                    _isSearchingYouTube.value = false
                    return@launch
                }
            }

            if (hasVideoId) {
                try {
                    val resolved = youTubeStreamExtractor.resolveStream(trimmed).track
                    _isSearchingYouTube.value = false
                    onTrackReady(resolved)
                } catch (_: Exception) {
                    _isSearchingYouTube.value = false
                }
            } else {
                try {
                    val results = youTubeStreamExtractor.searchYouTubeOrThrow(trimmed)
                    _youtubeSearchResults.value = results
                    _isSearchingYouTube.value = false
                } catch (_: Exception) {
                    _isSearchingYouTube.value = false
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
            try {
                val resolved = youTubeStreamExtractor.resolveStream(item.videoId).track
                _isSearchingYouTube.value = false
                onTrackReady(resolved)
            } catch (_: Exception) {
                _isSearchingYouTube.value = false
            }
        }
    }

    fun evaluateClipboard(rawText: String?, clipTimestampMs: Long = 0L) {
        clipboardLinkState.evaluateClipboard(rawText = rawText, clipTimestampMs = clipTimestampMs)
    }

    fun dismissClipboardBanner() {
        clipboardLinkState.dismissCurrent()
    }
}
