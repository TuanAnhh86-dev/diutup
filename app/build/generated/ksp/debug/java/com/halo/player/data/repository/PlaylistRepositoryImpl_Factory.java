package com.halo.player.data.repository;

import com.halo.player.core.database.dao.PlaylistDao;
import com.halo.player.core.database.dao.TrackDao;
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
public final class PlaylistRepositoryImpl_Factory implements Factory<PlaylistRepositoryImpl> {
  private final Provider<PlaylistDao> playlistDaoProvider;

  private final Provider<TrackDao> trackDaoProvider;

  public PlaylistRepositoryImpl_Factory(Provider<PlaylistDao> playlistDaoProvider,
      Provider<TrackDao> trackDaoProvider) {
    this.playlistDaoProvider = playlistDaoProvider;
    this.trackDaoProvider = trackDaoProvider;
  }

  @Override
  public PlaylistRepositoryImpl get() {
    return newInstance(playlistDaoProvider.get(), trackDaoProvider.get());
  }

  public static PlaylistRepositoryImpl_Factory create(Provider<PlaylistDao> playlistDaoProvider,
      Provider<TrackDao> trackDaoProvider) {
    return new PlaylistRepositoryImpl_Factory(playlistDaoProvider, trackDaoProvider);
  }

  public static PlaylistRepositoryImpl newInstance(PlaylistDao playlistDao, TrackDao trackDao) {
    return new PlaylistRepositoryImpl(playlistDao, trackDao);
  }
}
