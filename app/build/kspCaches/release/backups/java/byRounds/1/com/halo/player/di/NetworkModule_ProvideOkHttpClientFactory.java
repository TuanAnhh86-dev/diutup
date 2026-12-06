package com.halo.player.di;

import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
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
public final class NetworkModule_ProvideOkHttpClientFactory implements Factory<OkHttpClient> {
  private final Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider;

  public NetworkModule_ProvideOkHttpClientFactory(
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider) {
    this.youTubeAuthHeaderProvider = youTubeAuthHeaderProvider;
  }

  @Override
  public OkHttpClient get() {
    return provideOkHttpClient(youTubeAuthHeaderProvider.get());
  }

  public static NetworkModule_ProvideOkHttpClientFactory create(
      Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider) {
    return new NetworkModule_ProvideOkHttpClientFactory(youTubeAuthHeaderProvider);
  }

  public static OkHttpClient provideOkHttpClient(
      YouTubeAuthHeaderProvider youTubeAuthHeaderProvider) {
    return Preconditions.checkNotNullFromProvides(NetworkModule.INSTANCE.provideOkHttpClient(youTubeAuthHeaderProvider));
  }
}
