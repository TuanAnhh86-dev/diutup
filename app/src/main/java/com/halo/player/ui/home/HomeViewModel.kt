package com.halo.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.HaloApplication
import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {

    private val app = HaloApplication.instance
    private val audioRepository = app.audioRepository
    private val historyRepository = app.historyRepository
    private val scanLocalMediaUseCase = app.scanLocalMediaUseCase

    val tracks: StateFlow<List<Track>> = audioRepository.getAllTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<Track>> = historyRepository.getRecentHistory(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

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
}
