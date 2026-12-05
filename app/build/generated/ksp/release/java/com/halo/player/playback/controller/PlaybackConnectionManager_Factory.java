package com.halo.player.playback.controller;

import android.content.Context;
import com.halo.player.core.database.dao.PlaybackStateDao;
import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.playback.queue.QueueManager;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata("dagger.hilt.android.qualifiers.ApplicationContext")
@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava",
    "cast",
    "deprecation",
    "nullness:initialization.field.uninitialized"
})
public final class PlaybackConnectionManager_Factory implements Factory<PlaybackConnectionManager> {
  private final Provider<Context> contextProvider;

  private final Provider<QueueManager> queueManagerProvider;

  private final Provider<PlaybackStateDao> playbackStateDaoProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  public PlaybackConnectionManager_Factory(Provider<Context> contextProvider,
      Provider<QueueManager> queueManagerProvider,
      Provider<PlaybackStateDao> playbackStateDaoProvider,
      Provider<AudioRepository> audioRepositoryProvider) {
    this.contextProvider = contextProvider;
    this.queueManagerProvider = queueManagerProvider;
    this.playbackStateDaoProvider = playbackStateDaoProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
  }

  @Override
  public PlaybackConnectionManager get() {
    return newInstance(contextProvider.get(), queueManagerProvider.get(), playbackStateDaoProvider.get(), audioRepositoryProvider.get());
  }

  public static PlaybackConnectionManager_Factory create(Provider<Context> contextProvider,
      Provider<QueueManager> queueManagerProvider,
      Provider<PlaybackStateDao> playbackStateDaoProvider,
      Provider<AudioRepository> audioRepositoryProvider) {
    return new PlaybackConnectionManager_Factory(contextProvider, queueManagerProvider, playbackStateDaoProvider, audioRepositoryProvider);
  }

  public static PlaybackConnectionManager newInstance(Context context, QueueManager queueManager,
      PlaybackStateDao playbackStateDao, AudioRepository audioRepository) {
    return new PlaybackConnectionManager(context, queueManager, playbackStateDao, audioRepository);
  }
}
