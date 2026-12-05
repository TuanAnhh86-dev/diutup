package com.halo.player.playback.service;

import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.domain.repository.PlaybackRepository;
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
public final class PlayItMediaActionReceiver_MembersInjector implements MembersInjector<PlayItMediaActionReceiver> {
  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  public PlayItMediaActionReceiver_MembersInjector(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<AudioRepository> audioRepositoryProvider) {
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
  }

  public static MembersInjector<PlayItMediaActionReceiver> create(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<AudioRepository> audioRepositoryProvider) {
    return new PlayItMediaActionReceiver_MembersInjector(playbackRepositoryProvider, audioRepositoryProvider);
  }

  @Override
  public void injectMembers(PlayItMediaActionReceiver instance) {
    injectPlaybackRepository(instance, playbackRepositoryProvider.get());
    injectAudioRepository(instance, audioRepositoryProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.playback.service.PlayItMediaActionReceiver.playbackRepository")
  public static void injectPlaybackRepository(PlayItMediaActionReceiver instance,
      PlaybackRepository playbackRepository) {
    instance.playbackRepository = playbackRepository;
  }

  @InjectedFieldSignature("com.halo.player.playback.service.PlayItMediaActionReceiver.audioRepository")
  public static void injectAudioRepository(PlayItMediaActionReceiver instance,
      AudioRepository audioRepository) {
    instance.audioRepository = audioRepository;
  }
}
