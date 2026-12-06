package com.halo.player.download;

import android.content.Context;
import androidx.work.WorkerParameters;
import com.halo.player.core.database.dao.TrackDao;
import com.halo.player.core.datastore.HaloPreferences;
import dagger.internal.DaggerGenerated;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata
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
public final class AudioDownloadWorker_Factory {
  private final Provider<AudioDownloadExecutor> audioDownloadExecutorProvider;

  private final Provider<TrackDao> trackDaoProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<DownloadSessionTracker> sessionTrackerProvider;

  private final Provider<DownloadNotificationHelper> downloadNotificationHelperProvider;

  private final Provider<DownloadNetworkMonitor> networkMonitorProvider;

  public AudioDownloadWorker_Factory(Provider<AudioDownloadExecutor> audioDownloadExecutorProvider,
      Provider<TrackDao> trackDaoProvider, Provider<HaloPreferences> preferencesProvider,
      Provider<DownloadSessionTracker> sessionTrackerProvider,
      Provider<DownloadNotificationHelper> downloadNotificationHelperProvider,
      Provider<DownloadNetworkMonitor> networkMonitorProvider) {
    this.audioDownloadExecutorProvider = audioDownloadExecutorProvider;
    this.trackDaoProvider = trackDaoProvider;
    this.preferencesProvider = preferencesProvider;
    this.sessionTrackerProvider = sessionTrackerProvider;
    this.downloadNotificationHelperProvider = downloadNotificationHelperProvider;
    this.networkMonitorProvider = networkMonitorProvider;
  }

  public AudioDownloadWorker get(Context appContext, WorkerParameters workerParams) {
    return newInstance(appContext, workerParams, audioDownloadExecutorProvider.get(), trackDaoProvider.get(), preferencesProvider.get(), sessionTrackerProvider.get(), downloadNotificationHelperProvider.get(), networkMonitorProvider.get());
  }

  public static AudioDownloadWorker_Factory create(
      Provider<AudioDownloadExecutor> audioDownloadExecutorProvider,
      Provider<TrackDao> trackDaoProvider, Provider<HaloPreferences> preferencesProvider,
      Provider<DownloadSessionTracker> sessionTrackerProvider,
      Provider<DownloadNotificationHelper> downloadNotificationHelperProvider,
      Provider<DownloadNetworkMonitor> networkMonitorProvider) {
    return new AudioDownloadWorker_Factory(audioDownloadExecutorProvider, trackDaoProvider, preferencesProvider, sessionTrackerProvider, downloadNotificationHelperProvider, networkMonitorProvider);
  }

  public static AudioDownloadWorker newInstance(Context appContext, WorkerParameters workerParams,
      AudioDownloadExecutor audioDownloadExecutor, TrackDao trackDao, HaloPreferences preferences,
      DownloadSessionTracker sessionTracker, DownloadNotificationHelper downloadNotificationHelper,
      DownloadNetworkMonitor networkMonitor) {
    return new AudioDownloadWorker(appContext, workerParams, audioDownloadExecutor, trackDao, preferences, sessionTracker, downloadNotificationHelper, networkMonitor);
  }
}
