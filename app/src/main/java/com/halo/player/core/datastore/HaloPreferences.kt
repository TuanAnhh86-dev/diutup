package com.halo.player.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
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
        val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        val KEY_PAUSE_ON_HEADPHONE_DISCONNECT = booleanPreferencesKey("pause_on_headphone_disconnect")
        val KEY_SLEEP_TIMER_FADING = booleanPreferencesKey("sleep_timer_fading")
    }

    val seekIntervalFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_SEEK_INTERVAL] ?: 10
    }

    val defaultPlaybackSpeedFlow: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[KEY_PLAYBACK_SPEED] ?: 1.0f
    }

    val isDarkModeFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_DARK_MODE] ?: true // Dark-first design
    }

    val pauseOnHeadphoneDisconnectFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_PAUSE_ON_HEADPHONE_DISCONNECT] ?: true
    }

    val sleepTimerFadingFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SLEEP_TIMER_FADING] ?: true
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

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DARK_MODE] = enabled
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
}
