package com.halo.player.playback.service;

import com.halo.player.domain.repository.AudioRepository;
import com.halo.player.playback.player.PlayerManager;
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
public final class HaloPlaybackService_MembersInjector implements MembersInjector<HaloPlaybackService> {
  private final Provider<PlayerManager> playerManagerProvider;

  private final Provider<AudioRepository> audioRepositoryProvider;

  public HaloPlaybackService_MembersInjector(Provider<PlayerManager> playerManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider) {
    this.playerManagerProvider = playerManagerProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
  }

  public static MembersInjector<HaloPlaybackService> create(
      Provider<PlayerManager> playerManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider) {
    return new HaloPlaybackService_MembersInjector(playerManagerProvider, audioRepositoryProvider);
  }

  @Override
  public void injectMembers(HaloPlaybackService instance) {
    injectPlayerManager(instance, playerManagerProvider.get());
    injectAudioRepository(instance, audioRepositoryProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.playback.service.HaloPlaybackService.playerManager")
  public static void injectPlayerManager(HaloPlaybackService instance,
      PlayerManager playerManager) {
    instance.playerManager = playerManager;
  }

  @InjectedFieldSignature("com.halo.player.playback.service.HaloPlaybackService.audioRepository")
  public static void injectAudioRepository(HaloPlaybackService instance,
      AudioRepository audioRepository) {
    instance.audioRepository = audioRepository;
  }
}
