package com.halo.player.download;

import android.content.Context;
import androidx.work.WorkerParameters;
import com.halo.player.core.database.dao.TrackDao;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import dagger.internal.DaggerGenerated;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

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
public final class AudioDownloadWorker_Factory {
  private final Provider<OkHttpClient> okHttpClientProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<TrackDao> trackDaoProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<DownloadEventBus> downloadEventBusProvider;

  public AudioDownloadWorker_Factory(Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TrackDao> trackDaoProvider, Provider<HaloPreferences> preferencesProvider,
      Provider<DownloadEventBus> downloadEventBusProvider) {
    this.okHttpClientProvider = okHttpClientProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.trackDaoProvider = trackDaoProvider;
    this.preferencesProvider = preferencesProvider;
    this.downloadEventBusProvider = downloadEventBusProvider;
  }

  public AudioDownloadWorker get(Context appContext, WorkerParameters workerParams) {
    return newInstance(appContext, workerParams, okHttpClientProvider.get(), youTubeStreamExtractorProvider.get(), trackDaoProvider.get(), preferencesProvider.get(), downloadEventBusProvider.get());
  }

  public static AudioDownloadWorker_Factory create(Provider<OkHttpClient> okHttpClientProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TrackDao> trackDaoProvider, Provider<HaloPreferences> preferencesProvider,
      Provider<DownloadEventBus> downloadEventBusProvider) {
    return new AudioDownloadWorker_Factory(okHttpClientProvider, youTubeStreamExtractorProvider, trackDaoProvider, preferencesProvider, downloadEventBusProvider);
  }

  public static AudioDownloadWorker newInstance(Context appContext, WorkerParameters workerParams,
      OkHttpClient okHttpClient, YouTubeStreamExtractor youTubeStreamExtractor, TrackDao trackDao,
      HaloPreferences preferences, DownloadEventBus downloadEventBus) {
    return new AudioDownloadWorker(appContext, workerParams, okHttpClient, youTubeStreamExtractor, trackDao, preferences, downloadEventBus);
  }
}
