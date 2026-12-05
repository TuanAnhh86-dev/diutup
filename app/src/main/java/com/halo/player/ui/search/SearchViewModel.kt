package com.halo.player.ui.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.direct.DirectUrlValidator
import com.halo.player.integration.youtube.YouTubeHandoffHelper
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackStatesById: StateFlow<Map<String, Track>> = audioRepository.getAllTracks()
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _youtubeItems = MutableStateFlow<List<YouTubeItem>>(emptyList())
    val youtubeItems: StateFlow<List<YouTubeItem>> = _youtubeItems.asStateFlow()

    private val _isSearchingYouTube = MutableStateFlow(false)
    val isSearchingYouTube: StateFlow<Boolean> = _isSearchingYouTube.asStateFlow()

    private val _urlAddMessage = MutableStateFlow<String?>(null)
    val urlAddMessage: StateFlow<String?> = _urlAddMessage.asStateFlow()

    init {
        viewModelScope.launch {
            _searchQuery
                .map { it.trim() }
                .debounce(350L)
                .distinctUntilChanged()
                .collectLatest { trimmed ->
                    if (trimmed.length >= 2 && !YouTubeUrlParser.isYouTubeUrl(trimmed)) {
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
                    val imported = importYouTubePlaylistUseCase(urlOrId, autoDownload = false)
                    if (imported != null) {
                        onPlaylistImported(imported.playlistId, imported.title, imported.tracks.size)
                        return@launch
                    }
                } catch (e: Exception) {
                    if (YouTubeUrlParser.extractVideoId(urlOrId) == null) {
                        _urlAddMessage.value = e.localizedMessage ?: "Không thể nhập playlist YouTube"
                        onTrackResolved(null)
                        return@launch
                    }
                }
            }

            try {
                val track = youTubeStreamExtractor.resolveStream(urlOrId).track
                onTrackResolved(track)
            } catch (e: Exception) {
                _urlAddMessage.value = e.localizedMessage ?: "Không thể trích xuất luồng YouTube"
                onTrackResolved(null)
            }
        }
    }

    fun resolveYouTubeTrack(urlOrId: String, onResolved: (Track?) -> Unit) {
        viewModelScope.launch {
            try {
                val track = youTubeStreamExtractor.resolveStream(urlOrId).track
                onResolved(track)
            } catch (e: Exception) {
                _urlAddMessage.value = e.localizedMessage ?: "Không thể trích xuất luồng YouTube"
                onResolved(null)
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
            } catch (e: Exception) {
                _isSearchingYouTube.value = false
                _urlAddMessage.value = e.localizedMessage ?: "Không thể tìm kiếm YouTube"
            }
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.downloadTrack(track)
            _urlAddMessage.value = "Đang tải âm thanh: ${track.title}"
        }
    }

    fun downloadYouTubeItem(item: YouTubeItem) {
        downloadTrack(item.toTrack())
    }

    fun cancelOrDeleteDownload(trackId: String) {
        viewModelScope.launch {
            val track = trackStatesById.value[trackId] ?: audioRepository.getTrackById(trackId)
            when (track?.downloadStatus) {
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                    offlineDownloadManager.cancelDownload(trackId)
                    _urlAddMessage.value = "Đã hủy tải xuống"
                }
                DownloadStatus.DOWNLOADED -> {
                    offlineDownloadManager.deleteDownloadedTrack(trackId)
                    _urlAddMessage.value = "Đã xóa file tải về"
                }
                else -> {
                    if (!track?.localFilePath.isNullOrBlank()) {
                        offlineDownloadManager.deleteDownloadedTrack(trackId)
                        _urlAddMessage.value = "Đã xóa file tải về"
                    }
                }
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            audioRepository.upsertTrack(track)
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun addDirectAudioUrl(url: String, title: String? = null, onAdded: (Track) -> Unit) {
        if (!DirectUrlValidator.isValidAudioUrl(url)) {
            _urlAddMessage.value = "URL không hợp lệ hoặc định dạng audio không được hỗ trợ"
            return
        }

        val track = DirectUrlValidator.createTrackFromUrl(url, title)
        viewModelScope.launch {
            audioRepository.saveTrack(track)
            _urlAddMessage.value = "Đã thêm stream: ${track.title}"
            onAdded(track)
        }
    }

    fun clearUrlMessage() {
        _urlAddMessage.value = null
    }

    fun openInYouTube(context: Context, videoId: String) {
        YouTubeHandoffHelper.openInOfficialYouTube(context, videoId)
    }
}
