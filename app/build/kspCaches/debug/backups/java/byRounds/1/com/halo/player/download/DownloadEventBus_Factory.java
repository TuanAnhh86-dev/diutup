package com.halo.player.download;

import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;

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
public final class DownloadEventBus_Factory implements Factory<DownloadEventBus> {
  @Override
  public DownloadEventBus get() {
    return newInstance();
  }

  public static DownloadEventBus_Factory create() {
    return InstanceHolder.INSTANCE;
  }

  public static DownloadEventBus newInstance() {
    return new DownloadEventBus();
  }

  private static final class InstanceHolder {
    private static final DownloadEventBus_Factory INSTANCE = new DownloadEventBus_Factory();
  }
}
