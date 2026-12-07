package com.halo.player.download;

import android.content.Context;
import com.halo.player.core.database.dao.TrackDao;
import com.halo.player.integration.tiktok.TikTokAudioExtractor;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata("dagger.hilt.android.qualifiers.ApplicationContext")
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
public final class AudioDownloadExecutor_Factory implements Factory<AudioDownloadExecutor> {
  private final Provider<Context> contextProvider;

  private final Provider<OkHttpClient> okHttpClientProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

  private final Provider<TrackDao> trackDaoProvider;

  public AudioDownloadExecutor_Factory(Provider<Context> contextProvider,
      Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<TrackDao> trackDaoProvider) {
    this.contextProvider = contextProvider;
    this.okHttpClientProvider = okHttpClientProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.tikTokAudioExtractorProvider = tikTokAudioExtractorProvider;
    this.trackDaoProvider = trackDaoProvider;
  }

  @Override
  public AudioDownloadExecutor get() {
    return newInstance(contextProvider.get(), okHttpClientProvider.get(), youTubeStreamExtractorProvider.get(), tikTokAudioExtractorProvider.get(), trackDaoProvider.get());
  }

  public static AudioDownloadExecutor_Factory create(Provider<Context> contextProvider,
      Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<TrackDao> trackDaoProvider) {
    return new AudioDownloadExecutor_Factory(contextProvider, okHttpClientProvider, youTubeStreamExtractorProvider, tikTokAudioExtractorProvider, trackDaoProvider);
  }

  public static AudioDownloadExecutor newInstance(Context context, OkHttpClient okHttpClient,
      YouTubeStreamExtractor youTubeStreamExtractor, TikTokAudioExtractor tikTokAudioExtractor,
      TrackDao trackDao) {
    return new AudioDownloadExecutor(context, okHttpClient, youTubeStreamExtractor, tikTokAudioExtractor, trackDao);
  }
}
