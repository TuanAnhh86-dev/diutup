package com.halo.player.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.direct.DirectUrlValidator
import com.halo.player.integration.tiktok.TikTokAudioExtractor
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val tikTokAudioExtractor: TikTokAudioExtractor,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val importYouTubePlaylistUseCase: ImportYouTubePlaylistUseCase
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<Track>> = _searchQuery.flatMapLatest { query ->
        if (query.isBlank()) {
            flowOf(emptyList())
        } else {
            audioRepository.searchTracks(query)
        }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackStatesById: StateFlow<Map<String, Track>> = audioRepository.getAllTracks()
        .map { list -> list.associateBy { it.id } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _youtubeItems = MutableStateFlow<List<YouTubeItem>>(emptyList())
    val youtubeItems: StateFlow<List<YouTubeItem>> = _youtubeItems.asStateFlow()

    private val _isSearchingYouTube = MutableStateFlow(false)
    val isSearchingYouTube: StateFlow<Boolean> = _isSearchingYouTube.asStateFlow()

    private val _urlResolveError = MutableStateFlow<String?>(null)
    val urlResolveError: StateFlow<String?> = _urlResolveError.asStateFlow()

    fun clearUrlResolveError() {
        _urlResolveError.value = null
    }

    init {
        viewModelScope.launch {
            _searchQuery
                .map { it.trim() }
                .debounce(350L)
                .distinctUntilChanged()
                .collectLatest { trimmed ->
                    if (trimmed.length >= 2 &&
                        !YouTubeUrlParser.isYouTubeUrl(trimmed) &&
                        !TikTokUrlParser.isTikTokUrl(trimmed)
                    ) {
                        searchYouTube(trimmed)
                    } else if (trimmed.isBlank()) {
                        _youtubeItems.value = emptyList()
                    }
                }
        }
    }

    fun updateQuery(query: String) {
        _searchQuery.value = query
    }

    fun resolveYouTubeInput(
        urlOrId: String,
        onTrackResolved: (Track?) -> Unit,
        onPlaylistImported: (Long, String, Int) -> Unit
    ) {
        viewModelScope.launch {
            if (YouTubeUrlParser.isPlaylistUrl(urlOrId)) {
                try {
                    val imported = importYouTubePlaylistUseCase(urlOrId)
                    if (imported != null) {
                        onPlaylistImported(imported.playlistId, imported.title, imported.tracks.size)
                        return@launch
                    }
                } catch (e: Exception) {
                    if (YouTubeUrlParser.extractVideoId(urlOrId) == null) {
                        _isSearchingYouTube.value = false
                        onTrackResolved(null)
                        return@launch
                    }
                }
            }

            try {
                val track = youTubeStreamExtractor.resolveStream(urlOrId).track
                _urlResolveError.value = null
                onTrackResolved(track)
            } catch (e: Exception) {
                _urlResolveError.value = e.localizedMessage ?: "Không thể phân giải liên kết YouTube"
                onTrackResolved(null)
            }
        }
    }

    fun resolveTikTokInput(
        urlOrText: String,
        onTrackResolved: (Track?) -> Unit
    ) {
        _urlResolveError.value = null
        viewModelScope.launch {
            try {
                val track = tikTokAudioExtractor.resolveTrack(urlOrText)
                onTrackResolved(track)
            } catch (e: Exception) {
                _urlResolveError.value = e.localizedMessage ?: "Không thể trích xuất âm thanh từ link TikTok"
                onTrackResolved(null)
            }
        }
    }

    fun searchYouTube(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isSearchingYouTube.value = true
            try {
                val items = youTubeStreamExtractor.searchYouTubeOrThrow(query)
                _isSearchingYouTube.value = false
                if (items.isNotEmpty()) {
                    _youtubeItems.value = items
                }
            } catch (_: Exception) {
                _isSearchingYouTube.value = false
            }
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.downloadTrack(track)
        }
    }

    fun downloadYouTubeItem(item: YouTubeItem) {
        downloadTrack(item.toTrack())
    }

    fun pauseDownload(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.pauseDownload(trackId)
        }
    }

    fun resumeDownload(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.resumeDownload(track)
        }
    }

    fun cancelDownload(trackId: String) {
        viewModelScope.launch {
            val track = trackStatesById.value[trackId] ?: audioRepository.getTrackById(trackId)
            if (track?.downloadStatus == DownloadStatus.QUEUED ||
                track?.downloadStatus == DownloadStatus.DOWNLOADING ||
                track?.downloadStatus == DownloadStatus.PAUSED
            ) {
                offlineDownloadManager.cancelDownload(trackId)
            }
        }
    }

    fun deleteDownloadedTrack(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.deleteDownloadedTrack(trackId)
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            audioRepository.upsertTrack(track)
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun addDirectAudioUrl(url: String, title: String? = null, onAdded: (Track) -> Unit) {
        _urlResolveError.value = null
        if (!DirectUrlValidator.isValidAudioUrl(url)) {
            _urlResolveError.value = "Liên kết không hợp lệ (hỗ trợ YouTube, TikTok hoặc URL âm thanh trực tiếp)"
            return
        }

        val track = DirectUrlValidator.createTrackFromUrl(url, title)
        viewModelScope.launch {
            audioRepository.upsertTrack(track)
            onAdded(track)
        }
    }
}
