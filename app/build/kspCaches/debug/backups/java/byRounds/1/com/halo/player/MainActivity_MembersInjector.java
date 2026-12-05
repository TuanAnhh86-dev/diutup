package com.halo.player;

import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import dagger.MembersInjector;
import dagger.internal.DaggerGenerated;
import dagger.internal.InjectedFieldSignature;
import dagger.internal.QualifierMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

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
public final class MainActivity_MembersInjector implements MembersInjector<MainActivity> {
  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider;

  public MainActivity_MembersInjector(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider) {
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.importYouTubePlaylistUseCaseProvider = importYouTubePlaylistUseCaseProvider;
  }

  public static MembersInjector<MainActivity> create(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider) {
    return new MainActivity_MembersInjector(youTubeStreamExtractorProvider, importYouTubePlaylistUseCaseProvider);
  }

  @Override
  public void injectMembers(MainActivity instance) {
    injectYouTubeStreamExtractor(instance, youTubeStreamExtractorProvider.get());
    injectImportYouTubePlaylistUseCase(instance, importYouTubePlaylistUseCaseProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.youTubeStreamExtractor")
  public static void injectYouTubeStreamExtractor(MainActivity instance,
      YouTubeStreamExtractor youTubeStreamExtractor) {
    instance.youTubeStreamExtractor = youTubeStreamExtractor;
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.importYouTubePlaylistUseCase")
  public static void injectImportYouTubePlaylistUseCase(MainActivity instance,
      ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase) {
    instance.importYouTubePlaylistUseCase = importYouTubePlaylistUseCase;
  }
}
