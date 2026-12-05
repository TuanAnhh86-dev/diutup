package com.halo.player.di;

import com.halo.player.integration.youtube.OkHttpDownloader;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import org.schabi.newpipe.extractor.downloader.Downloader;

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
public final class NetworkModule_ProvideNewPipeDownloaderFactory implements Factory<Downloader> {
  private final Provider<OkHttpDownloader> okHttpDownloaderProvider;

  public NetworkModule_ProvideNewPipeDownloaderFactory(
      Provider<OkHttpDownloader> okHttpDownloaderProvider) {
    this.okHttpDownloaderProvider = okHttpDownloaderProvider;
  }

  @Override
  public Downloader get() {
    return provideNewPipeDownloader(okHttpDownloaderProvider.get());
  }

  public static NetworkModule_ProvideNewPipeDownloaderFactory create(
      Provider<OkHttpDownloader> okHttpDownloaderProvider) {
    return new NetworkModule_ProvideNewPipeDownloaderFactory(okHttpDownloaderProvider);
  }

  public static Downloader provideNewPipeDownloader(OkHttpDownloader okHttpDownloader) {
    return Preconditions.checkNotNullFromProvides(NetworkModule.INSTANCE.provideNewPipeDownloader(okHttpDownloader));
  }
}
