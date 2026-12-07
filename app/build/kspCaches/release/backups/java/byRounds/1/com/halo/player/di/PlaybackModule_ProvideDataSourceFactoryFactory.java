package com.halo.player.di;

import android.content.Context;
import androidx.media3.datasource.DataSource;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.integration.tiktok.TikTokAudioExtractor;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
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
public final class PlaybackModule_ProvideDataSourceFactoryFactory implements Factory<DataSource.Factory> {
  private final Provider<Context> contextProvider;

  private final Provider<OkHttpClient> okHttpClientProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public PlaybackModule_ProvideDataSourceFactoryFactory(Provider<Context> contextProvider,
      Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.contextProvider = contextProvider;
    this.okHttpClientProvider = okHttpClientProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.tikTokAudioExtractorProvider = tikTokAudioExtractorProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public DataSource.Factory get() {
    return provideDataSourceFactory(contextProvider.get(), okHttpClientProvider.get(), youTubeStreamExtractorProvider.get(), tikTokAudioExtractorProvider.get(), preferencesProvider.get());
  }

  public static PlaybackModule_ProvideDataSourceFactoryFactory create(
      Provider<Context> contextProvider, Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new PlaybackModule_ProvideDataSourceFactoryFactory(contextProvider, okHttpClientProvider, youTubeStreamExtractorProvider, tikTokAudioExtractorProvider, preferencesProvider);
  }

  public static DataSource.Factory provideDataSourceFactory(Context context,
      OkHttpClient okHttpClient, YouTubeStreamExtractor youTubeStreamExtractor,
      TikTokAudioExtractor tikTokAudioExtractor, HaloPreferences preferences) {
    return Preconditions.checkNotNullFromProvides(PlaybackModule.INSTANCE.provideDataSourceFactory(context, okHttpClient, youTubeStreamExtractor, tikTokAudioExtractor, preferences));
  }
}
