package com.halo.player.domain.usecase;

import com.halo.player.domain.repository.HistoryRepository;
import com.halo.player.domain.repository.PlaybackRepository;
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
public final class PlayQueueUseCase_Factory implements Factory<PlayQueueUseCase> {
  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<HistoryRepository> historyRepositoryProvider;

  public PlayQueueUseCase_Factory(Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<HistoryRepository> historyRepositoryProvider) {
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.historyRepositoryProvider = historyRepositoryProvider;
  }

  @Override
  public PlayQueueUseCase get() {
    return newInstance(playbackRepositoryProvider.get(), historyRepositoryProvider.get());
  }

  public static PlayQueueUseCase_Factory create(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<HistoryRepository> historyRepositoryProvider) {
    return new PlayQueueUseCase_Factory(playbackRepositoryProvider, historyRepositoryProvider);
  }

  public static PlayQueueUseCase newInstance(PlaybackRepository playbackRepository,
      HistoryRepository historyRepository) {
    return new PlayQueueUseCase(playbackRepository, historyRepository);
  }
}
