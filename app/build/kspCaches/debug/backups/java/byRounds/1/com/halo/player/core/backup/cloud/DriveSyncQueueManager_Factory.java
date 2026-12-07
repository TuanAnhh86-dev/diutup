package com.halo.player.core.backup.cloud;

import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.repository.PlaylistRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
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
public final class DriveSyncQueueManager_Factory implements Factory<DriveSyncQueueManager> {
  private final Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider;

  private final Provider<PlaylistRepository> playlistRepositoryProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public DriveSyncQueueManager_Factory(
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider,
      Provider<PlaylistRepository> playlistRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.googleDriveSyncManagerProvider = googleDriveSyncManagerProvider;
    this.playlistRepositoryProvider = playlistRepositoryProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public DriveSyncQueueManager get() {
    return newInstance(googleDriveSyncManagerProvider.get(), playlistRepositoryProvider.get(), preferencesProvider.get());
  }

  public static DriveSyncQueueManager_Factory create(
      Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider,
      Provider<PlaylistRepository> playlistRepositoryProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new DriveSyncQueueManager_Factory(googleDriveSyncManagerProvider, playlistRepositoryProvider, preferencesProvider);
  }

  public static DriveSyncQueueManager newInstance(GoogleDriveSyncManager googleDriveSyncManager,
      PlaylistRepository playlistRepository, HaloPreferences preferences) {
    return new DriveSyncQueueManager(googleDriveSyncManager, playlistRepository, preferences);
  }
}
