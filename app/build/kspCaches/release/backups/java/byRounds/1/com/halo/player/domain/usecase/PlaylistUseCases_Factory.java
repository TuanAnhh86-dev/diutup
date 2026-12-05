package com.halo.player.domain.usecase;

import com.halo.player.domain.repository.PlaylistRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata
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
public final class PlaylistUseCases_Factory implements Factory<PlaylistUseCases> {
  private final Provider<PlaylistRepository> playlistRepositoryProvider;

  public PlaylistUseCases_Factory(Provider<PlaylistRepository> playlistRepositoryProvider) {
    this.playlistRepositoryProvider = playlistRepositoryProvider;
  }

  @Override
  public PlaylistUseCases get() {
    return newInstance(playlistRepositoryProvider.get());
  }

  public static PlaylistUseCases_Factory create(
      Provider<PlaylistRepository> playlistRepositoryProvider) {
    return new PlaylistUseCases_Factory(playlistRepositoryProvider);
  }

  public static PlaylistUseCases newInstance(PlaylistRepository playlistRepository) {
    return new PlaylistUseCases(playlistRepository);
  }
}
