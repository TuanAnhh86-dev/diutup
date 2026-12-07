package com.halo.player.share;

import com.halo.player.core.backup.BackupManager;
import com.halo.player.core.backup.cloud.GoogleAuthManager;
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.PlaylistRepository;
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase;
import com.halo.player.download.OfflineDownloadManager;
import com.halo.player.integration.tiktok.TikTokAudioExtractor;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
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
public final class ShareImportCoordinator_Factory implements Factory<ShareImportCoordinator> {
  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

  private final Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider;

  private final Provider<PlaylistRepository> playlistRepositoryProvider;

  private final Provider<BackupManager> backupManagerProvider;

  private final Provider<GoogleAuthManager> googleAuthManagerProvider;

  private final Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public ShareImportCoordinator_Factory(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider,
      Provider<PlaylistRepository> playlistRepositoryProvider,
      Provider<BackupManager> backupManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.tikTokAudioExtractorProvider = tikTokAudioExtractorProvider;
    this.importYouTubePlaylistUseCaseProvider = importYouTubePlaylistUseCaseProvider;
    this.playlistRepositoryProvider = playlistRepositoryProvider;
    this.backupManagerProvider = backupManagerProvider;
    this.googleAuthManagerProvider = googleAuthManagerProvider;
    this.googleDriveSyncManagerProvider = googleDriveSyncManagerProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public ShareImportCoordinator get() {
    return newInstance(youTubeStreamExtractorProvider.get(), tikTokAudioExtractorProvider.get(), importYouTubePlaylistUseCaseProvider.get(), playlistRepositoryProvider.get(), backupManagerProvider.get(), googleAuthManagerProvider.get(), googleDriveSyncManagerProvider.get(), offlineDownloadManagerProvider.get(), preferencesProvider.get());
  }

  public static ShareImportCoordinator_Factory create(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider,
      Provider<PlaylistRepository> playlistRepositoryProvider,
      Provider<BackupManager> backupManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new ShareImportCoordinator_Factory(youTubeStreamExtractorProvider, tikTokAudioExtractorProvider, importYouTubePlaylistUseCaseProvider, playlistRepositoryProvider, backupManagerProvider, googleAuthManagerProvider, googleDriveSyncManagerProvider, offlineDownloadManagerProvider, preferencesProvider);
  }

  public static ShareImportCoordinator newInstance(YouTubeStreamExtractor youTubeStreamExtractor,
      TikTokAudioExtractor tikTokAudioExtractor,
      ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase,
      PlaylistRepository playlistRepository, BackupManager backupManager,
      GoogleAuthManager googleAuthManager, GoogleDriveSyncManager googleDriveSyncManager,
      OfflineDownloadManager offlineDownloadManager, HaloPreferences preferences) {
    return new ShareImportCoordinator(youTubeStreamExtractor, tikTokAudioExtractor, importYouTubePlaylistUseCase, playlistRepository, backupManager, googleAuthManager, googleDriveSyncManager, offlineDownloadManager, preferences);
  }
}
