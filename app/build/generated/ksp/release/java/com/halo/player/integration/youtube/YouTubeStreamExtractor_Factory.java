package com.halo.player.integration.youtube;

import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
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
public final class YouTubeStreamExtractor_Factory implements Factory<YouTubeStreamExtractor> {
  private final Provider<OkHttpDownloader> downloaderProvider;

  public YouTubeStreamExtractor_Factory(Provider<OkHttpDownloader> downloaderProvider) {
    this.downloaderProvider = downloaderProvider;
  }

  @Override
  public YouTubeStreamExtractor get() {
    return newInstance(downloaderProvider.get());
  }

  public static YouTubeStreamExtractor_Factory create(
      Provider<OkHttpDownloader> downloaderProvider) {
    return new YouTubeStreamExtractor_Factory(downloaderProvider);
  }

  public static YouTubeStreamExtractor newInstance(OkHttpDownloader downloader) {
    return new YouTubeStreamExtractor(downloader);
  }
}
