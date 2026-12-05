package com.halo.player.di

import com.halo.player.core.backup.BackupStore
import com.halo.player.core.backup.RoomBackupStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupModule {

    @Binds
    @Singleton
    abstract fun bindBackupStore(impl: RoomBackupStore): BackupStore
}
