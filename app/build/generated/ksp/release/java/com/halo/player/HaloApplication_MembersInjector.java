package com.halo.player;

import androidx.hilt.work.HiltWorkerFactory;
import coil.ImageLoader;
import com.halo.player.download.OfflineDownloadManager;
import com.halo.player.integration.youtube.OkHttpDownloader;
import com.halo.player.overlay.AppVisibilityTracker;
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
public final class HaloApplication_MembersInjector implements MembersInjector<HaloApplication> {
  private final Provider<OkHttpDownloader> okHttpDownloaderProvider;

  private final Provider<ImageLoader> imageLoaderProvider;

  private final Provider<HiltWorkerFactory> workerFactoryProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<AppVisibilityTracker> appVisibilityTrackerProvider;

  public HaloApplication_MembersInjector(Provider<OkHttpDownloader> okHttpDownloaderProvider,
      Provider<ImageLoader> imageLoaderProvider, Provider<HiltWorkerFactory> workerFactoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AppVisibilityTracker> appVisibilityTrackerProvider) {
    this.okHttpDownloaderProvider = okHttpDownloaderProvider;
    this.imageLoaderProvider = imageLoaderProvider;
    this.workerFactoryProvider = workerFactoryProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.appVisibilityTrackerProvider = appVisibilityTrackerProvider;
  }

  public static MembersInjector<HaloApplication> create(
      Provider<OkHttpDownloader> okHttpDownloaderProvider,
      Provider<ImageLoader> imageLoaderProvider, Provider<HiltWorkerFactory> workerFactoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AppVisibilityTracker> appVisibilityTrackerProvider) {
    return new HaloApplication_MembersInjector(okHttpDownloaderProvider, imageLoaderProvider, workerFactoryProvider, offlineDownloadManagerProvider, appVisibilityTrackerProvider);
  }

  @Override
  public void injectMembers(HaloApplication instance) {
    injectOkHttpDownloader(instance, okHttpDownloaderProvider.get());
    injectImageLoader(instance, imageLoaderProvider.get());
    injectWorkerFactory(instance, workerFactoryProvider.get());
    injectOfflineDownloadManager(instance, offlineDownloadManagerProvider.get());
    injectAppVisibilityTracker(instance, appVisibilityTrackerProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.HaloApplication.okHttpDownloader")
  public static void injectOkHttpDownloader(HaloApplication instance,
      OkHttpDownloader okHttpDownloader) {
    instance.okHttpDownloader = okHttpDownloader;
  }

  @InjectedFieldSignature("com.halo.player.HaloApplication.imageLoader")
  public static void injectImageLoader(HaloApplication instance, ImageLoader imageLoader) {
    instance.imageLoader = imageLoader;
  }

  @InjectedFieldSignature("com.halo.player.HaloApplication.workerFactory")
  public static void injectWorkerFactory(HaloApplication instance,
      HiltWorkerFactory workerFactory) {
    instance.workerFactory = workerFactory;
  }

  @InjectedFieldSignature("com.halo.player.HaloApplication.offlineDownloadManager")
  public static void injectOfflineDownloadManager(HaloApplication instance,
      OfflineDownloadManager offlineDownloadManager) {
    instance.offlineDownloadManager = offlineDownloadManager;
  }

  @InjectedFieldSignature("com.halo.player.HaloApplication.appVisibilityTracker")
  public static void injectAppVisibilityTracker(HaloApplication instance,
      AppVisibilityTracker appVisibilityTracker) {
    instance.appVisibilityTracker = appVisibilityTracker;
  }
}
