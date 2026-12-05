package com.halo.player.integration.youtube;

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
public final class ClipboardLinkState_Factory implements Factory<ClipboardLinkState> {
  @Override
  public ClipboardLinkState get() {
    return newInstance();
  }

  public static ClipboardLinkState_Factory create() {
    return InstanceHolder.INSTANCE;
  }

  public static ClipboardLinkState newInstance() {
    return new ClipboardLinkState();
  }

  private static final class InstanceHolder {
    private static final ClipboardLinkState_Factory INSTANCE = new ClipboardLinkState_Factory();
  }
}
