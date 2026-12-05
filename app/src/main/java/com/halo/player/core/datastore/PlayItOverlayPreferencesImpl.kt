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

private val Context.overlayDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "play_it_overlay_prefs"
)

@Singleton
class PlayItOverlayPreferencesImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : PlayItPreferencesRepository {

    private object Keys {
        val BUBBLE_SIZE_SCALE = floatPreferencesKey("bubble_size_scale")
        val BUBBLE_ALPHA = floatPreferencesKey("bubble_alpha")
        val EDGE_SNAPPING = booleanPreferencesKey("edge_snapping")
        val AUTO_HIDE_TIMEOUT = intPreferencesKey("auto_hide_timeout_seconds")
        val LAST_BUBBLE_X = intPreferencesKey("last_bubble_x")
        val LAST_BUBBLE_Y = intPreferencesKey("last_bubble_y")
        val PRIORITIZE_YOUTUBE = booleanPreferencesKey("prioritize_youtube")
    }

    override val overlayPreferences: Flow<PlayItOverlayPreferences> =
        context.overlayDataStore.data.map { prefs ->
            PlayItOverlayPreferences(
                bubbleSizeScale = prefs[Keys.BUBBLE_SIZE_SCALE] ?: 1.0f,
                bubbleAlpha = prefs[Keys.BUBBLE_ALPHA] ?: 0.9f,
                edgeSnapping = prefs[Keys.EDGE_SNAPPING] ?: true,
                autoHideTimeoutSeconds = prefs[Keys.AUTO_HIDE_TIMEOUT] ?: 0,
                lastBubbleX = prefs[Keys.LAST_BUBBLE_X] ?: 30,
                lastBubbleY = prefs[Keys.LAST_BUBBLE_Y] ?: 300,
                prioritizeYouTube = prefs[Keys.PRIORITIZE_YOUTUBE] ?: true
            )
        }

    override suspend fun updateBubblePosition(x: Int, y: Int) {
        context.overlayDataStore.edit { prefs ->
            prefs[Keys.LAST_BUBBLE_X] = x
            prefs[Keys.LAST_BUBBLE_Y] = y
        }
    }

    override suspend fun updateBubbleSize(scale: Float) {
        context.overlayDataStore.edit { prefs ->
            prefs[Keys.BUBBLE_SIZE_SCALE] = scale
        }
    }

    override suspend fun updateBubbleAlpha(alpha: Float) {
        context.overlayDataStore.edit { prefs ->
            prefs[Keys.BUBBLE_ALPHA] = alpha
        }
    }

    override suspend fun updateEdgeSnapping(enabled: Boolean) {
        context.overlayDataStore.edit { prefs ->
            prefs[Keys.EDGE_SNAPPING] = enabled
        }
    }

    override suspend fun updateAutoHide(seconds: Int) {
        context.overlayDataStore.edit { prefs ->
            prefs[Keys.AUTO_HIDE_TIMEOUT] = seconds
        }
    }

    override suspend fun updatePrioritizeYouTube(enabled: Boolean) {
        context.overlayDataStore.edit { prefs ->
            prefs[Keys.PRIORITIZE_YOUTUBE] = enabled
        }
    }
}
