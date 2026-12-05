package com.halo.player.integration.youtube;

import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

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
public final class OkHttpDownloader_Factory implements Factory<OkHttpDownloader> {
  private final Provider<OkHttpClient> clientProvider;

  public OkHttpDownloader_Factory(Provider<OkHttpClient> clientProvider) {
    this.clientProvider = clientProvider;
  }

  @Override
  public OkHttpDownloader get() {
    return newInstance(clientProvider.get());
  }

  public static OkHttpDownloader_Factory create(Provider<OkHttpClient> clientProvider) {
    return new OkHttpDownloader_Factory(clientProvider);
  }

  public static OkHttpDownloader newInstance(OkHttpClient client) {
    return new OkHttpDownloader(client);
  }
}
