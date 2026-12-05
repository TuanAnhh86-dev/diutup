package com.halo.player.core.backup.cloud;

import com.halo.player.core.datastore.HaloPreferences;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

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
public final class GoogleDriveSyncManager_Factory implements Factory<GoogleDriveSyncManager> {
  private final Provider<OkHttpClient> okHttpClientProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public GoogleDriveSyncManager_Factory(Provider<OkHttpClient> okHttpClientProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.okHttpClientProvider = okHttpClientProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public GoogleDriveSyncManager get() {
    return newInstance(okHttpClientProvider.get(), preferencesProvider.get());
  }

  public static GoogleDriveSyncManager_Factory create(Provider<OkHttpClient> okHttpClientProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new GoogleDriveSyncManager_Factory(okHttpClientProvider, preferencesProvider);
  }

  public static GoogleDriveSyncManager newInstance(OkHttpClient okHttpClient,
      HaloPreferences preferences) {
    return new GoogleDriveSyncManager(okHttpClient, preferences);
  }
}
