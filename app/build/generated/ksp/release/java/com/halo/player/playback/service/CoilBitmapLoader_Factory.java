package com.halo.player.playback.service;

import android.content.Context;
import coil.ImageLoader;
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
public final class CoilBitmapLoader_Factory implements Factory<CoilBitmapLoader> {
  private final Provider<Context> contextProvider;

  private final Provider<ImageLoader> imageLoaderProvider;

  public CoilBitmapLoader_Factory(Provider<Context> contextProvider,
      Provider<ImageLoader> imageLoaderProvider) {
    this.contextProvider = contextProvider;
    this.imageLoaderProvider = imageLoaderProvider;
  }

  @Override
  public CoilBitmapLoader get() {
    return newInstance(contextProvider.get(), imageLoaderProvider.get());
  }

  public static CoilBitmapLoader_Factory create(Provider<Context> contextProvider,
      Provider<ImageLoader> imageLoaderProvider) {
    return new CoilBitmapLoader_Factory(contextProvider, imageLoaderProvider);
  }

  public static CoilBitmapLoader newInstance(Context context, ImageLoader imageLoader) {
    return new CoilBitmapLoader(context, imageLoader);
  }
}
