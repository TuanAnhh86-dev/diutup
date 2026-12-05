package com.halo.player.ui.search;

import com.halo.player.domain.repository.AudioRepository;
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

  public SearchViewModel_Factory(Provider<AudioRepository> audioRepositoryProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
  }

  @Override
  public SearchViewModel get() {
    return newInstance(audioRepositoryProvider.get(), youTubeStreamExtractorProvider.get());
  }

  public static SearchViewModel_Factory create(Provider<AudioRepository> audioRepositoryProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    return new SearchViewModel_Factory(audioRepositoryProvider, youTubeStreamExtractorProvider);
  }

  public static SearchViewModel newInstance(AudioRepository audioRepository,
      YouTubeStreamExtractor youTubeStreamExtractor) {
    return new SearchViewModel(audioRepository, youTubeStreamExtractor);
  }
}
