package com.halo.player.ui.library;

import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.HistoryRepository;
import com.halo.player.domain.usecase.PlaylistUseCases;
import com.halo.player.domain.usecase.ScanLocalMediaUseCase;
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

  private final Provider<ScanLocalMediaUseCase> scanLocalMediaUseCaseProvider;

  public LibraryViewModel_Factory(Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<HistoryRepository> historyRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<ScanLocalMediaUseCase> scanLocalMediaUseCaseProvider) {
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.playlistUseCasesProvider = playlistUseCasesProvider;
    this.historyRepositoryProvider = historyRepositoryProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.scanLocalMediaUseCaseProvider = scanLocalMediaUseCaseProvider;
  }

  @Override
  public LibraryViewModel get() {
    return newInstance(audioRepositoryProvider.get(), playlistUseCasesProvider.get(), historyRepositoryProvider.get(), offlineDownloadManagerProvider.get(), scanLocalMediaUseCaseProvider.get());
  }

  public static LibraryViewModel_Factory create(Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<HistoryRepository> historyRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<ScanLocalMediaUseCase> scanLocalMediaUseCaseProvider) {
    return new LibraryViewModel_Factory(audioRepositoryProvider, playlistUseCasesProvider, historyRepositoryProvider, offlineDownloadManagerProvider, scanLocalMediaUseCaseProvider);
  }

  public static LibraryViewModel newInstance(AudioRepository audioRepository,
      PlaylistUseCases playlistUseCases, HistoryRepository historyRepository,
      OfflineDownloadManager offlineDownloadManager, ScanLocalMediaUseCase scanLocalMediaUseCase) {
    return new LibraryViewModel(audioRepository, playlistUseCases, historyRepository, offlineDownloadManager, scanLocalMediaUseCase);
  }
}
