package com.halo.player.ui.search;

import com.halo.player.domain.repository.AudioRepository;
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
public final class SearchViewModel_Factory implements Factory<SearchViewModel> {
  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider;

  public SearchViewModel_Factory(Provider<AudioRepository> audioRepositoryProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider) {
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.tikTokAudioExtractorProvider = tikTokAudioExtractorProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.importYouTubePlaylistUseCaseProvider = importYouTubePlaylistUseCaseProvider;
  }

  @Override
  public SearchViewModel get() {
    return newInstance(audioRepositoryProvider.get(), youTubeStreamExtractorProvider.get(), tikTokAudioExtractorProvider.get(), offlineDownloadManagerProvider.get(), importYouTubePlaylistUseCaseProvider.get());
  }

  public static SearchViewModel_Factory create(Provider<AudioRepository> audioRepositoryProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider) {
    return new SearchViewModel_Factory(audioRepositoryProvider, youTubeStreamExtractorProvider, tikTokAudioExtractorProvider, offlineDownloadManagerProvider, importYouTubePlaylistUseCaseProvider);
  }

  public static SearchViewModel newInstance(AudioRepository audioRepository,
      YouTubeStreamExtractor youTubeStreamExtractor, TikTokAudioExtractor tikTokAudioExtractor,
      OfflineDownloadManager offlineDownloadManager,
      ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase) {
    return new SearchViewModel(audioRepository, youTubeStreamExtractor, tikTokAudioExtractor, offlineDownloadManager, importYouTubePlaylistUseCase);
  }
}
