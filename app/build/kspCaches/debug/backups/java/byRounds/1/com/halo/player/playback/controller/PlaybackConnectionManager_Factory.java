package com.halo.player.playback.controller;

import android.content.Context;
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

  public PlaybackConnectionManager_Factory(Provider<Context> contextProvider,
      Provider<QueueManager> queueManagerProvider) {
    this.contextProvider = contextProvider;
    this.queueManagerProvider = queueManagerProvider;
  }

  @Override
  public PlaybackConnectionManager get() {
    return newInstance(contextProvider.get(), queueManagerProvider.get());
  }

  public static PlaybackConnectionManager_Factory create(Provider<Context> contextProvider,
      Provider<QueueManager> queueManagerProvider) {
    return new PlaybackConnectionManager_Factory(contextProvider, queueManagerProvider);
  }

  public static PlaybackConnectionManager newInstance(Context context, QueueManager queueManager) {
    return new PlaybackConnectionManager(context, queueManager);
  }
}
