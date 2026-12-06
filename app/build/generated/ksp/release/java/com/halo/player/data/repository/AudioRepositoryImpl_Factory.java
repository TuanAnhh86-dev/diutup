package com.halo.player.data.repository;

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
public final class AudioRepositoryImpl_Factory implements Factory<AudioRepositoryImpl> {
  private final Provider<TrackDao> trackDaoProvider;

  public AudioRepositoryImpl_Factory(Provider<TrackDao> trackDaoProvider) {
    this.trackDaoProvider = trackDaoProvider;
  }

  @Override
  public AudioRepositoryImpl get() {
    return newInstance(trackDaoProvider.get());
  }

  public static AudioRepositoryImpl_Factory create(Provider<TrackDao> trackDaoProvider) {
    return new AudioRepositoryImpl_Factory(trackDaoProvider);
  }

  public static AudioRepositoryImpl newInstance(TrackDao trackDao) {
    return new AudioRepositoryImpl(trackDao);
  }
}
