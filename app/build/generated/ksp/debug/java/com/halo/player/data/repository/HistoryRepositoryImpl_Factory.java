package com.halo.player.data.repository;

import com.halo.player.core.database.dao.HistoryDao;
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
public final class HistoryRepositoryImpl_Factory implements Factory<HistoryRepositoryImpl> {
  private final Provider<HistoryDao> historyDaoProvider;

  private final Provider<TrackDao> trackDaoProvider;

  public HistoryRepositoryImpl_Factory(Provider<HistoryDao> historyDaoProvider,
      Provider<TrackDao> trackDaoProvider) {
    this.historyDaoProvider = historyDaoProvider;
    this.trackDaoProvider = trackDaoProvider;
  }

  @Override
  public HistoryRepositoryImpl get() {
    return newInstance(historyDaoProvider.get(), trackDaoProvider.get());
  }

  public static HistoryRepositoryImpl_Factory create(Provider<HistoryDao> historyDaoProvider,
      Provider<TrackDao> trackDaoProvider) {
    return new HistoryRepositoryImpl_Factory(historyDaoProvider, trackDaoProvider);
  }

  public static HistoryRepositoryImpl newInstance(HistoryDao historyDao, TrackDao trackDao) {
    return new HistoryRepositoryImpl(historyDao, trackDao);
  }
}
