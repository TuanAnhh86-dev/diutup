package com.halo.player.download;

import android.content.Context;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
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
public final class OfflineDownloadManager_Factory implements Factory<OfflineDownloadManager> {
  private final Provider<Context> contextProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<DownloadEventBus> downloadEventBusProvider;

  public OfflineDownloadManager_Factory(Provider<Context> contextProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<DownloadEventBus> downloadEventBusProvider) {
    this.contextProvider = contextProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.preferencesProvider = preferencesProvider;
    this.downloadEventBusProvider = downloadEventBusProvider;
  }

  @Override
  public OfflineDownloadManager get() {
    return newInstance(contextProvider.get(), audioRepositoryProvider.get(), preferencesProvider.get(), downloadEventBusProvider.get());
  }

  public static OfflineDownloadManager_Factory create(Provider<Context> contextProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<DownloadEventBus> downloadEventBusProvider) {
    return new OfflineDownloadManager_Factory(contextProvider, audioRepositoryProvider, preferencesProvider, downloadEventBusProvider);
  }

  public static OfflineDownloadManager newInstance(Context context, AudioRepository audioRepository,
      HaloPreferences preferences, DownloadEventBus downloadEventBus) {
    return new OfflineDownloadManager(context, audioRepository, preferences, downloadEventBus);
  }
}
