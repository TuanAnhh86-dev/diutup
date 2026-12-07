package com.halo.player.integration.tiktok;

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
public final class TikTokAudioExtractor_Factory implements Factory<TikTokAudioExtractor> {
  private final Provider<OkHttpClient> okHttpClientProvider;

  public TikTokAudioExtractor_Factory(Provider<OkHttpClient> okHttpClientProvider) {
    this.okHttpClientProvider = okHttpClientProvider;
  }

  @Override
  public TikTokAudioExtractor get() {
    return newInstance(okHttpClientProvider.get());
  }

  public static TikTokAudioExtractor_Factory create(Provider<OkHttpClient> okHttpClientProvider) {
    return new TikTokAudioExtractor_Factory(okHttpClientProvider);
  }

  public static TikTokAudioExtractor newInstance(OkHttpClient okHttpClient) {
    return new TikTokAudioExtractor(okHttpClient);
  }
}
