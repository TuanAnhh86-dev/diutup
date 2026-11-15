package com.halo.player.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.HaloApplication
import com.halo.player.core.datastore.PlayItOverlayPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel : ViewModel() {

    private val app = HaloApplication.instance
    private val preferences = app.preferences
    private val overlayPrefsRepo = app.overlayPreferences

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

    val overlayPreferences: StateFlow<PlayItOverlayPreferences> = overlayPrefsRepo.overlayPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayItOverlayPreferences())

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

    fun setBubbleSize(scale: Float) {
        viewModelScope.launch {
            overlayPrefsRepo.updateBubbleSize(scale)
        }
    }

    fun setBubbleAlpha(alpha: Float) {
        viewModelScope.launch {
            overlayPrefsRepo.updateBubbleAlpha(alpha)
        }
    }

    fun setEdgeSnapping(enabled: Boolean) {
        viewModelScope.launch {
            overlayPrefsRepo.updateEdgeSnapping(enabled)
        }
    }

    fun setPrioritizeYouTube(enabled: Boolean) {
        viewModelScope.launch {
            overlayPrefsRepo.updatePrioritizeYouTube(enabled)
        }
    }
}
