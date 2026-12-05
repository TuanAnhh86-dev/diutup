package com.halo.player.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.download.OfflineDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: HaloPreferences,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val audioRepository: AudioRepository
) : ViewModel() {

    val isDarkMode: StateFlow<Boolean> = preferences.isDarkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val seekInterval: StateFlow<Int> = preferences.seekIntervalFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 10)

    val defaultPlaybackSpeed: StateFlow<Float> = preferences.defaultPlaybackSpeedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.0f)

    val pauseOnHeadphoneDisconnect: StateFlow<Boolean> = preferences.pauseOnHeadphoneDisconnectFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val sleepTimerFading: StateFlow<Boolean> = preferences.sleepTimerFadingFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val floatingBubbleEnabled: StateFlow<Boolean> = preferences.floatingBubbleEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val audioDownloadQuality: StateFlow<AudioQuality> = preferences.audioDownloadQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AudioQuality.MEDIUM_128K)

    val wifiOnlyDownload: StateFlow<Boolean> = preferences.wifiOnlyDownloadFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val downloadedCount: StateFlow<Int> = audioRepository.getDownloadedTracks()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _offlineStorageBytes = MutableStateFlow(0L)
    val offlineStorageBytes: StateFlow<Long> = _offlineStorageBytes.asStateFlow()

    init {
        viewModelScope.launch {
            audioRepository.getDownloadedTracks().collectLatest {
                _offlineStorageBytes.value = offlineDownloadManager.getOfflineStorageBytes()
            }
        }
    }

    fun refreshOfflineStorage() {
        viewModelScope.launch {
            _offlineStorageBytes.value = offlineDownloadManager.getOfflineStorageBytes()
        }
    }

    fun setFloatingBubbleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setFloatingBubbleEnabled(enabled)
        }
    }

    fun setAudioDownloadQuality(quality: AudioQuality) {
        viewModelScope.launch {
            preferences.setAudioDownloadQuality(quality)
        }
    }

    fun setWifiOnlyDownload(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setWifiOnlyDownload(enabled)
        }
    }

    fun clearAllOfflineDownloads(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            offlineDownloadManager.clearAllDownloads()
            _offlineStorageBytes.value = offlineDownloadManager.getOfflineStorageBytes()
            onDone()
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDarkMode(enabled)
        }
    }

    fun setSeekInterval(seconds: Int) {
        viewModelScope.launch {
            preferences.setSeekInterval(seconds)
        }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch {
            preferences.setDefaultPlaybackSpeed(speed)
        }
    }

    fun setPauseOnHeadphoneDisconnect(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setPauseOnHeadphoneDisconnect(enabled)
        }
    }

    fun setSleepTimerFading(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setSleepTimerFading(enabled)
        }
    }
}
