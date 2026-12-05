package com.halo.player.di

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
}
