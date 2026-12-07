package com.halo.player.ui.share;

import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.domain.usecase.PlaylistUseCases;
import dagger.MembersInjector;
import dagger.internal.DaggerGenerated;
import dagger.internal.InjectedFieldSignature;
import dagger.internal.QualifierMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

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
public final class ShareReceiverActivity_MembersInjector implements MembersInjector<ShareReceiverActivity> {
  private final Provider<HaloPreferences> preferencesProvider;

  private final Provider<PlaylistUseCases> playlistUseCasesProvider;

  public ShareReceiverActivity_MembersInjector(Provider<HaloPreferences> preferencesProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider) {
    this.preferencesProvider = preferencesProvider;
    this.playlistUseCasesProvider = playlistUseCasesProvider;
  }

  public static MembersInjector<ShareReceiverActivity> create(
      Provider<HaloPreferences> preferencesProvider,
      Provider<PlaylistUseCases> playlistUseCasesProvider) {
    return new ShareReceiverActivity_MembersInjector(preferencesProvider, playlistUseCasesProvider);
  }

  @Override
  public void injectMembers(ShareReceiverActivity instance) {
    injectPreferences(instance, preferencesProvider.get());
    injectPlaylistUseCases(instance, playlistUseCasesProvider.get());
  }

  @InjectedFieldSignature("com.halo.player.ui.share.ShareReceiverActivity.preferences")
  public static void injectPreferences(ShareReceiverActivity instance,
      HaloPreferences preferences) {
    instance.preferences = preferences;
  }

  @InjectedFieldSignature("com.halo.player.ui.share.ShareReceiverActivity.playlistUseCases")
  public static void injectPlaylistUseCases(ShareReceiverActivity instance,
      PlaylistUseCases playlistUseCases) {
    instance.playlistUseCases = playlistUseCases;
  }
}
