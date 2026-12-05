package com.halo.player.playback.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.halo.player.MainActivity
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.PlaybackRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class PlayItMediaActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var playbackRepository: PlaybackRepository

    @Inject
    lateinit var audioRepository: AudioRepository

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        when (action) {
            PlayItNotificationHelper.ACTION_PLAY_PAUSE -> {
                playbackRepository.togglePlayPause()
            }
            PlayItNotificationHelper.ACTION_PREVIOUS -> {
                playbackRepository.playPrevious()
            }
            PlayItNotificationHelper.ACTION_NEXT -> {
                playbackRepository.playNext()
            }
            PlayItNotificationHelper.ACTION_OPEN_CONTENT -> {
                val mainIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                context.startActivity(mainIntent)
            }
            PlayItNotificationHelper.ACTION_FAVORITE -> {
                val track = playbackRepository.playbackState.value.currentTrack ?: return
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        audioRepository.toggleFavorite(track.id, !track.isFavorite)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
