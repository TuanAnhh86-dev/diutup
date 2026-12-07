package com.halo.player.playback.service;

import com.halo.player.core.datastore.HaloPreferences;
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

  private final Provider<CoilBitmapLoader> coilBitmapLoaderProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public HaloPlaybackService_MembersInjector(Provider<PlayerManager> playerManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<CoilBitmapLoader> coilBitmapLoaderProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.playerManagerProvider = playerManagerProvider;
    this.audioRepositoryProvider = audioRepositoryProvider;
    this.coilBitmapLoaderProvider = coilBitmapLoaderProvider;
    this.preferencesProvider = preferencesProvider;
  }

  public static MembersInjector<HaloPlaybackService> create(
      Provider<PlayerManager> playerManagerProvider,
      Provider<AudioRepository> audioRepositoryProvider,
      Provider<CoilBitmapLoader> coilBitmapLoaderProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new HaloPlaybackService_MembersInjector(playerManagerProvider, audioRepositoryProvider, coilBitmapLoaderProvider, preferencesProvider);
  }

  @Override
  public void injectMembers(HaloPlaybackService instance) {
    injectPlayerManager(instance, playerManagerProvider.get());
    injectAudioRepository(instance, audioRepositoryProvider.get());
    injectCoilBitmapLoader(instance, coilBitmapLoaderProvider.get());
    injectPreferences(instance, preferencesProvider.get());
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

  @InjectedFieldSignature("com.halo.player.playback.service.HaloPlaybackService.coilBitmapLoader")
  public static void injectCoilBitmapLoader(HaloPlaybackService instance,
      CoilBitmapLoader coilBitmapLoader) {
    instance.coilBitmapLoader = coilBitmapLoader;
  }

  @InjectedFieldSignature("com.halo.player.playback.service.HaloPlaybackService.preferences")
  public static void injectPreferences(HaloPlaybackService instance, HaloPreferences preferences) {
    instance.preferences = preferences;
  }
}
