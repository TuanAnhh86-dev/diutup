package com.halo.player.download;

import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
import dagger.MembersInjector;
import dagger.internal.DaggerGenerated;
import dagger.internal.InjectedFieldSignature;
import dagger.internal.QualifierMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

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
public final class AudioDownloadService_MembersInjector implements MembersInjector<AudioDownloadService> {
  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<AudioDownloadExecutor> audioDownloadExecutorProvider;

  private final Provider<DownloadSessionTracker> sessionTrackerProvider;

  private final Provider<DownloadNetworkMonitor> networkMonitorProvider;

  private final Provider<DownloadNotificationHelper> notificationHelperProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<DownloadEventBus> downloadEventBusProvider;

  public AudioDownloadService_MembersInjector(
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioDownloadExecutor> audioDownloadExecutorProvider,
      Provider<DownloadSessionTracker> sessionTrackerProvider,
      Provider<DownloadNetworkMonitor> networkMonitorProvider,
      Provider<DownloadNotificationHelper> notificationHelperProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<DownloadEventBus> downloadEventBusProvider) {
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.audioDownloadExecutorProvider = audioDownloadExecutorProvider;
    this.sessionTrackerProvider = sessionTrackerProvider;
    this.networkMonitorProvider = networkMonitorProvider;
    this.notificationHelperProvider = notificationHelperProvider;
    this.preferencesProvider = preferencesProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.downloadEventBusProvider = downloadEventBusProvider;
  }

  public static MembersInjector<AudioDownloadService> create(
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioDownloadExecutor> audioDownloadExecutorProvider,
      Provider<DownloadSessionTracker> sessionTrackerProvider,
      Provider<DownloadNetworkMonitor> networkMonitorProvider,
      Provider<DownloadNotificationHelper> notificationHelperProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<DownloadEventBus> downloadEventBusProvider) {
    return new AudioDownloadService_MembersInjector(offlineDownloadManagerProvider, audioDownloadExecutorProvider, sessionTrackerProvider, networkMonitorProvider, notificationHelperProvider, preferencesProvider, audioRepositoryProvider, downloadEventBusProvider);
  }

  @Override
  public void injectMembers(AudioDownloadService instance) {
    injectOfflineDownloadManager(instance, offlineDownloadManagerProvider.get());
    injectAudioDownloadExecutor(instance, audioDownloadExecutorProvider.get());
    injectSessionTracker(instance, sessionTrackerProvider.get());
    injectNetworkMonitor(instance, networkMonitorProvider.get());
    injectNotificationHelper(instance, notificationHelperProvider.get());
    injectPreferences(instance, preferencesProvider.get());
    injectAudioRepository(instance, audioRepositoryProvider.get());
    injectDownloadEventBus(instance, downloadEventBusProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.offlineDownloadManager")
  public static void injectOfflineDownloadManager(AudioDownloadService instance,
      OfflineDownloadManager offlineDownloadManager) {
    instance.offlineDownloadManager = offlineDownloadManager;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.audioDownloadExecutor")
  public static void injectAudioDownloadExecutor(AudioDownloadService instance,
      AudioDownloadExecutor audioDownloadExecutor) {
    instance.audioDownloadExecutor = audioDownloadExecutor;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.sessionTracker")
  public static void injectSessionTracker(AudioDownloadService instance,
      DownloadSessionTracker sessionTracker) {
    instance.sessionTracker = sessionTracker;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.networkMonitor")
  public static void injectNetworkMonitor(AudioDownloadService instance,
      DownloadNetworkMonitor networkMonitor) {
    instance.networkMonitor = networkMonitor;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.notificationHelper")
  public static void injectNotificationHelper(AudioDownloadService instance,
      DownloadNotificationHelper notificationHelper) {
    instance.notificationHelper = notificationHelper;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.preferences")
  public static void injectPreferences(AudioDownloadService instance, HaloPreferences preferences) {
    instance.preferences = preferences;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.audioRepository")
  public static void injectAudioRepository(AudioDownloadService instance,
      AudioRepository audioRepository) {
    instance.audioRepository = audioRepository;
  }

  @InjectedFieldSignature("com.halo.player.download.AudioDownloadService.downloadEventBus")
  public static void injectDownloadEventBus(AudioDownloadService instance,
      DownloadEventBus downloadEventBus) {
    instance.downloadEventBus = downloadEventBus;
  }
}
