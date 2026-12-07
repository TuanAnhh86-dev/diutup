package com.halo.player.playback.player;

import android.content.Context;
import androidx.media3.common.AudioAttributes;
import androidx.media3.datasource.DataSource;
import com.halo.player.core.database.dao.PlaybackStateDao;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.integration.tiktok.TikTokAudioExtractor;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import com.halo.player.playback.queue.QueueManager;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("dagger.hilt.android.scopes.ServiceScoped")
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
public final class PlayerManager_Factory implements Factory<PlayerManager> {
  private final Provider<Context> contextProvider;

  private final Provider<QueueManager> queueManagerProvider;

  private final Provider<DataSource.Factory> dataSourceFactoryProvider;

  private final Provider<AudioAttributes> audioAttributesProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<PlaybackStateDao> playbackStateDaoProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public PlayerManager_Factory(Provider<Context> contextProvider,
      Provider<QueueManager> queueManagerProvider,
      Provider<DataSource.Factory> dataSourceFactoryProvider,
      Provider<AudioAttributes> audioAttributesProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaybackStateDao> playbackStateDaoProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.contextProvider = contextProvider;
    this.queueManagerProvider = queueManagerProvider;
    this.dataSourceFactoryProvider = dataSourceFactoryProvider;
    this.audioAttributesProvider = audioAttributesProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.tikTokAudioExtractorProvider = tikTokAudioExtractorProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.playbackStateDaoProvider = playbackStateDaoProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public PlayerManager get() {
    return newInstance(contextProvider.get(), queueManagerProvider.get(), dataSourceFactoryProvider.get(), audioAttributesProvider.get(), youTubeStreamExtractorProvider.get(), tikTokAudioExtractorProvider.get(), audioRepositoryProvider.get(), playbackStateDaoProvider.get(), preferencesProvider.get());
  }

  public static PlayerManager_Factory create(Provider<Context> contextProvider,
      Provider<QueueManager> queueManagerProvider,
      Provider<DataSource.Factory> dataSourceFactoryProvider,
      Provider<AudioAttributes> audioAttributesProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<PlaybackStateDao> playbackStateDaoProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new PlayerManager_Factory(contextProvider, queueManagerProvider, dataSourceFactoryProvider, audioAttributesProvider, youTubeStreamExtractorProvider, tikTokAudioExtractorProvider, audioRepositoryProvider, playbackStateDaoProvider, preferencesProvider);
  }

  public static PlayerManager newInstance(Context context, QueueManager queueManager,
      DataSource.Factory dataSourceFactory, AudioAttributes audioAttributes,
      YouTubeStreamExtractor youTubeStreamExtractor, TikTokAudioExtractor tikTokAudioExtractor,
      AudioRepository audioRepository, PlaybackStateDao playbackStateDao,
      HaloPreferences preferences) {
    return new PlayerManager(context, queueManager, dataSourceFactory, audioAttributes, youTubeStreamExtractor, tikTokAudioExtractor, audioRepository, playbackStateDao, preferences);
  }
}
