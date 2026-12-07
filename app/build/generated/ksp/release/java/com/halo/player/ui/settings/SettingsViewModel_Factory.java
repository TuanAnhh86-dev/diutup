package com.halo.player.ui.settings;

import com.halo.player.core.backup.BackupManager;
import com.halo.player.core.backup.cloud.DriveSyncQueueManager;
import com.halo.player.core.backup.cloud.GoogleAuthManager;
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.PlaybackRepository;
import com.halo.player.domain.repository.PlaylistRepository;
import com.halo.player.download.OfflineDownloadManager;
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import com.halo.player.overlay.AppVisibilityTracker;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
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
public final class SettingsViewModel_Factory implements Factory<SettingsViewModel> {
  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<PlaylistRepository> playlistRepositoryProvider;

  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<BackupManager> backupManagerProvider;

  private final Provider<GoogleAuthManager> googleAuthManagerProvider;

  private final Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider;

  private final Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider;

  private final Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<AppVisibilityTracker> appVisibilityTrackerProvider;

  public SettingsViewModel_Factory(Provider<HaloPreferences> preferencesProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaylistRepository> playlistRepositoryProvider,
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<BackupManager> backupManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider,
      Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider,
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<AppVisibilityTracker> appVisibilityTrackerProvider) {
    this.preferencesProvider = preferencesProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.playlistRepositoryProvider = playlistRepositoryProvider;
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.backupManagerProvider = backupManagerProvider;
    this.googleAuthManagerProvider = googleAuthManagerProvider;
    this.googleDriveSyncManagerProvider = googleDriveSyncManagerProvider;
    this.driveSyncQueueManagerProvider = driveSyncQueueManagerProvider;
    this.youTubeAuthHeaderProvider = youTubeAuthHeaderProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.appVisibilityTrackerProvider = appVisibilityTrackerProvider;
  }

  @Override
  public SettingsViewModel get() {
    return newInstance(preferencesProvider.get(), offlineDownloadManagerProvider.get(), audioRepositoryProvider.get(), playlistRepositoryProvider.get(), playbackRepositoryProvider.get(), backupManagerProvider.get(), googleAuthManagerProvider.get(), googleDriveSyncManagerProvider.get(), driveSyncQueueManagerProvider.get(), youTubeAuthHeaderProvider.get(), youTubeStreamExtractorProvider.get(), appVisibilityTrackerProvider.get());
  }

  public static SettingsViewModel_Factory create(Provider<HaloPreferences> preferencesProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaylistRepository> playlistRepositoryProvider,
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<BackupManager> backupManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider,
      Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider,
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<AppVisibilityTracker> appVisibilityTrackerProvider) {
    return new SettingsViewModel_Factory(preferencesProvider, offlineDownloadManagerProvider, audioRepositoryProvider, playlistRepositoryProvider, playbackRepositoryProvider, backupManagerProvider, googleAuthManagerProvider, googleDriveSyncManagerProvider, driveSyncQueueManagerProvider, youTubeAuthHeaderProvider, youTubeStreamExtractorProvider, appVisibilityTrackerProvider);
  }

  public static SettingsViewModel newInstance(HaloPreferences preferences,
      OfflineDownloadManager offlineDownloadManager, AudioRepository audioRepository,
      PlaylistRepository playlistRepository, PlaybackRepository playbackRepository,
      BackupManager backupManager, GoogleAuthManager googleAuthManager,
      GoogleDriveSyncManager googleDriveSyncManager, DriveSyncQueueManager driveSyncQueueManager,
      YouTubeAuthHeaderProvider youTubeAuthHeaderProvider,
      YouTubeStreamExtractor youTubeStreamExtractor, AppVisibilityTracker appVisibilityTracker) {
    return new SettingsViewModel(preferences, offlineDownloadManager, audioRepository, playlistRepository, playbackRepository, backupManager, googleAuthManager, googleDriveSyncManager, driveSyncQueueManager, youTubeAuthHeaderProvider, youTubeStreamExtractor, appVisibilityTracker);
  }
}
