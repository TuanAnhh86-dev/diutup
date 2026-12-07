package com.halo.player.overlay;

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
public final class AppVisibilityTracker_Factory implements Factory<AppVisibilityTracker> {
  @Override
  public AppVisibilityTracker get() {
    return newInstance();
  }

  public static AppVisibilityTracker_Factory create() {
    return InstanceHolder.INSTANCE;
  }

  public static AppVisibilityTracker newInstance() {
    return new AppVisibilityTracker();
  }

  private static final class InstanceHolder {
    private static final AppVisibilityTracker_Factory INSTANCE = new AppVisibilityTracker_Factory();
  }
}
