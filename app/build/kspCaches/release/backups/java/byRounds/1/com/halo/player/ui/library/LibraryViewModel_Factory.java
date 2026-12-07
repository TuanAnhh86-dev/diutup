package com.halo.player.ui.library;

import com.halo.player.core.backup.cloud.DriveSyncQueueManager;
import com.halo.player.core.backup.cloud.GoogleAuthManager;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.HistoryRepository;
import com.halo.player.domain.usecase.PlaylistUseCases;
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
public final class LibraryViewModel_Factory implements Factory<LibraryViewModel> {
  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<PlaylistUseCases> playlistUseCasesProvider;

  private final Provider<HistoryRepository> historyRepositoryProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<GoogleAuthManager> googleAuthManagerProvider;

  private final Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public LibraryViewModel_Factory(Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<HistoryRepository> historyRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.playlistUseCasesProvider = playlistUseCasesProvider;
    this.historyRepositoryProvider = historyRepositoryProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.googleAuthManagerProvider = googleAuthManagerProvider;
    this.driveSyncQueueManagerProvider = driveSyncQueueManagerProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public LibraryViewModel get() {
    return newInstance(audioRepositoryProvider.get(), playlistUseCasesProvider.get(), historyRepositoryProvider.get(), offlineDownloadManagerProvider.get(), googleAuthManagerProvider.get(), driveSyncQueueManagerProvider.get(), preferencesProvider.get());
  }

  public static LibraryViewModel_Factory create(Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<HistoryRepository> historyRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new LibraryViewModel_Factory(audioRepositoryProvider, playlistUseCasesProvider, historyRepositoryProvider, offlineDownloadManagerProvider, googleAuthManagerProvider, driveSyncQueueManagerProvider, preferencesProvider);
  }

  public static LibraryViewModel newInstance(AudioRepository audioRepository,
      PlaylistUseCases playlistUseCases, HistoryRepository historyRepository,
      OfflineDownloadManager offlineDownloadManager, GoogleAuthManager googleAuthManager,
      DriveSyncQueueManager driveSyncQueueManager, HaloPreferences preferences) {
    return new LibraryViewModel(audioRepository, playlistUseCases, historyRepository, offlineDownloadManager, googleAuthManager, driveSyncQueueManager, preferences);
  }
}
