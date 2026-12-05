package com.halo.player.core.backup;

import com.halo.player.core.database.AppDatabase;
import com.halo.player.core.database.dao.PlaylistDao;
import com.halo.player.core.database.dao.TrackDao;
import com.halo.player.core.datastore.HaloPreferences;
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
public final class RoomBackupStore_Factory implements Factory<RoomBackupStore> {
  private final Provider<AppDatabase> appDatabaseProvider;

  private final Provider<TrackDao> trackDaoProvider;

  private final Provider<PlaylistDao> playlistDaoProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public RoomBackupStore_Factory(Provider<AppDatabase> appDatabaseProvider,
      Provider<TrackDao> trackDaoProvider, Provider<PlaylistDao> playlistDaoProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.appDatabaseProvider = appDatabaseProvider;
    this.trackDaoProvider = trackDaoProvider;
    this.playlistDaoProvider = playlistDaoProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public RoomBackupStore get() {
    return newInstance(appDatabaseProvider.get(), trackDaoProvider.get(), playlistDaoProvider.get(), preferencesProvider.get());
  }

  public static RoomBackupStore_Factory create(Provider<AppDatabase> appDatabaseProvider,
      Provider<TrackDao> trackDaoProvider, Provider<PlaylistDao> playlistDaoProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new RoomBackupStore_Factory(appDatabaseProvider, trackDaoProvider, playlistDaoProvider, preferencesProvider);
  }

  public static RoomBackupStore newInstance(AppDatabase appDatabase, TrackDao trackDao,
      PlaylistDao playlistDao, HaloPreferences preferences) {
    return new RoomBackupStore(appDatabase, trackDao, playlistDao, preferences);
  }
}
