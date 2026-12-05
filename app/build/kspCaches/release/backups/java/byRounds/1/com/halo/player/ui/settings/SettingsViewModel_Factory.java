package com.halo.player.ui.settings;

import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.core.datastore.PlayItPreferencesRepository;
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
public final class SettingsViewModel_Factory implements Factory<SettingsViewModel> {
  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<PlayItPreferencesRepository> overlayPrefsRepoProvider;

  public SettingsViewModel_Factory(Provider<HaloPreferences> preferencesProvider,
      Provider<PlayItPreferencesRepository> overlayPrefsRepoProvider) {
    this.preferencesProvider = preferencesProvider;
    this.overlayPrefsRepoProvider = overlayPrefsRepoProvider;
  }

  @Override
  public SettingsViewModel get() {
    return newInstance(preferencesProvider.get(), overlayPrefsRepoProvider.get());
  }

  public static SettingsViewModel_Factory create(Provider<HaloPreferences> preferencesProvider,
      Provider<PlayItPreferencesRepository> overlayPrefsRepoProvider) {
    return new SettingsViewModel_Factory(preferencesProvider, overlayPrefsRepoProvider);
  }

  public static SettingsViewModel newInstance(HaloPreferences preferences,
      PlayItPreferencesRepository overlayPrefsRepo) {
    return new SettingsViewModel(preferences, overlayPrefsRepo);
  }
}
