package com.halo.player.ui.player;

import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.PlaybackRepository;
import com.halo.player.domain.usecase.PlayQueueUseCase;
import com.halo.player.domain.usecase.PlayTrackUseCase;
import com.halo.player.download.OfflineDownloadManager;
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

  public PlaybackViewModel_Factory(Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<SleepTimerManager> sleepTimerManagerProvider,
      Provider<PlayTrackUseCase> playTrackUseCaseProvider,
      Provider<PlayQueueUseCase> playQueueUseCaseProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider) {
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.sleepTimerManagerProvider = sleepTimerManagerProvider;
    this.playTrackUseCaseProvider = playTrackUseCaseProvider;
    this.playQueueUseCaseProvider = playQueueUseCaseProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.offlineDownloadManagerProvider = offlineDownloadManagerProvider;
  }

  @Override
  public PlaybackViewModel get() {
    return newInstance(playbackRepositoryProvider.get(), sleepTimerManagerProvider.get(), playTrackUseCaseProvider.get(), playQueueUseCaseProvider.get(), audioRepositoryProvider.get(), offlineDownloadManagerProvider.get());
  }

  public static PlaybackViewModel_Factory create(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<SleepTimerManager> sleepTimerManagerProvider,
      Provider<PlayTrackUseCase> playTrackUseCaseProvider,
      Provider<PlayQueueUseCase> playQueueUseCaseProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<OfflineDownloadManager> offlineDownloadManagerProvider) {
    return new PlaybackViewModel_Factory(playbackRepositoryProvider, sleepTimerManagerProvider, playTrackUseCaseProvider, playQueueUseCaseProvider, audioRepositoryProvider, offlineDownloadManagerProvider);
  }

  public static PlaybackViewModel newInstance(PlaybackRepository playbackRepository,
      SleepTimerManager sleepTimerManager, PlayTrackUseCase playTrackUseCase,
      PlayQueueUseCase playQueueUseCase, AudioRepository audioRepository,
      OfflineDownloadManager offlineDownloadManager) {
    return new PlaybackViewModel(playbackRepository, sleepTimerManager, playTrackUseCase, playQueueUseCase, audioRepository, offlineDownloadManager);
  }
}
