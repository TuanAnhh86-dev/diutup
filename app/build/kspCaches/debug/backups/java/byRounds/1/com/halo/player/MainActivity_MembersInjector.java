package com.halo.player;

import com.halo.player.core.backup.cloud.DriveSyncQueueManager;
import com.halo.player.core.backup.cloud.GoogleAuthManager;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase;
import com.halo.player.integration.tiktok.TikTokAudioExtractor;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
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
public final class MainActivity_MembersInjector implements MembersInjector<MainActivity> {
  private final Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

  private final Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider;

  private final Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<GoogleAuthManager> googleAuthManagerProvider;

  private final Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider;

  public MainActivity_MembersInjector(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider) {
    this.youTubeStreamExtractorProvider = youTubeStreamExtractorProvider;
    this.importYouTubePlaylistUseCaseProvider = importYouTubePlaylistUseCaseProvider;
    this.tikTokAudioExtractorProvider = tikTokAudioExtractorProvider;
    this.preferencesProvider = preferencesProvider;
    this.googleAuthManagerProvider = googleAuthManagerProvider;
    this.driveSyncQueueManagerProvider = driveSyncQueueManagerProvider;
  }

  public static MembersInjector<MainActivity> create(
      Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider,
      Provider<ImportYouTubePlaylistUseCase> importYouTubePlaylistUseCaseProvider,
      Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider,
      Provider<HaloPreferences> preferencesProvider,
      Provider<GoogleAuthManager> googleAuthManagerProvider,
      Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider) {
    return new MainActivity_MembersInjector(youTubeStreamExtractorProvider, importYouTubePlaylistUseCaseProvider, tikTokAudioExtractorProvider, preferencesProvider, googleAuthManagerProvider, driveSyncQueueManagerProvider);
  }

  @Override
  public void injectMembers(MainActivity instance) {
    injectYouTubeStreamExtractor(instance, youTubeStreamExtractorProvider.get());
    injectImportYouTubePlaylistUseCase(instance, importYouTubePlaylistUseCaseProvider.get());
    injectTikTokAudioExtractor(instance, tikTokAudioExtractorProvider.get());
    injectPreferences(instance, preferencesProvider.get());
    injectGoogleAuthManager(instance, googleAuthManagerProvider.get());
    injectDriveSyncQueueManager(instance, driveSyncQueueManagerProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.youTubeStreamExtractor")
  public static void injectYouTubeStreamExtractor(MainActivity instance,
      YouTubeStreamExtractor youTubeStreamExtractor) {
    instance.youTubeStreamExtractor = youTubeStreamExtractor;
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.importYouTubePlaylistUseCase")
  public static void injectImportYouTubePlaylistUseCase(MainActivity instance,
      ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase) {
    instance.importYouTubePlaylistUseCase = importYouTubePlaylistUseCase;
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.tikTokAudioExtractor")
  public static void injectTikTokAudioExtractor(MainActivity instance,
      TikTokAudioExtractor tikTokAudioExtractor) {
    instance.tikTokAudioExtractor = tikTokAudioExtractor;
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.preferences")
  public static void injectPreferences(MainActivity instance, HaloPreferences preferences) {
    instance.preferences = preferences;
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.googleAuthManager")
  public static void injectGoogleAuthManager(MainActivity instance,
      GoogleAuthManager googleAuthManager) {
    instance.googleAuthManager = googleAuthManager;
  }

  @InjectedFieldSignature("com.halo.player.MainActivity.driveSyncQueueManager")
  public static void injectDriveSyncQueueManager(MainActivity instance,
      DriveSyncQueueManager driveSyncQueueManager) {
    instance.driveSyncQueueManager = driveSyncQueueManager;
  }
}
