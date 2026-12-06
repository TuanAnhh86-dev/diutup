package com.halo.player.integration.youtube;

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
public final class YouTubeAuthHeaderProvider_Factory implements Factory<YouTubeAuthHeaderProvider> {
  private final Provider<HaloPreferences> preferencesProvider;

  public YouTubeAuthHeaderProvider_Factory(Provider<HaloPreferences> preferencesProvider) {
    this.preferencesProvider = preferencesProvider;
  }

  @Override
  public YouTubeAuthHeaderProvider get() {
    return newInstance(preferencesProvider.get());
  }

  public static YouTubeAuthHeaderProvider_Factory create(
      Provider<HaloPreferences> preferencesProvider) {
    return new YouTubeAuthHeaderProvider_Factory(preferencesProvider);
  }

  public static YouTubeAuthHeaderProvider newInstance(HaloPreferences preferences) {
    return new YouTubeAuthHeaderProvider(preferences);
  }
}
