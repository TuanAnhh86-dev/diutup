package com.halo.player.companion.media;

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
public final class PlayItNotificationListenerService_MembersInjector implements MembersInjector<PlayItNotificationListenerService> {
  private final Provider<MediaSessionCompanion> mediaSessionCompanionProvider;

  public PlayItNotificationListenerService_MembersInjector(
      Provider<MediaSessionCompanion> mediaSessionCompanionProvider) {
    this.mediaSessionCompanionProvider = mediaSessionCompanionProvider;
  }

  public static MembersInjector<PlayItNotificationListenerService> create(
      Provider<MediaSessionCompanion> mediaSessionCompanionProvider) {
    return new PlayItNotificationListenerService_MembersInjector(mediaSessionCompanionProvider);
  }

  @Override
  public void injectMembers(PlayItNotificationListenerService instance) {
    injectMediaSessionCompanion(instance, mediaSessionCompanionProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.companion.media.PlayItNotificationListenerService.mediaSessionCompanion")
  public static void injectMediaSessionCompanion(PlayItNotificationListenerService instance,
      MediaSessionCompanion mediaSessionCompanion) {
    instance.mediaSessionCompanion = mediaSessionCompanion;
  }
}
