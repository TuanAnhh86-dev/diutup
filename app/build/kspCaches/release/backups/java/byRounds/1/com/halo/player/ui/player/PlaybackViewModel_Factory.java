package com.halo.player.ui.player;

import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.PlaybackRepository;
import com.halo.player.domain.usecase.PlayQueueUseCase;
import com.halo.player.domain.usecase.PlayTrackUseCase;
import com.halo.player.download.OfflineDownloadManager;
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import com.halo.player.smart.timer.SleepTimerManager;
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
public final class PlaybackViewModel_Factory implements Factory<PlaybackViewModel> {
  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<SleepTimerManager> sleepTimerManagerProvider;

  private final Provider<PlayTrackUseCase> playTrackUseCaseProvider;

  private final Provider<PlayQueueUseCase> playQueueUseCaseProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  private final Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider;

  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  public PlaybackViewModel_Factory(Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<SleepTimerManager> sleepTimerManagerProvider,
      Provider<PlayTrackUseCase> playTrackUseCaseProvider,
      Provider<PlayQueueUseCase> playQueueUseCaseProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.sleepTimerManagerProvider = sleepTimerManagerProvider;
    this.playTrackUseCaseProvider = playTrackUseCaseProvider;
    this.playQueueUseCaseProvider = playQueueUseCaseProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
    this.preferencesProvider = preferencesProvider;
    this.youTubeAuthHeaderProvider = youTubeAuthHeaderProvider;
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
  }

  @Override
  public PlaybackViewModel get() {
    return newInstance(playbackRepositoryProvider.get(), sleepTimerManagerProvider.get(), playTrackUseCaseProvider.get(), playQueueUseCaseProvider.get(), audioRepositoryProvider.get(), offlineDownloadManagerProvider.get(), preferencesProvider.get(), youTubeAuthHeaderProvider.get(), youTubeStreamExtractorProvider.get());
  }

  public static PlaybackViewModel_Factory create(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<SleepTimerManager> sleepTimerManagerProvider,
      Provider<PlayTrackUseCase> playTrackUseCaseProvider,
      Provider<PlayQueueUseCase> playQueueUseCaseProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider,
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider) {
    return new PlaybackViewModel_Factory(playbackRepositoryProvider, sleepTimerManagerProvider, playTrackUseCaseProvider, playQueueUseCaseProvider, audioRepositoryProvider, offlineDownloadManagerProvider, preferencesProvider, youTubeAuthHeaderProvider, youTubeStreamExtractorProvider);
  }

  public static PlaybackViewModel newInstance(PlaybackRepository playbackRepository,
      SleepTimerManager sleepTimerManager, PlayTrackUseCase playTrackUseCase,
      PlayQueueUseCase playQueueUseCase, AudioRepository audioRepository,
      OfflineDownloadManager offlineDownloadManager, HaloPreferences preferences,
      YouTubeAuthHeaderProvider youTubeAuthHeaderProvider,
      YouTubeStreamExtractor youTubeStreamExtractor) {
    return new PlaybackViewModel(playbackRepository, sleepTimerManager, playTrackUseCase, playQueueUseCase, audioRepository, offlineDownloadManager, preferences, youTubeAuthHeaderProvider, youTubeStreamExtractor);
  }
}
