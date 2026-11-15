package com.halo.player

import android.app.Application
import com.halo.player.core.database.AppDatabase
import com.halo.player.companion.media.MediaSessionCompanion
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.core.datastore.PlayItOverlayPreferencesImpl
import com.halo.player.core.datastore.PlayItPreferencesRepository
import com.halo.player.data.repository.AudioRepositoryImpl
import com.halo.player.data.repository.HistoryRepositoryImpl
import com.halo.player.data.repository.PlaylistRepositoryImpl
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.domain.repository.PlaylistRepository
import com.halo.player.domain.usecase.PlayQueueUseCase
import com.halo.player.domain.usecase.PlayTrackUseCase
import com.halo.player.domain.usecase.PlaylistUseCases
import com.halo.player.domain.usecase.ScanLocalMediaUseCase
import com.halo.player.integration.local.LocalMediaStoreScanner
import com.halo.player.playback.controller.PlaybackConnectionManager
import com.halo.player.smart.timer.SleepTimerManager

class HaloApplication : Application() {

    lateinit var appDatabase: AppDatabase
        private set

    lateinit var preferences: HaloPreferences
        private set

    lateinit var audioRepository: AudioRepository
        private set

    lateinit var playlistRepository: PlaylistRepository
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    lateinit var playbackRepository: PlaybackRepository
        private set

    lateinit var sleepTimerManager: SleepTimerManager
        private set

    lateinit var playTrackUseCase: PlayTrackUseCase
        private set

    lateinit var playQueueUseCase: PlayQueueUseCase
        private set

    lateinit var scanLocalMediaUseCase: ScanLocalMediaUseCase
        private set

    lateinit var playlistUseCases: PlaylistUseCases
        private set

    lateinit var mediaSessionCompanion: MediaSessionCompanion
        private set

    lateinit var overlayPreferences: PlayItPreferencesRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        appDatabase = AppDatabase.getInstance(this)
        preferences = HaloPreferences(this)

        val localScanner = LocalMediaStoreScanner(this)
        audioRepository = AudioRepositoryImpl(appDatabase.trackDao(), localScanner)
        playlistRepository = PlaylistRepositoryImpl(appDatabase.playlistDao())
        historyRepository = HistoryRepositoryImpl(appDatabase.historyDao())
        playbackRepository = PlaybackConnectionManager(this)

        sleepTimerManager = SleepTimerManager(playbackRepository)

        playTrackUseCase = PlayTrackUseCase(playbackRepository, historyRepository)
        playQueueUseCase = PlayQueueUseCase(playbackRepository, historyRepository)
        scanLocalMediaUseCase = ScanLocalMediaUseCase(audioRepository)
        playlistUseCases = PlaylistUseCases(playlistRepository)

        mediaSessionCompanion = MediaSessionCompanion(this)
        overlayPreferences = PlayItOverlayPreferencesImpl(this)
    }

    companion object {
        lateinit var instance: HaloApplication
            private set
    }
}
