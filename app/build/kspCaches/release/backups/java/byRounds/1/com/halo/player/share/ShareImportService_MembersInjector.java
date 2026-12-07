package com.halo.player.share;

import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.PlaybackRepository;
import com.halo.player.download.OfflineDownloadManager;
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
public final class ShareImportService_MembersInjector implements MembersInjector<ShareImportService> {
  private final Provider<ShareImportCoordinator> shareImportCoordinatorProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  public ShareImportService_MembersInjector(
      Provider<ShareImportCoordinator> shareImportCoordinatorProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaybackRepository> playbackRepositoryProvider) {
    this.shareImportCoordinatorProvider = shareImportCoordinatorProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.playbackRepositoryProvider = playbackRepositoryProvider;
  }

  public static MembersInjector<ShareImportService> create(
      Provider<ShareImportCoordinator> shareImportCoordinatorProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaybackRepository> playbackRepositoryProvider) {
    return new ShareImportService_MembersInjector(shareImportCoordinatorProvider, offlineDownloadManagerProvider, audioRepositoryProvider, playbackRepositoryProvider);
  }

  @Override
  public void injectMembers(ShareImportService instance) {
    injectShareImportCoordinator(instance, shareImportCoordinatorProvider.get());
    injectOfflineDownloadManager(instance, offlineDownloadManagerProvider.get());
    injectAudioRepository(instance, audioRepositoryProvider.get());
    injectPlaybackRepository(instance, playbackRepositoryProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.share.ShareImportService.shareImportCoordinator")
  public static void injectShareImportCoordinator(ShareImportService instance,
      ShareImportCoordinator shareImportCoordinator) {
    instance.shareImportCoordinator = shareImportCoordinator;
  }

  @InjectedFieldSignature("com.halo.player.share.ShareImportService.offlineDownloadManager")
  public static void injectOfflineDownloadManager(ShareImportService instance,
      OfflineDownloadManager offlineDownloadManager) {
    instance.offlineDownloadManager = offlineDownloadManager;
  }

  @InjectedFieldSignature("com.halo.player.share.ShareImportService.audioRepository")
  public static void injectAudioRepository(ShareImportService instance,
      AudioRepository audioRepository) {
    instance.audioRepository = audioRepository;
  }

  @InjectedFieldSignature("com.halo.player.share.ShareImportService.playbackRepository")
  public static void injectPlaybackRepository(ShareImportService instance,
      PlaybackRepository playbackRepository) {
    instance.playbackRepository = playbackRepository;
  }
}
