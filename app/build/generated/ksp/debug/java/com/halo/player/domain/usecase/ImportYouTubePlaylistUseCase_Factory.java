package com.halo.player.domain.usecase;

import com.halo.player.download.OfflineDownloadManager;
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
public final class ImportYouTubePlaylistUseCase_Factory implements Factory<ImportYouTubePlaylistUseCase> {
  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<PlaylistUseCases> playlistUseCasesProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  public ImportYouTubePlaylistUseCase_Factory(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider) {
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.playlistUseCasesProvider = playlistUseCasesProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
  }

  @Override
  public ImportYouTubePlaylistUseCase get() {
    return newInstance(youTubeStreamExtractorProvider.get(), playlistUseCasesProvider.get(), offlineDownloadManagerProvider.get());
  }

  public static ImportYouTubePlaylistUseCase_Factory create(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider) {
    return new ImportYouTubePlaylistUseCase_Factory(youTubeStreamExtractorProvider, playlistUseCasesProvider, offlineDownloadManagerProvider);
  }

  public static ImportYouTubePlaylistUseCase newInstance(
      YouTubeStreamExtractor youTubeStreamExtractor, PlaylistUseCases playlistUseCases,
      OfflineDownloadManager offlineDownloadManager) {
    return new ImportYouTubePlaylistUseCase(youTubeStreamExtractor, playlistUseCases, offlineDownloadManager);
  }
}
