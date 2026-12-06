package com.halo.player.download;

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
public final class DownloadNotificationHelper_Factory implements Factory<DownloadNotificationHelper> {
  private final Provider<Context> contextProvider;

  public DownloadNotificationHelper_Factory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public DownloadNotificationHelper get() {
    return newInstance(contextProvider.get());
  }

  public static DownloadNotificationHelper_Factory create(Provider<Context> contextProvider) {
    return new DownloadNotificationHelper_Factory(contextProvider);
  }

  public static DownloadNotificationHelper newInstance(Context context) {
    return new DownloadNotificationHelper(context);
  }
}
