package com.halo.player.domain.usecase;

import com.halo.player.domain.repository.AudioRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata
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
public final class ScanLocalMediaUseCase_Factory implements Factory<ScanLocalMediaUseCase> {
  private final Provider<AudioRepository> audioRepositoryProvider;

  public ScanLocalMediaUseCase_Factory(Provider<AudioRepository> audioRepositoryProvider) {
    this.audioRepositoryProvider = audioRepositoryProvider;
  }

  @Override
  public ScanLocalMediaUseCase get() {
    return newInstance(audioRepositoryProvider.get());
  }

  public static ScanLocalMediaUseCase_Factory create(
      Provider<AudioRepository> audioRepositoryProvider) {
    return new ScanLocalMediaUseCase_Factory(audioRepositoryProvider);
  }

  public static ScanLocalMediaUseCase newInstance(AudioRepository audioRepository) {
    return new ScanLocalMediaUseCase(audioRepository);
  }
}
