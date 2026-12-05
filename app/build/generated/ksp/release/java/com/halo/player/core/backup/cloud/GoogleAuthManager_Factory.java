package com.halo.player.core.backup.cloud;

import android.content.Context;
import com.halo.player.core.datastore.HaloPreferences;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata("dagger.hilt.android.qualifiers.ApplicationContext")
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
public final class GoogleAuthManager_Factory implements Factory<GoogleAuthManager> {
  private final Provider<Context> appContextProvider;

  private final Provider<HaloPreferences> preferencesProvider;

  public GoogleAuthManager_Factory(Provider<Context> appContextProvider,
      Provider<HaloPreferences> preferencesProvider) {
    this.appContextProvider = appContextProvider;
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public GoogleAuthManager get() {
    return newInstance(appContextProvider.get(), preferencesProvider.get());
  }

  public static GoogleAuthManager_Factory create(Provider<Context> appContextProvider,
      Provider<HaloPreferences> preferencesProvider) {
    return new GoogleAuthManager_Factory(appContextProvider, preferencesProvider);
  }

  public static GoogleAuthManager newInstance(Context appContext, HaloPreferences preferences) {
    return new GoogleAuthManager(appContext, preferences);
  }
}
