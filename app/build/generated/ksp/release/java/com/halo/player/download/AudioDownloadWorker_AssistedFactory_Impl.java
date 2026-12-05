package com.halo.player.download;

import android.content.Context;
import androidx.work.WorkerParameters;
import dagger.internal.DaggerGenerated;
import dagger.internal.InstanceFactory;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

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
public final class AudioDownloadWorker_AssistedFactory_Impl implements AudioDownloadWorker_AssistedFactory {
  private final AudioDownloadWorker_Factory delegateFactory;

  AudioDownloadWorker_AssistedFactory_Impl(AudioDownloadWorker_Factory delegateFactory) {
    this.delegateFactory = delegateFactory;
  }

  @Override
  public AudioDownloadWorker create(Context p0, WorkerParameters p1) {
    return delegateFactory.get(p0, p1);
  }

  public static Provider<AudioDownloadWorker_AssistedFactory> create(
      AudioDownloadWorker_Factory delegateFactory) {
    return InstanceFactory.create(new AudioDownloadWorker_AssistedFactory_Impl(delegateFactory));
  }

  public static dagger.internal.Provider<AudioDownloadWorker_AssistedFactory> createFactoryProvider(
      AudioDownloadWorker_Factory delegateFactory) {
    return InstanceFactory.create(new AudioDownloadWorker_AssistedFactory_Impl(delegateFactory));
  }
}
