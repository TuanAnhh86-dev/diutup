package com.halo.player.download;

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
public final class OfflineDownloadForegroundService_MembersInjector implements MembersInjector<OfflineDownloadForegroundService> {
  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<DownloadNotificationHelper> notificationHelperProvider;

  public OfflineDownloadForegroundService_MembersInjector(
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<DownloadNotificationHelper> notificationHelperProvider) {
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.notificationHelperProvider = notificationHelperProvider;
  }

  public static MembersInjector<OfflineDownloadForegroundService> create(
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<DownloadNotificationHelper> notificationHelperProvider) {
    return new OfflineDownloadForegroundService_MembersInjector(offlineDownloadManagerProvider, notificationHelperProvider);
  }

  @Override
  public void injectMembers(OfflineDownloadForegroundService instance) {
    injectOfflineDownloadManager(instance, offlineDownloadManagerProvider.get());
    injectNotificationHelper(instance, notificationHelperProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.download.OfflineDownloadForegroundService.offlineDownloadManager")
  public static void injectOfflineDownloadManager(OfflineDownloadForegroundService instance,
      OfflineDownloadManager offlineDownloadManager) {
    instance.offlineDownloadManager = offlineDownloadManager;
  }

  @InjectedFieldSignature("com.halo.player.download.OfflineDownloadForegroundService.notificationHelper")
  public static void injectNotificationHelper(OfflineDownloadForegroundService instance,
      DownloadNotificationHelper notificationHelper) {
    instance.notificationHelper = notificationHelper;
  }
}
