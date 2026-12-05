package com.halo.player;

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

  public MainActivity_MembersInjector(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
  }

  public static MembersInjector<MainActivity> create(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    return new MainActivity_MembersInjector(youTubeStreamExtractorProvider);
  }

  @Override
  public void injectMembers(MainActivity instance) {
    injectYouTubeStreamExtractor(instance, youTubeStreamExtractorProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.youTubeStreamExtractor")
  public static void injectYouTubeStreamExtractor(MainActivity instance,
      YouTubeStreamExtractor youTubeStreamExtractor) {
    instance.youTubeStreamExtractor = youTubeStreamExtractor;
  }
}
