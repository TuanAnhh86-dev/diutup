package com.halo.player.smart.timer;

import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.PlaybackRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata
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
public final class SleepTimerManager_Factory implements Factory<SleepTimerManager> {
  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public SleepTimerManager_Factory(Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public SleepTimerManager get() {
    return newInstance(playbackRepositoryProvider.get(), preferencesProvider.get());
  }

  public static SleepTimerManager_Factory create(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new SleepTimerManager_Factory(playbackRepositoryProvider, preferencesProvider);
  }

  public static SleepTimerManager newInstance(PlaybackRepository playbackRepository,
      HaloPreferences preferences) {
    return new SleepTimerManager(playbackRepository, preferences);
  }
}
