package com.halo.player.core.datastore;

import android.content.Context;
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
public final class PlayItOverlayPreferencesImpl_Factory implements Factory<PlayItOverlayPreferencesImpl> {
  private final Provider<Context> contextProvider;

  public PlayItOverlayPreferencesImpl_Factory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public PlayItOverlayPreferencesImpl get() {
    return newInstance(contextProvider.get());
  }

  public static PlayItOverlayPreferencesImpl_Factory create(Provider<Context> contextProvider) {
    return new PlayItOverlayPreferencesImpl_Factory(contextProvider);
  }

  public static PlayItOverlayPreferencesImpl newInstance(Context context) {
    return new PlayItOverlayPreferencesImpl(context);
  }
}
