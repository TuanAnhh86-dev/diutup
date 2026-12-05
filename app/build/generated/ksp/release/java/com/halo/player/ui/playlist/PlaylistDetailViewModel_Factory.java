package com.halo.player.ui.playlist;

import androidx.lifecycle.SavedStateHandle;
import com.halo.player.domain.repository.AudioRepository;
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
public final class PlaylistDetailViewModel_Factory implements Factory<PlaylistDetailViewModel> {
  private final Provider<SavedStateHandle> savedStateHandleProvider;

  private final Provider<PlaylistUseCases> playlistUseCasesProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  public PlaylistDetailViewModel_Factory(Provider<SavedStateHandle> savedStateHandleProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider) {
    this.savedStateHandleProvider = savedStateHandleProvider;
    this.playlistUseCasesProvider = playlistUseCasesProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
  }

  @Override
  public PlaylistDetailViewModel get() {
    return newInstance(savedStateHandleProvider.get(), playlistUseCasesProvider.get(), audioRepositoryProvider.get(), offlineDownloadManagerProvider.get());
  }

  public static PlaylistDetailViewModel_Factory create(
      Provider<SavedStateHandle> savedStateHandleProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider) {
    return new PlaylistDetailViewModel_Factory(savedStateHandleProvider, playlistUseCasesProvider, audioRepositoryProvider, offlineDownloadManagerProvider);
  }

  public static PlaylistDetailViewModel newInstance(SavedStateHandle savedStateHandle,
      PlaylistUseCases playlistUseCases, AudioRepository audioRepository,
      OfflineDownloadManager offlineDownloadManager) {
    return new PlaylistDetailViewModel(savedStateHandle, playlistUseCases, audioRepository, offlineDownloadManager);
  }
}
