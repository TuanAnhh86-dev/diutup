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
public final class DownloadSessionTracker_Factory implements Factory<DownloadSessionTracker> {
  @Override
  public DownloadSessionTracker get() {
    return newInstance();
  }

  public static DownloadSessionTracker_Factory create() {
    return InstanceHolder.INSTANCE;
  }

  public static DownloadSessionTracker newInstance() {
    return new DownloadSessionTracker();
  }

  private static final class InstanceHolder {
    private static final DownloadSessionTracker_Factory INSTANCE = new DownloadSessionTracker_Factory();
  }
}
