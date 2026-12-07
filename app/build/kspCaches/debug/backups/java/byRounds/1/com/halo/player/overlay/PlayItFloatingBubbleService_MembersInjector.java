package com.halo.player.overlay;

import coil.ImageLoader;
import com.halo.player.core.datastore.HaloPreferences;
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
  private final Provider<PlaybackRepository> playbackRepositoryProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<ImageLoader> imageLoaderProvider;

  private final Provider<AppVisibilityTracker> appVisibilityTrackerProvider;

  public PlayItFloatingBubbleService_MembersInjector(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider, Provider<ImageLoader> imageLoaderProvider,
      Provider<AppVisibilityTracker> appVisibilityTrackerProvider) {
    this.playbackRepositoryProvider = playbackRepositoryProvider;
    this.preferencesProvider = preferencesProvider;
    this.imageLoaderProvider = imageLoaderProvider;
    this.appVisibilityTrackerProvider = appVisibilityTrackerProvider;
  }

  public static MembersInjector<PlayItFloatingBubbleService> create(
      Provider<PlaybackRepository> playbackRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider, Provider<ImageLoader> imageLoaderProvider,
      Provider<AppVisibilityTracker> appVisibilityTrackerProvider) {
    return new PlayItFloatingBubbleService_MembersInjector(playbackRepositoryProvider, preferencesProvider, imageLoaderProvider, appVisibilityTrackerProvider);
  }

  @Override
  public void injectMembers(PlayItFloatingBubbleService instance) {
    injectPlaybackRepository(instance, playbackRepositoryProvider.get());
    injectPreferences(instance, preferencesProvider.get());
    injectImageLoader(instance, imageLoaderProvider.get());
    injectAppVisibilityTracker(instance, appVisibilityTrackerProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.overlay.PlayItFloatingBubbleService.playbackRepository")
  public static void injectPlaybackRepository(PlayItFloatingBubbleService instance,
      PlaybackRepository playbackRepository) {
    instance.playbackRepository = playbackRepository;
  }

  @InjectedFieldSignature("com.halo.player.overlay.PlayItFloatingBubbleService.preferences")
  public static void injectPreferences(PlayItFloatingBubbleService instance,
      HaloPreferences preferences) {
    instance.preferences = preferences;
  }

  @InjectedFieldSignature("com.halo.player.overlay.PlayItFloatingBubbleService.imageLoader")
  public static void injectImageLoader(PlayItFloatingBubbleService instance,
      ImageLoader imageLoader) {
    instance.imageLoader = imageLoader;
  }

  @InjectedFieldSignature("com.halo.player.overlay.PlayItFloatingBubbleService.appVisibilityTracker")
  public static void injectAppVisibilityTracker(PlayItFloatingBubbleService instance,
      AppVisibilityTracker appVisibilityTracker) {
    instance.appVisibilityTracker = appVisibilityTracker;
  }
}
