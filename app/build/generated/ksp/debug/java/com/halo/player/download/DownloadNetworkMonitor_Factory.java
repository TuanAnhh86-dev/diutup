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
public final class DownloadNetworkMonitor_Factory implements Factory<DownloadNetworkMonitor> {
  private final Provider<Context> contextProvider;

  public DownloadNetworkMonitor_Factory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public DownloadNetworkMonitor get() {
    return newInstance(contextProvider.get());
  }

  public static DownloadNetworkMonitor_Factory create(Provider<Context> contextProvider) {
    return new DownloadNetworkMonitor_Factory(contextProvider);
  }

  public static DownloadNetworkMonitor newInstance(Context context) {
    return new DownloadNetworkMonitor(context);
  }
}
