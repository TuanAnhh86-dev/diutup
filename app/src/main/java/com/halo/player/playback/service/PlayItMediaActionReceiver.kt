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
            val isYt = service.isYouTubeModeActive || (!YouTubeBackgroundEngine.currentTitle.value.isNullOrBlank() && YouTubeBackgroundEngine.currentTitle.value != "Sẵn sàng đồng hành")
            if (isYt) {
                service.isYouTubeModeActive = true
            }
            when (action) {
                PlayItNotificationHelper.ACTION_PLAY_PAUSE -> {
                    if (isYt) {
                        YouTubeBackgroundEngine.togglePlayPause(context)
                    } else {
                        service.playerManager.togglePlayPause()
                    }
                }
                PlayItNotificationHelper.ACTION_PREVIOUS -> {
                    if (isYt) {
                        YouTubeBackgroundEngine.playPrevious()
                    } else {
                        service.playerManager.playPrevious()
                    }
                }
                PlayItNotificationHelper.ACTION_NEXT -> {
                    if (isYt) {
                        YouTubeBackgroundEngine.playNext()
                    } else {
                        service.playerManager.playNext()
                    }
                }
                PlayItNotificationHelper.ACTION_OPEN_CONTENT -> {
                    if (isYt) {
                        val vid = YouTubeBackgroundEngine.currentVideoId.value
                        val curSec = YouTubeBackgroundEngine.currentTimeSeconds.value
                        YouTubeBackgroundEngine.pause()
                        if (!vid.isNullOrBlank()) {
                            YouTubeBackgroundEngine.syncToOfficialYouTube(context, vid, curSec)
                        } else {
                            val launchIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                            if (launchIntent != null) {
                                launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                context.startActivity(launchIntent)
                            }
                        }
                    } else {
                        val mainIntent = Intent(context, com.halo.player.MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        context.startActivity(mainIntent)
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
