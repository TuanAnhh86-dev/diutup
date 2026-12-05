package com.halo.player.di;

import com.halo.player.core.database.AppDatabase;
import com.halo.player.core.database.dao.PlaybackStateDao;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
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
public final class DatabaseModule_ProvidePlaybackStateDaoFactory implements Factory<PlaybackStateDao> {
  private final Provider<AppDatabase> databaseProvider;

  public DatabaseModule_ProvidePlaybackStateDaoFactory(Provider<AppDatabase> databaseProvider) {
    this.databaseProvider = databaseProvider;
  }

  @Override
  public PlaybackStateDao get() {
    return providePlaybackStateDao(databaseProvider.get());
  }

  public static DatabaseModule_ProvidePlaybackStateDaoFactory create(
      Provider<AppDatabase> databaseProvider) {
    return new DatabaseModule_ProvidePlaybackStateDaoFactory(databaseProvider);
  }

  public static PlaybackStateDao providePlaybackStateDao(AppDatabase database) {
    return Preconditions.checkNotNullFromProvides(DatabaseModule.INSTANCE.providePlaybackStateDao(database));
  }
}
