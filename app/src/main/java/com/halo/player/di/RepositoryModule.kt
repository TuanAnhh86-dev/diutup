package com.halo.player.di

import com.halo.player.companion.media.MediaSessionCompanion
import com.halo.player.companion.media.MediaSessionCompanionController
import com.halo.player.core.datastore.PlayItOverlayPreferencesImpl
import com.halo.player.core.datastore.PlayItPreferencesRepository
import com.halo.player.data.repository.AudioRepositoryImpl
import com.halo.player.data.repository.HistoryRepositoryImpl
import com.halo.player.data.repository.PlaylistRepositoryImpl
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.domain.repository.PlaylistRepository
import com.halo.player.playback.controller.PlaybackConnectionManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAudioRepository(
        impl: AudioRepositoryImpl
    ): AudioRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistRepository(
        impl: PlaylistRepositoryImpl
    ): PlaylistRepository

    @Binds
    @Singleton
    abstract fun bindHistoryRepository(
        impl: HistoryRepositoryImpl
    ): HistoryRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackRepository(
        impl: PlaybackConnectionManager
    ): PlaybackRepository

    @Binds
    @Singleton
    abstract fun bindPlayItPreferencesRepository(
        impl: PlayItOverlayPreferencesImpl
    ): PlayItPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindMediaSessionCompanionController(
        impl: MediaSessionCompanion
    ): MediaSessionCompanionController
}
