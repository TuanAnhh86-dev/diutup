package com.halo.player.companion.bubble;

import com.halo.player.companion.media.MediaSessionCompanion;
import com.halo.player.core.datastore.PlayItPreferencesRepository;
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
public final class PlayItFloatingBubbleService_MembersInjector implements MembersInjector<PlayItFloatingBubbleService> {
  private final Provider<PlayItPreferencesRepository> overlayPreferencesProvider;

  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<MediaSessionCompanion> mediaSessionCompanionProvider;

  public PlayItFloatingBubbleService_MembersInjector(
      Provider<PlayItPreferencesRepository> overlayPreferencesProvider,
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<MediaSessionCompanion> mediaSessionCompanionProvider) {
    this.overlayPreferencesProvider = overlayPreferencesProvider;
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.mediaSessionCompanionProvider = mediaSessionCompanionProvider;
  }

  public static MembersInjector<PlayItFloatingBubbleService> create(
      Provider<PlayItPreferencesRepository> overlayPreferencesProvider,
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<MediaSessionCompanion> mediaSessionCompanionProvider) {
    return new PlayItFloatingBubbleService_MembersInjector(overlayPreferencesProvider, playbackRepositoryProvider, mediaSessionCompanionProvider);
  }

  @Override
  public void injectMembers(PlayItFloatingBubbleService instance) {
    injectOverlayPreferences(instance, overlayPreferencesProvider.get());
    injectPlaybackRepository(instance, playbackRepositoryProvider.get());
    injectMediaSessionCompanion(instance, mediaSessionCompanionProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.companion.bubble.PlayItFloatingBubbleService.overlayPreferences")
  public static void injectOverlayPreferences(PlayItFloatingBubbleService instance,
      PlayItPreferencesRepository overlayPreferences) {
    instance.overlayPreferences = overlayPreferences;
  }

  @InjectedFieldSignature("com.halo.player.companion.bubble.PlayItFloatingBubbleService.playbackRepository")
  public static void injectPlaybackRepository(PlayItFloatingBubbleService instance,
      PlaybackRepository playbackRepository) {
    instance.playbackRepository = playbackRepository;
  }

  @InjectedFieldSignature("com.halo.player.companion.bubble.PlayItFloatingBubbleService.mediaSessionCompanion")
  public static void injectMediaSessionCompanion(PlayItFloatingBubbleService instance,
      MediaSessionCompanion mediaSessionCompanion) {
    instance.mediaSessionCompanion = mediaSessionCompanion;
  }
}
