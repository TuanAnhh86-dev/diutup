package com.halo.player.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.halo.player.core.backup.BackupSettings
import com.halo.player.core.backup.cloud.GoogleAccountInfo
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.OverlayDisplayMode
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "halo_preferences")

@Singleton
class HaloPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        val KEY_SEEK_INTERVAL = intPreferencesKey("seek_interval")
        val KEY_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        val KEY_PAUSE_ON_HEADPHONE_DISCONNECT = booleanPreferencesKey("pause_on_headphone_disconnect")
        val KEY_SLEEP_TIMER_FADING = booleanPreferencesKey("sleep_timer_fading")
        val KEY_FLOATING_BUBBLE_ENABLED = booleanPreferencesKey("floating_bubble_enabled")
        val KEY_OVERLAY_DISPLAY_MODE = stringPreferencesKey("overlay_display_mode")
        val KEY_ISLAND_TOP_OFFSET_DP = intPreferencesKey("island_top_offset_dp")
        val KEY_ISLAND_ONLY_IN_BACKGROUND = booleanPreferencesKey("island_only_in_background")
        val KEY_AUDIO_DOWNLOAD_QUALITY = stringPreferencesKey("audio_download_quality")
        val KEY_WIFI_ONLY_DOWNLOAD = booleanPreferencesKey("wifi_only_download")
        val KEY_GOOGLE_ACCOUNT_EMAIL = stringPreferencesKey("google_account_email")
        val KEY_GOOGLE_ACCOUNT_NAME = stringPreferencesKey("google_account_name")
        val KEY_GOOGLE_ACCOUNT_PHOTO = stringPreferencesKey("google_account_photo")
        val KEY_LAST_CLOUD_SYNC_AT = longPreferencesKey("last_cloud_sync_at")
        val KEY_YOUTUBE_COOKIE = stringPreferencesKey("youtube_cookie")
        val KEY_YOUTUBE_VISITOR_DATA = stringPreferencesKey("youtube_visitor_data")
        val KEY_SHARE_TARGET_PLAYLIST_ID = longPreferencesKey("share_target_playlist_id")
        val KEY_SHARE_AUTO_SYNC_DRIVE = booleanPreferencesKey("share_auto_sync_drive")
        val KEY_SHARE_AUTO_DOWNLOAD = booleanPreferencesKey("share_auto_download")
        val KEY_SHARE_ASK_PLAYLIST = booleanPreferencesKey("share_ask_playlist")
        val KEY_DRIVE_QUEUE_AUTO_SYNC = booleanPreferencesKey("drive_queue_auto_sync")
        val KEY_LAST_QUEUE_SYNC_AT = longPreferencesKey("last_queue_sync_at")
    }

    val seekIntervalFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_SEEK_INTERVAL] ?: 10
    }

    val defaultPlaybackSpeedFlow: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[KEY_PLAYBACK_SPEED] ?: 1.0f
    }

    val pauseOnHeadphoneDisconnectFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_PAUSE_ON_HEADPHONE_DISCONNECT] ?: true
    }

    val sleepTimerFadingFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SLEEP_TIMER_FADING] ?: true
    }

    val floatingBubbleEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_FLOATING_BUBBLE_ENABLED] ?: false
    }

    val overlayDisplayModeFlow: Flow<OverlayDisplayMode> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_OVERLAY_DISPLAY_MODE]
        runCatching {
            if (raw.isNullOrBlank()) OverlayDisplayMode.ORIGIN_ISLAND else OverlayDisplayMode.valueOf(raw)
        }.getOrDefault(OverlayDisplayMode.ORIGIN_ISLAND)
    }

    val islandTopOffsetDpFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        (preferences[KEY_ISLAND_TOP_OFFSET_DP] ?: 6).coerceIn(0, 48)
    }

    val islandOnlyInBackgroundFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_ISLAND_ONLY_IN_BACKGROUND] ?: true
    }

    val shareTargetPlaylistIdFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_SHARE_TARGET_PLAYLIST_ID] ?: -1L
    }

    val shareAutoSyncDriveFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SHARE_AUTO_SYNC_DRIVE] ?: true
    }

    val shareAutoDownloadFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SHARE_AUTO_DOWNLOAD] ?: false
    }

    val shareAskPlaylistFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SHARE_ASK_PLAYLIST] ?: false
    }

    val driveQueueAutoSyncFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_DRIVE_QUEUE_AUTO_SYNC] ?: true
    }

    val lastQueueSyncAtFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_LAST_QUEUE_SYNC_AT] ?: 0L
    }

    val audioDownloadQualityFlow: Flow<AudioQuality> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_AUDIO_DOWNLOAD_QUALITY]
        when {
            raw.isNullOrBlank() -> AudioQuality.MEDIUM_128K
            raw == "LOW_64K" -> AudioQuality.ULTRA_LIGHT
            else -> runCatching { AudioQuality.valueOf(raw) }.getOrDefault(AudioQuality.MEDIUM_128K)
        }
    }

    val wifiOnlyDownloadFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_WIFI_ONLY_DOWNLOAD] ?: false
    }

    val googleAccountFlow: Flow<GoogleAccountInfo?> = context.dataStore.data.map { preferences ->
        val email = preferences[KEY_GOOGLE_ACCOUNT_EMAIL]?.takeIf { it.isNotBlank() }
            ?: return@map null
        GoogleAccountInfo(
            email = email,
            displayName = preferences[KEY_GOOGLE_ACCOUNT_NAME]?.takeIf { it.isNotBlank() },
            photoUrl = preferences[KEY_GOOGLE_ACCOUNT_PHOTO]?.takeIf { it.isNotBlank() }
        )
    }

    val lastCloudSyncAtFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_LAST_CLOUD_SYNC_AT] ?: 0L
    }

    val youTubeCookieFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[KEY_YOUTUBE_COOKIE].orEmpty()
    }

    val youTubeVisitorDataFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[KEY_YOUTUBE_VISITOR_DATA].orEmpty()
    }

    val isYouTubeLoggedInFlow: Flow<Boolean> = youTubeCookieFlow.map { cookie ->
        !YouTubeAuthHeaderProvider.parseSapisid(cookie).isNullOrBlank()
    }

    suspend fun setSeekInterval(seconds: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SEEK_INTERVAL] = seconds
        }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PLAYBACK_SPEED] = speed
        }
    }

    suspend fun setPauseOnHeadphoneDisconnect(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PAUSE_ON_HEADPHONE_DISCONNECT] = enabled
        }
    }

    suspend fun setSleepTimerFading(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SLEEP_TIMER_FADING] = enabled
        }
    }

    suspend fun setFloatingBubbleEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_FLOATING_BUBBLE_ENABLED] = enabled
        }
    }

    suspend fun setOverlayDisplayMode(mode: OverlayDisplayMode) {
        context.dataStore.edit { preferences ->
            preferences[KEY_OVERLAY_DISPLAY_MODE] = mode.name
        }
    }

    suspend fun setIslandTopOffsetDp(offsetDp: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ISLAND_TOP_OFFSET_DP] = offsetDp.coerceIn(0, 48)
        }
    }

    suspend fun setIslandOnlyInBackground(onlyInBackground: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ISLAND_ONLY_IN_BACKGROUND] = onlyInBackground
        }
    }

    suspend fun setShareTargetPlaylistId(playlistId: Long) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SHARE_TARGET_PLAYLIST_ID] = playlistId
        }
    }

    suspend fun setShareAutoSyncDrive(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SHARE_AUTO_SYNC_DRIVE] = enabled
        }
    }

    suspend fun setShareAutoDownload(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SHARE_AUTO_DOWNLOAD] = enabled
        }
    }

    suspend fun setShareAskPlaylist(ask: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SHARE_ASK_PLAYLIST] = ask
        }
    }

    suspend fun setDriveQueueAutoSync(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DRIVE_QUEUE_AUTO_SYNC] = enabled
        }
    }

    suspend fun setLastQueueSyncAt(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            if (timestampMs <= 0L) {
                preferences.remove(KEY_LAST_QUEUE_SYNC_AT)
            } else {
                preferences[KEY_LAST_QUEUE_SYNC_AT] = timestampMs
            }
        }
    }

    suspend fun setAudioDownloadQuality(quality: AudioQuality) {
        context.dataStore.edit { preferences ->
            preferences[KEY_AUDIO_DOWNLOAD_QUALITY] = quality.name
        }
    }

    suspend fun setWifiOnlyDownload(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_WIFI_ONLY_DOWNLOAD] = enabled
        }
    }

    suspend fun setGoogleAccount(account: GoogleAccountInfo?) {
        context.dataStore.edit { preferences ->
            if (account == null || account.email.isBlank()) {
                preferences.remove(KEY_GOOGLE_ACCOUNT_EMAIL)
                preferences.remove(KEY_GOOGLE_ACCOUNT_NAME)
                preferences.remove(KEY_GOOGLE_ACCOUNT_PHOTO)
            } else {
                val previousEmail = preferences[KEY_GOOGLE_ACCOUNT_EMAIL]
                val sameEmail = previousEmail.equals(account.email, ignoreCase = true)
                preferences[KEY_GOOGLE_ACCOUNT_EMAIL] = account.email
                if (!account.displayName.isNullOrBlank()) {
                    preferences[KEY_GOOGLE_ACCOUNT_NAME] = account.displayName
                } else if (!sameEmail) {
                    preferences.remove(KEY_GOOGLE_ACCOUNT_NAME)
                }
                if (!account.photoUrl.isNullOrBlank()) {
                    preferences[KEY_GOOGLE_ACCOUNT_PHOTO] = account.photoUrl
                } else if (!sameEmail) {
                    preferences.remove(KEY_GOOGLE_ACCOUNT_PHOTO)
                }
            }
        }
    }

    suspend fun setLastCloudSyncAt(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            if (timestampMs <= 0L) {
                preferences.remove(KEY_LAST_CLOUD_SYNC_AT)
            } else {
                preferences[KEY_LAST_CLOUD_SYNC_AT] = timestampMs
            }
        }
    }

    suspend fun setYouTubeCookie(cookie: String) {
        context.dataStore.edit { preferences ->
            val trimmed = cookie.trim()
            if (trimmed.isEmpty()) {
                preferences.remove(KEY_YOUTUBE_COOKIE)
            } else {
                preferences[KEY_YOUTUBE_COOKIE] = trimmed
            }
        }
    }

    suspend fun setYouTubeVisitorData(visitorData: String) {
        context.dataStore.edit { preferences ->
            val trimmed = visitorData.trim()
            if (trimmed.isEmpty()) {
                preferences.remove(KEY_YOUTUBE_VISITOR_DATA)
            } else {
                preferences[KEY_YOUTUBE_VISITOR_DATA] = trimmed
            }
        }
    }

    suspend fun clearYouTubeSession() {
        context.dataStore.edit { preferences ->
            preferences.remove(KEY_YOUTUBE_COOKIE)
            preferences.remove(KEY_YOUTUBE_VISITOR_DATA)
        }
    }

    suspend fun getYouTubeAuthSnapshot(): Pair<String, String> {
        val prefs = context.dataStore.data.first()
        return prefs[KEY_YOUTUBE_COOKIE].orEmpty() to prefs[KEY_YOUTUBE_VISITOR_DATA].orEmpty()
    }

    suspend fun getBackupSettingsSnapshot(): BackupSettings {
        val prefs = context.dataStore.data.first()
        val rawQuality = prefs[KEY_AUDIO_DOWNLOAD_QUALITY]
        val quality = when {
            rawQuality.isNullOrBlank() -> AudioQuality.MEDIUM_128K
            rawQuality == "LOW_64K" -> AudioQuality.ULTRA_LIGHT
            else -> runCatching { AudioQuality.valueOf(rawQuality) }.getOrDefault(AudioQuality.MEDIUM_128K)
        }
        return BackupSettings(
            seekInterval = prefs[KEY_SEEK_INTERVAL] ?: 10,
            defaultPlaybackSpeed = prefs[KEY_PLAYBACK_SPEED] ?: 1.0f,
            audioDownloadQuality = quality.name,
            wifiOnlyDownload = prefs[KEY_WIFI_ONLY_DOWNLOAD] ?: false,
            sleepTimerFading = prefs[KEY_SLEEP_TIMER_FADING] ?: true
        )
    }

    suspend fun applyBackupSettings(settings: BackupSettings) {
        val normalizedQuality = when {
            settings.audioDownloadQuality == "LOW_64K" -> AudioQuality.ULTRA_LIGHT
            else -> runCatching { AudioQuality.valueOf(settings.audioDownloadQuality) }
                .getOrDefault(AudioQuality.MEDIUM_128K)
        }
        val safeSeekInterval = settings.seekInterval.coerceIn(5, 60)
        val safeSpeed = settings.defaultPlaybackSpeed.coerceIn(0.5f, 3.0f)

        context.dataStore.edit { preferences ->
            preferences[KEY_SEEK_INTERVAL] = safeSeekInterval
            preferences[KEY_PLAYBACK_SPEED] = safeSpeed
            preferences[KEY_AUDIO_DOWNLOAD_QUALITY] = normalizedQuality.name
            preferences[KEY_WIFI_ONLY_DOWNLOAD] = settings.wifiOnlyDownload
            preferences[KEY_SLEEP_TIMER_FADING] = settings.sleepTimerFading
        }
    }
}
