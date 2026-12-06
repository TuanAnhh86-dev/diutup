package com.halo.player.ui.settings

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.core.backup.BackupManager
import com.halo.player.core.backup.RestoreResult
import com.halo.player.core.backup.cloud.DriveAuthOutcome
import com.halo.player.core.backup.cloud.DriveUnauthorizedException
import com.halo.player.core.backup.cloud.GoogleAccountInfo
import com.halo.player.core.backup.cloud.GoogleAuthManager
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.download.JunkCleanupSummary
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider
import com.halo.player.integration.youtube.YouTubeStreamExtractor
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

private enum class PendingCloudAction {
    NONE,
    SIGN_IN_ONLY,
    UPLOAD_TO_DRIVE,
    RESTORE_FROM_DRIVE
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: HaloPreferences,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val audioRepository: AudioRepository,
    private val playbackRepository: PlaybackRepository,
    private val backupManager: BackupManager,
    private val googleAuthManager: GoogleAuthManager,
    private val googleDriveSyncManager: GoogleDriveSyncManager,
    private val youTubeAuthHeaderProvider: YouTubeAuthHeaderProvider,
    private val youTubeStreamExtractor: YouTubeStreamExtractor
) : ViewModel() {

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

    val googleAccount: StateFlow<GoogleAccountInfo?> = googleAuthManager.googleAccountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastCloudSyncAt: StateFlow<Long> = googleAuthManager.lastCloudSyncAtFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val isYouTubeLoggedIn: StateFlow<Boolean> = preferences.isYouTubeLoggedInFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _offlineStorageBytes = MutableStateFlow(0L)
    val offlineStorageBytes: StateFlow<Long> = _offlineStorageBytes.asStateFlow()

    private val _junkSummary = MutableStateFlow(JunkCleanupSummary())
    val junkSummary: StateFlow<JunkCleanupSummary> = _junkSummary.asStateFlow()

    private val _isCleaningJunk = MutableStateFlow(false)
    val isCleaningJunk: StateFlow<Boolean> = _isCleaningJunk.asStateFlow()

    private val _isCloudSyncBusy = MutableStateFlow(false)
    val isCloudSyncBusy: StateFlow<Boolean> = _isCloudSyncBusy.asStateFlow()

    private val _restoreResult = MutableStateFlow<RestoreResult?>(null)
    val restoreResult: StateFlow<RestoreResult?> = _restoreResult.asStateFlow()

    private val _pendingResolutionIntent = MutableStateFlow<PendingIntent?>(null)
    val pendingResolutionIntent: StateFlow<PendingIntent?> = _pendingResolutionIntent.asStateFlow()

    private var pendingCloudAction: PendingCloudAction = PendingCloudAction.NONE

    init {
        viewModelScope.launch {
            audioRepository.getDownloadedTracks().collectLatest {
                refreshStorageAndJunkInternal()
            }
        }
    }

    fun refreshOfflineStorage() {
        viewModelScope.launch {
            offlineDownloadManager.reconcileDownloadedFilesOnDisk()
            refreshStorageAndJunkInternal()
        }
    }

    private suspend fun refreshStorageAndJunkInternal() {
        val playingId = playbackRepository.playbackState.value.currentTrack?.id.orEmpty()
        _offlineStorageBytes.value = offlineDownloadManager.getOfflineStorageBytes()
        _junkSummary.value = offlineDownloadManager.inspectJunkData(excludeTrackId = playingId)
    }

    fun cleanupJunkFiles() {
        if (_isCleaningJunk.value) return
        viewModelScope.launch {
            _isCleaningJunk.value = true
            try {
                val playingId = playbackRepository.playbackState.value.currentTrack?.id.orEmpty()
                offlineDownloadManager.cleanupJunkData(excludeTrackId = playingId)
                refreshStorageAndJunkInternal()
            } finally {
                _isCleaningJunk.value = false
            }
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
            refreshStorageAndJunkInternal()
            onDone()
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

    fun redownloadRestoredTracks(trackIds: List<String>) {
        _restoreResult.value = null
        val distinctIds = trackIds.distinct()
        if (distinctIds.isEmpty()) return
        viewModelScope.launch {
            _isCloudSyncBusy.value = true
            try {
                val tracksToDownload = distinctIds
                    .mapNotNull { id -> audioRepository.getTrackById(id) }
                    .filter { track ->
                        track.sourceType != AudioSourceType.LOCAL &&
                            !track.hasOfflineCopy &&
                            track.downloadStatus != DownloadStatus.DOWNLOADED
                    }
                if (tracksToDownload.isNotEmpty()) {
                    offlineDownloadManager.downloadTracks(tracksToDownload)
                }
            } catch (_: Exception) {
            } finally {
                _isCloudSyncBusy.value = false
            }
        }
    }

    fun onYouTubeLoginSuccess(cookie: String) {
        if (cookie.isBlank()) return
        youTubeStreamExtractor.invalidateAllCache()
        viewModelScope.launch {
            youTubeAuthHeaderProvider.persistSession(cookie)
        }
    }

    fun disconnectYouTube() {
        youTubeStreamExtractor.invalidateAllCache()
        viewModelScope.launch {
            youTubeAuthHeaderProvider.clearPersistedSession()
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            pendingCloudAction = PendingCloudAction.SIGN_IN_ONLY
            _isCloudSyncBusy.value = true
            when (val outcome = googleAuthManager.signInAndAuthorizeDrive(activityContext)) {
                is DriveAuthOutcome.Authorized -> {
                    completeAuthorizedFlow(outcome.accessToken, outcome.account)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _pendingResolutionIntent.value = outcome.pendingIntent
                }
                DriveAuthOutcome.Cancelled -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                }
                is DriveAuthOutcome.Error -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                }
            }
        }
    }

    fun backupToGoogleDrive(activityContext: Context) {
        launchCloudAction(activityContext, PendingCloudAction.UPLOAD_TO_DRIVE)
    }

    fun restoreFromGoogleDrive(activityContext: Context) {
        launchCloudAction(activityContext, PendingCloudAction.RESTORE_FROM_DRIVE)
    }

    fun onAuthorizationIntentResult(resultCode: Int, data: Intent?) {
        viewModelScope.launch {
            when (val outcome = googleAuthManager.handleAuthorizationIntentResult(resultCode, data)) {
                is DriveAuthOutcome.Authorized -> {
                    completeAuthorizedFlow(outcome.accessToken, outcome.account)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _pendingResolutionIntent.value = outcome.pendingIntent
                }
                DriveAuthOutcome.Cancelled -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                }
                is DriveAuthOutcome.Error -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                }
            }
        }
    }

    fun signOutGoogle() {
        youTubeStreamExtractor.invalidateAllCache()
        viewModelScope.launch {
            googleAuthManager.signOut()
            youTubeAuthHeaderProvider.clearPersistedSession()
            pendingCloudAction = PendingCloudAction.NONE
        }
    }

    fun consumeResolutionIntent() {
        _pendingResolutionIntent.value = null
    }

    fun dismissRestoreResult() {
        _restoreResult.value = null
    }

    private fun launchCloudAction(activityContext: Context, action: PendingCloudAction) {
        viewModelScope.launch {
            pendingCloudAction = action
            _isCloudSyncBusy.value = true
            when (val outcome = googleAuthManager.authorizeDriveAppData(activityContext)) {
                is DriveAuthOutcome.Authorized -> {
                    completeAuthorizedFlow(outcome.accessToken, outcome.account)
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    _pendingResolutionIntent.value = outcome.pendingIntent
                }
                DriveAuthOutcome.Cancelled -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                }
                is DriveAuthOutcome.Error -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                }
            }
        }
    }

    private suspend fun completeAuthorizedFlow(
        accessToken: String,
        accountFromToken: GoogleAccountInfo?,
        allowRetryOn401: Boolean = true
    ) {
        val action = pendingCloudAction
        try {
            val driveProfile = if (
                accountFromToken == null ||
                accountFromToken.email.isBlank() ||
                accountFromToken.displayName.isNullOrBlank() ||
                accountFromToken.photoUrl.isNullOrBlank()
            ) {
                googleDriveSyncManager.fetchUserInfo(accessToken)
            } else {
                null
            }
            val resolvedProfile = mergeAccountProfiles(accountFromToken, driveProfile)
            googleAuthManager.ensureStoredAccountProfile(resolvedProfile)

            when (action) {
                PendingCloudAction.SIGN_IN_ONLY, PendingCloudAction.NONE -> Unit
                PendingCloudAction.UPLOAD_TO_DRIVE -> {
                    val jsonContent = backupManager.createBackupJson()
                    googleDriveSyncManager.uploadBackup(accessToken, jsonContent)
                }
                PendingCloudAction.RESTORE_FROM_DRIVE -> {
                    val jsonContent = googleDriveSyncManager.downloadBackup(accessToken)
                    if (!jsonContent.isNullOrBlank()) {
                        val result = backupManager.restoreFromJson(jsonContent)
                        _restoreResult.value = result
                        refreshStorageAndJunkInternal()
                    }
                }
            }
            pendingCloudAction = PendingCloudAction.NONE
            _isCloudSyncBusy.value = false
        } catch (_: DriveUnauthorizedException) {
            if (allowRetryOn401) {
                when (val refreshOutcome = googleAuthManager.authorizeDriveAppData()) {
                    is DriveAuthOutcome.Authorized -> {
                        completeAuthorizedFlow(
                            accessToken = refreshOutcome.accessToken,
                            accountFromToken = refreshOutcome.account,
                            allowRetryOn401 = false
                        )
                        return
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        _pendingResolutionIntent.value = refreshOutcome.pendingIntent
                        return
                    }
                    else -> {
                        pendingCloudAction = PendingCloudAction.NONE
                        _isCloudSyncBusy.value = false
                    }
                }
            } else {
                pendingCloudAction = PendingCloudAction.NONE
                _isCloudSyncBusy.value = false
            }
        } catch (_: Exception) {
            pendingCloudAction = PendingCloudAction.NONE
            _isCloudSyncBusy.value = false
        }
    }

    private fun mergeAccountProfiles(
        primary: GoogleAccountInfo?,
        secondary: GoogleAccountInfo?
    ): GoogleAccountInfo? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        val email = primary.email.ifBlank { secondary.email }
        return GoogleAccountInfo(
            email = email,
            displayName = primary.displayName?.takeIf { it.isNotBlank() } ?: secondary.displayName,
            photoUrl = primary.photoUrl?.takeIf { it.isNotBlank() } ?: secondary.photoUrl
        )
    }
}
