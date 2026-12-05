package com.halo.player.ui.settings

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.download.OfflineDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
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
    private val backupManager: BackupManager,
    private val googleAuthManager: GoogleAuthManager,
    private val googleDriveSyncManager: GoogleDriveSyncManager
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

    val googleAccount: StateFlow<GoogleAccountInfo?> = googleAuthManager.googleAccountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastCloudSyncAt: StateFlow<Long> = googleAuthManager.lastCloudSyncAtFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _offlineStorageBytes = MutableStateFlow(0L)
    val offlineStorageBytes: StateFlow<Long> = _offlineStorageBytes.asStateFlow()

    private val _isLocalBackupBusy = MutableStateFlow(false)
    val isLocalBackupBusy: StateFlow<Boolean> = _isLocalBackupBusy.asStateFlow()

    private val _isCloudSyncBusy = MutableStateFlow(false)
    val isCloudSyncBusy: StateFlow<Boolean> = _isCloudSyncBusy.asStateFlow()

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    private val _restoreResult = MutableStateFlow<RestoreResult?>(null)
    val restoreResult: StateFlow<RestoreResult?> = _restoreResult.asStateFlow()

    private val _pendingResolutionIntent = MutableStateFlow<PendingIntent?>(null)
    val pendingResolutionIntent: StateFlow<PendingIntent?> = _pendingResolutionIntent.asStateFlow()

    private var pendingCloudAction: PendingCloudAction = PendingCloudAction.NONE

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

    fun exportBackupToUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            _isLocalBackupBusy.value = true
            try {
                val jsonContent = backupManager.createBackupJson()
                withContext(Dispatchers.IO) {
                    val out = contentResolver.openOutputStream(uri)
                        ?: throw IOException("Không thể mở tệp đích để ghi dữ liệu.")
                    out.use { stream ->
                        stream.write(jsonContent.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                }
                _backupMessage.value = "Đã xuất file sao lưu (.json) thành công"
            } catch (e: Exception) {
                _backupMessage.value = "Xuất file sao lưu thất bại: ${e.localizedMessage ?: "Lỗi không xác định"}"
            } finally {
                _isLocalBackupBusy.value = false
            }
        }
    }

    fun importBackupFromUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            _isLocalBackupBusy.value = true
            try {
                val jsonString = withContext(Dispatchers.IO) {
                    val input = contentResolver.openInputStream(uri)
                        ?: throw IOException("Không thể đọc tệp sao lưu đã chọn.")
                    input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                val result = backupManager.restoreFromJson(jsonString)
                _restoreResult.value = result
                _offlineStorageBytes.value = offlineDownloadManager.getOfflineStorageBytes()
            } catch (e: Exception) {
                _backupMessage.value = "File sao lưu không hợp lệ hoặc bị hỏng: ${e.localizedMessage ?: "Lỗi cú pháp JSON"}"
            } finally {
                _isLocalBackupBusy.value = false
            }
        }
    }

    fun redownloadRestoredTracks(trackIds: List<String>) {
        if (trackIds.isEmpty()) {
            _restoreResult.value = null
            return
        }
        viewModelScope.launch {
            _isLocalBackupBusy.value = true
            try {
                val tracksToDownload = trackIds.mapNotNull { id -> audioRepository.getTrackById(id) }
                if (tracksToDownload.isNotEmpty()) {
                    offlineDownloadManager.downloadTracks(tracksToDownload)
                    _backupMessage.value = "Đã đưa ${tracksToDownload.size} bài hát vào hàng đợi tải ngoại tuyến"
                } else {
                    _backupMessage.value = "Không có bài hát mới cần tải lại"
                }
            } catch (e: Exception) {
                _backupMessage.value = "Không thể xếp hàng tải lại: ${e.localizedMessage ?: "Lỗi"}"
            } finally {
                _restoreResult.value = null
                _isLocalBackupBusy.value = false
            }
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
                    _backupMessage.value = outcome.message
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
                    _backupMessage.value = "Đã hủy cấp quyền Google Drive"
                }
                is DriveAuthOutcome.Error -> {
                    pendingCloudAction = PendingCloudAction.NONE
                    _isCloudSyncBusy.value = false
                    _backupMessage.value = outcome.message
                }
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            googleAuthManager.signOut()
            pendingCloudAction = PendingCloudAction.NONE
            _backupMessage.value = "Đã đăng xuất tài khoản Google"
        }
    }

    fun consumeResolutionIntent() {
        _pendingResolutionIntent.value = null
    }

    fun clearBackupMessage() {
        _backupMessage.value = null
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
                    _backupMessage.value = outcome.message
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
            val resolvedProfile = accountFromToken ?: googleDriveSyncManager.fetchUserInfo(accessToken)
            googleAuthManager.ensureStoredAccountProfile(resolvedProfile)

            when (action) {
                PendingCloudAction.SIGN_IN_ONLY, PendingCloudAction.NONE -> {
                    _backupMessage.value = "Đã kết nối tài khoản Google Drive"
                }
                PendingCloudAction.UPLOAD_TO_DRIVE -> {
                    val jsonContent = backupManager.createBackupJson()
                    googleDriveSyncManager.uploadBackup(accessToken, jsonContent)
                    _backupMessage.value = "Đã sao lưu dữ liệu lên Google Drive thành công"
                }
                PendingCloudAction.RESTORE_FROM_DRIVE -> {
                    val jsonContent = googleDriveSyncManager.downloadBackup(accessToken)
                    if (jsonContent.isNullOrBlank()) {
                        _backupMessage.value = "Chưa tìm thấy bản sao lưu nào trên Google Drive của bạn"
                    } else {
                        val result = backupManager.restoreFromJson(jsonContent)
                        _restoreResult.value = result
                        _offlineStorageBytes.value = offlineDownloadManager.getOfflineStorageBytes()
                    }
                }
            }
            pendingCloudAction = PendingCloudAction.NONE
            _isCloudSyncBusy.value = false
        } catch (unauthorized: DriveUnauthorizedException) {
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
                        _backupMessage.value = unauthorized.message
                    }
                }
            } else {
                pendingCloudAction = PendingCloudAction.NONE
                _isCloudSyncBusy.value = false
                _backupMessage.value = unauthorized.message
            }
        } catch (e: Exception) {
            pendingCloudAction = PendingCloudAction.NONE
            _isCloudSyncBusy.value = false
            _backupMessage.value = "Đồng bộ Google Drive thất bại: ${e.localizedMessage ?: "Lỗi mạng"}"
        }
    }
}
