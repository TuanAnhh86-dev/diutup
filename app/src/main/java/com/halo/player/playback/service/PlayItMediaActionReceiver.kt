package com.halo.player.playback.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.halo.player.HaloApplication
import com.halo.player.companion.youtube.YouTubeBackgroundEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PlayItMediaActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val service = HaloPlaybackService.instance

        if (service != null) {
            when (action) {
                PlayItNotificationHelper.ACTION_PLAY_PAUSE -> {
                    if (service.isYouTubeModeActive) {
                        YouTubeBackgroundEngine.togglePlayPause(context)
                    } else {
                        service.playerManager.togglePlayPause()
                    }
                }
                PlayItNotificationHelper.ACTION_PREVIOUS -> {
                    if (service.isYouTubeModeActive) {
                        YouTubeBackgroundEngine.playPrevious()
                    } else {
                        service.playerManager.playPrevious()
                    }
                }
                PlayItNotificationHelper.ACTION_NEXT -> {
                    if (service.isYouTubeModeActive) {
                        YouTubeBackgroundEngine.playNext()
                    } else {
                        service.playerManager.playNext()
                    }
                }
                PlayItNotificationHelper.ACTION_FAVORITE -> {
                    val track = service.playerManager.playbackState.value.currentTrack
                    if (track != null) {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                HaloApplication.instance.audioRepository.toggleFavorite(track.id, !track.isFavorite)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                }
            }
        } else {
            val serviceIntent = Intent(context, HaloPlaybackService::class.java).apply {
                this.action = action
            }
            try {
                ContextCompat.startForegroundService(context, serviceIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
