package com.halo.player.companion.media;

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
public final class MediaSessionCompanion_Factory implements Factory<MediaSessionCompanion> {
  private final Provider<Context> contextProvider;

  public MediaSessionCompanion_Factory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public MediaSessionCompanion get() {
    return newInstance(contextProvider.get());
  }

  public static MediaSessionCompanion_Factory create(Provider<Context> contextProvider) {
    return new MediaSessionCompanion_Factory(contextProvider);
  }

  public static MediaSessionCompanion newInstance(Context context) {
    return new MediaSessionCompanion(context);
  }
}
