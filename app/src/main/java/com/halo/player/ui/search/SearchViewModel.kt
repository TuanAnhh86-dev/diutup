package com.halo.player.ui.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.integration.direct.DirectUrlValidator
import com.halo.player.integration.youtube.YouTubeHandoffHelper
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    private val youTubeStreamExtractor: YouTubeStreamExtractor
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

    private val _youtubeItems = MutableStateFlow(YouTubeHandoffHelper.getSampleCuratedContent())
    val youtubeItems: StateFlow<List<YouTubeItem>> = _youtubeItems.asStateFlow()

    private val _urlAddMessage = MutableStateFlow<String?>(null)
    val urlAddMessage: StateFlow<String?> = _urlAddMessage.asStateFlow()

    fun updateQuery(query: String) {
        _searchQuery.value = query
    }

    fun resolveYouTubeTrack(urlOrId: String, onResolved: (Track?) -> Unit) {
        viewModelScope.launch {
            val track = youTubeStreamExtractor.resolveTrack(urlOrId)
            onResolved(track)
        }
    }

    fun searchYouTube(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            val items = youTubeStreamExtractor.searchYouTube(query)
            if (items.isNotEmpty()) {
                _youtubeItems.value = items
            }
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
