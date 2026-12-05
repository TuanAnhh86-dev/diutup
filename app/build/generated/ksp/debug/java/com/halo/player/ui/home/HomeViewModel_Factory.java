package com.halo.player.ui.home;

import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.HistoryRepository;
import com.halo.player.domain.usecase.ScanLocalMediaUseCase;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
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
public final class HomeViewModel_Factory implements Factory<HomeViewModel> {
  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<HistoryRepository> historyRepositoryProvider;

  private final Provider<ScanLocalMediaUseCase> scanLocalMediaUseCaseProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  public HomeViewModel_Factory(Provider<AudioRepository> audioRepositoryProvider,
      Provider<HistoryRepository> historyRepositoryProvider,
      Provider<ScanLocalMediaUseCase> scanLocalMediaUseCaseProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.historyRepositoryProvider = historyRepositoryProvider;
    this.scanLocalMediaUseCaseProvider = scanLocalMediaUseCaseProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
  }

  @Override
  public HomeViewModel get() {
    return newInstance(audioRepositoryProvider.get(), historyRepositoryProvider.get(), scanLocalMediaUseCaseProvider.get(), youTubeStreamExtractorProvider.get());
  }

  public static HomeViewModel_Factory create(Provider<AudioRepository> audioRepositoryProvider,
      Provider<HistoryRepository> historyRepositoryProvider,
      Provider<ScanLocalMediaUseCase> scanLocalMediaUseCaseProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    return new HomeViewModel_Factory(audioRepositoryProvider, historyRepositoryProvider, scanLocalMediaUseCaseProvider, youTubeStreamExtractorProvider);
  }

  public static HomeViewModel newInstance(AudioRepository audioRepository,
      HistoryRepository historyRepository, ScanLocalMediaUseCase scanLocalMediaUseCase,
      YouTubeStreamExtractor youTubeStreamExtractor) {
    return new HomeViewModel(audioRepository, historyRepository, scanLocalMediaUseCase, youTubeStreamExtractor);
  }
}
