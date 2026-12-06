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

  private final Provider<DownloadSessionTracker> sessionTrackerProvider;

  private final Provider<DownloadNotificationHelper> downloadNotificationHelperProvider;

  private final Provider<AudioDownloadExecutor> audioDownloadExecutorProvider;

  private final Provider<DownloadNetworkMonitor> networkMonitorProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public OfflineDownloadManager_Factory(Provider<Context> contextProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<DownloadSessionTracker> sessionTrackerProvider,
      Provider<DownloadNotificationHelper> downloadNotificationHelperProvider,
      Provider<AudioDownloadExecutor> audioDownloadExecutorProvider,
      Provider<DownloadNetworkMonitor> networkMonitorProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.contextProvider = contextProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.sessionTrackerProvider = sessionTrackerProvider;
    this.downloadNotificationHelperProvider = downloadNotificationHelperProvider;
    this.audioDownloadExecutorProvider = audioDownloadExecutorProvider;
    this.networkMonitorProvider = networkMonitorProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public OfflineDownloadManager get() {
    return newInstance(contextProvider.get(), audioRepositoryProvider.get(), sessionTrackerProvider.get(), downloadNotificationHelperProvider.get(), audioDownloadExecutorProvider.get(), networkMonitorProvider.get(), preferencesProvider.get());
  }

  public static OfflineDownloadManager_Factory create(Provider<Context> contextProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<DownloadSessionTracker> sessionTrackerProvider,
      Provider<DownloadNotificationHelper> downloadNotificationHelperProvider,
      Provider<AudioDownloadExecutor> audioDownloadExecutorProvider,
      Provider<DownloadNetworkMonitor> networkMonitorProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new OfflineDownloadManager_Factory(contextProvider, audioRepositoryProvider, sessionTrackerProvider, downloadNotificationHelperProvider, audioDownloadExecutorProvider, networkMonitorProvider, preferencesProvider);
  }

  public static OfflineDownloadManager newInstance(Context context, AudioRepository audioRepository,
      DownloadSessionTracker sessionTracker, DownloadNotificationHelper downloadNotificationHelper,
      AudioDownloadExecutor audioDownloadExecutor, DownloadNetworkMonitor networkMonitor,
      HaloPreferences preferences) {
    return new OfflineDownloadManager(context, audioRepository, sessionTracker, downloadNotificationHelper, audioDownloadExecutor, networkMonitor, preferences);
  }
}
