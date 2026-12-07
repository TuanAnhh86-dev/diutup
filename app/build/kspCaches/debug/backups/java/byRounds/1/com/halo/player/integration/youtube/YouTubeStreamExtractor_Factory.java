package com.halo.player.integration.youtube;

import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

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

  private final Provider<OkHttpClient> okHttpClientProvider;

  private final Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider;

  public YouTubeStreamExtractor_Factory(Provider<OkHttpDownloader> downloaderProvider,
      Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider) {
    this.downloaderProvider = downloaderProvider;
    this.okHttpClientProvider = okHttpClientProvider;
    this.youTubeAuthHeaderProvider = youTubeAuthHeaderProvider;
  }

  @Override
  public YouTubeStreamExtractor get() {
    return newInstance(downloaderProvider.get(), okHttpClientProvider.get(), youTubeAuthHeaderProvider.get());
  }

  public static YouTubeStreamExtractor_Factory create(Provider<OkHttpDownloader> downloaderProvider,
      Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider) {
    return new YouTubeStreamExtractor_Factory(downloaderProvider, okHttpClientProvider, youTubeAuthHeaderProvider);
  }

  public static YouTubeStreamExtractor newInstance(OkHttpDownloader downloader,
      OkHttpClient okHttpClient, YouTubeAuthHeaderProvider youTubeAuthHeaderProvider) {
    return new YouTubeStreamExtractor(downloader, okHttpClient, youTubeAuthHeaderProvider);
  }
}
