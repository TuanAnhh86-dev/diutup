package com.halo.player.ui.settings;

import com.halo.player.core.backup.BackupManager;
import com.halo.player.core.backup.cloud.GoogleAuthManager;
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.download.OfflineDownloadManager;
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

  private final Provider<BackupManager> backupManagerProvider;

  private final Provider<GoogleAuthManager> googleAuthManagerProvider;

  private final Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider;

  public SettingsViewModel_Factory(Provider<HaloPreferences> preferencesProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<BackupManager> backupManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider) {
    this.preferencesProvider = preferencesProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.backupManagerProvider = backupManagerProvider;
    this.googleAuthManagerProvider = googleAuthManagerProvider;
    this.googleDriveSyncManagerProvider = googleDriveSyncManagerProvider;
  }

  @Override
  public SettingsViewModel get() {
    return newInstance(preferencesProvider.get(), offlineDownloadManagerProvider.get(), audioRepositoryProvider.get(), backupManagerProvider.get(), googleAuthManagerProvider.get(), googleDriveSyncManagerProvider.get());
  }

  public static SettingsViewModel_Factory create(Provider<HaloPreferences> preferencesProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<BackupManager> backupManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider) {
    return new SettingsViewModel_Factory(preferencesProvider, offlineDownloadManagerProvider, audioRepositoryProvider, backupManagerProvider, googleAuthManagerProvider, googleDriveSyncManagerProvider);
  }

  public static SettingsViewModel newInstance(HaloPreferences preferences,
      OfflineDownloadManager offlineDownloadManager, AudioRepository audioRepository,
      BackupManager backupManager, GoogleAuthManager googleAuthManager,
      GoogleDriveSyncManager googleDriveSyncManager) {
    return new SettingsViewModel(preferences, offlineDownloadManager, audioRepository, backupManager, googleAuthManager, googleDriveSyncManager);
  }
}
