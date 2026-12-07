package com.halo.player;

import android.app.Activity;
import android.app.Service;
import android.content.Context;
import android.view.View;
import androidx.fragment.app.Fragment;
import androidx.hilt.work.HiltWorkerFactory;
import androidx.hilt.work.WorkerAssistedFactory;
import androidx.hilt.work.WorkerFactoryModule_ProvideFactoryFactory;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import androidx.media3.common.AudioAttributes;
import androidx.media3.datasource.DataSource;
import androidx.work.ListenableWorker;
import androidx.work.WorkerParameters;
import coil.ImageLoader;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.halo.player.core.backup.BackupManager;
import com.halo.player.core.backup.RoomBackupStore;
import com.halo.player.core.backup.cloud.DriveSyncQueueManager;
import com.halo.player.core.backup.cloud.GoogleAuthManager;
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager;
import com.halo.player.core.database.AppDatabase;
import com.halo.player.core.database.dao.HistoryDao;
import com.halo.player.core.database.dao.PlaybackStateDao;
import com.halo.player.core.database.dao.PlaylistDao;
import com.halo.player.core.database.dao.TrackDao;
import com.halo.player.core.datastore.HaloPreferences;
import com.halo.player.data.repository.AudioRepositoryImpl;
import com.halo.player.data.repository.HistoryRepositoryImpl;
import com.halo.player.data.repository.PlaylistRepositoryImpl;
import com.halo.player.di.DatabaseModule_ProvideAppDatabaseFactory;
import com.halo.player.di.DatabaseModule_ProvideHistoryDaoFactory;
import com.halo.player.di.DatabaseModule_ProvidePlaybackStateDaoFactory;
import com.halo.player.di.DatabaseModule_ProvidePlaylistDaoFactory;
import com.halo.player.di.DatabaseModule_ProvideTrackDaoFactory;
import com.halo.player.di.NetworkModule_ProvideImageLoaderFactory;
import com.halo.player.di.NetworkModule_ProvideOkHttpClientFactory;
import com.halo.player.di.PlaybackModule_ProvideAudioAttributesFactory;
import com.halo.player.di.PlaybackModule_ProvideDataSourceFactoryFactory;
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase;
import com.halo.player.domain.usecase.PlayQueueUseCase;
import com.halo.player.domain.usecase.PlayTrackUseCase;
import com.halo.player.domain.usecase.PlaylistUseCases;
import com.halo.player.download.AudioDownloadExecutor;
import com.halo.player.download.AudioDownloadWorker;
import com.halo.player.download.AudioDownloadWorker_AssistedFactory;
import com.halo.player.download.DownloadNetworkMonitor;
import com.halo.player.download.DownloadNotificationHelper;
import com.halo.player.download.DownloadSessionTracker;
import com.halo.player.download.OfflineDownloadForegroundService;
import com.halo.player.download.OfflineDownloadForegroundService_MembersInjector;
import com.halo.player.download.OfflineDownloadManager;
import com.halo.player.integration.tiktok.TikTokAudioExtractor;
import com.halo.player.integration.youtube.ClipboardLinkState;
import com.halo.player.integration.youtube.OkHttpDownloader;
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider;
import com.halo.player.integration.youtube.YouTubeStreamExtractor;
import com.halo.player.overlay.AppVisibilityTracker;
import com.halo.player.overlay.PlayItFloatingBubbleService;
import com.halo.player.overlay.PlayItFloatingBubbleService_MembersInjector;
import com.halo.player.playback.controller.PlaybackConnectionManager;
import com.halo.player.playback.player.PlayerManager;
import com.halo.player.playback.queue.QueueManager;
import com.halo.player.playback.service.CoilBitmapLoader;
import com.halo.player.playback.service.HaloPlaybackService;
import com.halo.player.playback.service.HaloPlaybackService_MembersInjector;
import com.halo.player.share.ShareImportCoordinator;
import com.halo.player.share.ShareImportService;
import com.halo.player.share.ShareImportService_MembersInjector;
import com.halo.player.smart.timer.SleepTimerManager;
import com.halo.player.ui.home.HomeViewModel;
import com.halo.player.ui.home.HomeViewModel_HiltModules;
import com.halo.player.ui.home.HomeViewModel_HiltModules_BindsModule_Binds_LazyMapKey;
import com.halo.player.ui.home.HomeViewModel_HiltModules_KeyModule_Provide_LazyMapKey;
import com.halo.player.ui.library.LibraryViewModel;
import com.halo.player.ui.library.LibraryViewModel_HiltModules;
import com.halo.player.ui.library.LibraryViewModel_HiltModules_BindsModule_Binds_LazyMapKey;
import com.halo.player.ui.library.LibraryViewModel_HiltModules_KeyModule_Provide_LazyMapKey;
import com.halo.player.ui.player.PlaybackViewModel;
import com.halo.player.ui.player.PlaybackViewModel_HiltModules;
import com.halo.player.ui.player.PlaybackViewModel_HiltModules_BindsModule_Binds_LazyMapKey;
import com.halo.player.ui.player.PlaybackViewModel_HiltModules_KeyModule_Provide_LazyMapKey;
import com.halo.player.ui.playlist.PlaylistDetailViewModel;
import com.halo.player.ui.playlist.PlaylistDetailViewModel_HiltModules;
import com.halo.player.ui.playlist.PlaylistDetailViewModel_HiltModules_BindsModule_Binds_LazyMapKey;
import com.halo.player.ui.playlist.PlaylistDetailViewModel_HiltModules_KeyModule_Provide_LazyMapKey;
import com.halo.player.ui.search.SearchViewModel;
import com.halo.player.ui.search.SearchViewModel_HiltModules;
import com.halo.player.ui.search.SearchViewModel_HiltModules_BindsModule_Binds_LazyMapKey;
import com.halo.player.ui.search.SearchViewModel_HiltModules_KeyModule_Provide_LazyMapKey;
import com.halo.player.ui.settings.SettingsViewModel;
import com.halo.player.ui.settings.SettingsViewModel_HiltModules;
import com.halo.player.ui.settings.SettingsViewModel_HiltModules_BindsModule_Binds_LazyMapKey;
import com.halo.player.ui.settings.SettingsViewModel_HiltModules_KeyModule_Provide_LazyMapKey;
import com.halo.player.ui.share.ShareReceiverActivity;
import com.halo.player.ui.share.ShareReceiverActivity_MembersInjector;
import dagger.hilt.android.ActivityRetainedLifecycle;
import dagger.hilt.android.ViewModelLifecycle;
import dagger.hilt.android.internal.builders.ActivityComponentBuilder;
import dagger.hilt.android.internal.builders.ActivityRetainedComponentBuilder;
import dagger.hilt.android.internal.builders.FragmentComponentBuilder;
import dagger.hilt.android.internal.builders.ServiceComponentBuilder;
import dagger.hilt.android.internal.builders.ViewComponentBuilder;
import dagger.hilt.android.internal.builders.ViewModelComponentBuilder;
import dagger.hilt.android.internal.builders.ViewWithFragmentComponentBuilder;
import dagger.hilt.android.internal.lifecycle.DefaultViewModelFactories;
import dagger.hilt.android.internal.lifecycle.DefaultViewModelFactories_InternalFactoryFactory_Factory;
import dagger.hilt.android.internal.managers.ActivityRetainedComponentManager_LifecycleModule_ProvideActivityRetainedLifecycleFactory;
import dagger.hilt.android.internal.managers.SavedStateHandleHolder;
import dagger.hilt.android.internal.modules.ApplicationContextModule;
import dagger.hilt.android.internal.modules.ApplicationContextModule_ProvideContextFactory;
import dagger.internal.DaggerGenerated;
import dagger.internal.DoubleCheck;
import dagger.internal.LazyClassKeyMap;
import dagger.internal.Preconditions;
import dagger.internal.Provider;
import dagger.internal.SingleCheck;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;
import okhttp3.OkHttpClient;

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
public final class DaggerHaloApplication_HiltComponents_SingletonC {
  private DaggerHaloApplication_HiltComponents_SingletonC() {
  }

  public static Builder builder() {
    return new Builder();
  }

  public static final class Builder {
    private ApplicationContextModule applicationContextModule;

    private Builder() {
    }

    public Builder applicationContextModule(ApplicationContextModule applicationContextModule) {
      this.applicationContextModule = Preconditions.checkNotNull(applicationContextModule);
      return this;
    }

    public HaloApplication_HiltComponents.SingletonC build() {
      Preconditions.checkBuilderRequirement(applicationContextModule, ApplicationContextModule.class);
      return new SingletonCImpl(applicationContextModule);
    }
  }

  private static final class ActivityRetainedCBuilder implements HaloApplication_HiltComponents.ActivityRetainedC.Builder {
    private final SingletonCImpl singletonCImpl;

    private SavedStateHandleHolder savedStateHandleHolder;

    private ActivityRetainedCBuilder(SingletonCImpl singletonCImpl) {
      this.singletonCImpl = singletonCImpl;
    }

    @Override
    public ActivityRetainedCBuilder savedStateHandleHolder(
        SavedStateHandleHolder savedStateHandleHolder) {
      this.savedStateHandleHolder = Preconditions.checkNotNull(savedStateHandleHolder);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.ActivityRetainedC build() {
      Preconditions.checkBuilderRequirement(savedStateHandleHolder, SavedStateHandleHolder.class);
      return new ActivityRetainedCImpl(singletonCImpl, savedStateHandleHolder);
    }
  }

  private static final class ActivityCBuilder implements HaloApplication_HiltComponents.ActivityC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private Activity activity;

    private ActivityCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
    }

    @Override
    public ActivityCBuilder activity(Activity activity) {
      this.activity = Preconditions.checkNotNull(activity);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.ActivityC build() {
      Preconditions.checkBuilderRequirement(activity, Activity.class);
      return new ActivityCImpl(singletonCImpl, activityRetainedCImpl, activity);
    }
  }

  private static final class FragmentCBuilder implements HaloApplication_HiltComponents.FragmentC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private Fragment fragment;

    private FragmentCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
    }

    @Override
    public FragmentCBuilder fragment(Fragment fragment) {
      this.fragment = Preconditions.checkNotNull(fragment);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.FragmentC build() {
      Preconditions.checkBuilderRequirement(fragment, Fragment.class);
      return new FragmentCImpl(singletonCImpl, activityRetainedCImpl, activityCImpl, fragment);
    }
  }

  private static final class ViewWithFragmentCBuilder implements HaloApplication_HiltComponents.ViewWithFragmentC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final FragmentCImpl fragmentCImpl;

    private View view;

    private ViewWithFragmentCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl,
        FragmentCImpl fragmentCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
      this.fragmentCImpl = fragmentCImpl;
    }

    @Override
    public ViewWithFragmentCBuilder view(View view) {
      this.view = Preconditions.checkNotNull(view);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.ViewWithFragmentC build() {
      Preconditions.checkBuilderRequirement(view, View.class);
      return new ViewWithFragmentCImpl(singletonCImpl, activityRetainedCImpl, activityCImpl, fragmentCImpl, view);
    }
  }

  private static final class ViewCBuilder implements HaloApplication_HiltComponents.ViewC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private View view;

    private ViewCBuilder(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
        ActivityCImpl activityCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
    }

    @Override
    public ViewCBuilder view(View view) {
      this.view = Preconditions.checkNotNull(view);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.ViewC build() {
      Preconditions.checkBuilderRequirement(view, View.class);
      return new ViewCImpl(singletonCImpl, activityRetainedCImpl, activityCImpl, view);
    }
  }

  private static final class ViewModelCBuilder implements HaloApplication_HiltComponents.ViewModelC.Builder {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private SavedStateHandle savedStateHandle;

    private ViewModelLifecycle viewModelLifecycle;

    private ViewModelCBuilder(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
    }

    @Override
    public ViewModelCBuilder savedStateHandle(SavedStateHandle handle) {
      this.savedStateHandle = Preconditions.checkNotNull(handle);
      return this;
    }

    @Override
    public ViewModelCBuilder viewModelLifecycle(ViewModelLifecycle viewModelLifecycle) {
      this.viewModelLifecycle = Preconditions.checkNotNull(viewModelLifecycle);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.ViewModelC build() {
      Preconditions.checkBuilderRequirement(savedStateHandle, SavedStateHandle.class);
      Preconditions.checkBuilderRequirement(viewModelLifecycle, ViewModelLifecycle.class);
      return new ViewModelCImpl(singletonCImpl, activityRetainedCImpl, savedStateHandle, viewModelLifecycle);
    }
  }

  private static final class ServiceCBuilder implements HaloApplication_HiltComponents.ServiceC.Builder {
    private final SingletonCImpl singletonCImpl;

    private Service service;

    private ServiceCBuilder(SingletonCImpl singletonCImpl) {
      this.singletonCImpl = singletonCImpl;
    }

    @Override
    public ServiceCBuilder service(Service service) {
      this.service = Preconditions.checkNotNull(service);
      return this;
    }

    @Override
    public HaloApplication_HiltComponents.ServiceC build() {
      Preconditions.checkBuilderRequirement(service, Service.class);
      return new ServiceCImpl(singletonCImpl, service);
    }
  }

  private static final class ViewWithFragmentCImpl extends HaloApplication_HiltComponents.ViewWithFragmentC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final FragmentCImpl fragmentCImpl;

    private final ViewWithFragmentCImpl viewWithFragmentCImpl = this;

    private ViewWithFragmentCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl,
        FragmentCImpl fragmentCImpl, View viewParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;
      this.fragmentCImpl = fragmentCImpl;


    }
  }

  private static final class FragmentCImpl extends HaloApplication_HiltComponents.FragmentC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final FragmentCImpl fragmentCImpl = this;

    private FragmentCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, ActivityCImpl activityCImpl,
        Fragment fragmentParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;


    }

    @Override
    public DefaultViewModelFactories.InternalFactoryFactory getHiltInternalFactoryFactory() {
      return activityCImpl.getHiltInternalFactoryFactory();
    }

    @Override
    public ViewWithFragmentComponentBuilder viewWithFragmentComponentBuilder() {
      return new ViewWithFragmentCBuilder(singletonCImpl, activityRetainedCImpl, activityCImpl, fragmentCImpl);
    }
  }

  private static final class ViewCImpl extends HaloApplication_HiltComponents.ViewC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl;

    private final ViewCImpl viewCImpl = this;

    private ViewCImpl(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
        ActivityCImpl activityCImpl, View viewParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.activityCImpl = activityCImpl;


    }
  }

  private static final class ActivityCImpl extends HaloApplication_HiltComponents.ActivityC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ActivityCImpl activityCImpl = this;

    private ActivityCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, Activity activityParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;


    }

    private PlaylistUseCases playlistUseCases() {
      return new PlaylistUseCases(singletonCImpl.playlistRepositoryImplProvider.get());
    }

    private ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase() {
      return new ImportYouTubePlaylistUseCase(singletonCImpl.youTubeStreamExtractorProvider.get(), playlistUseCases());
    }

    @Override
    public void injectMainActivity(MainActivity mainActivity) {
      injectMainActivity2(mainActivity);
    }

    @Override
    public void injectShareReceiverActivity(ShareReceiverActivity shareReceiverActivity) {
      injectShareReceiverActivity2(shareReceiverActivity);
    }

    @Override
    public DefaultViewModelFactories.InternalFactoryFactory getHiltInternalFactoryFactory() {
      return DefaultViewModelFactories_InternalFactoryFactory_Factory.newInstance(getViewModelKeys(), new ViewModelCBuilder(singletonCImpl, activityRetainedCImpl));
    }

    @Override
    public Map<Class<?>, Boolean> getViewModelKeys() {
      return LazyClassKeyMap.<Boolean>of(ImmutableMap.<String, Boolean>builderWithExpectedSize(6).put(HomeViewModel_HiltModules_KeyModule_Provide_LazyMapKey.lazyClassKeyName, HomeViewModel_HiltModules.KeyModule.provide()).put(LibraryViewModel_HiltModules_KeyModule_Provide_LazyMapKey.lazyClassKeyName, LibraryViewModel_HiltModules.KeyModule.provide()).put(PlaybackViewModel_HiltModules_KeyModule_Provide_LazyMapKey.lazyClassKeyName, PlaybackViewModel_HiltModules.KeyModule.provide()).put(PlaylistDetailViewModel_HiltModules_KeyModule_Provide_LazyMapKey.lazyClassKeyName, PlaylistDetailViewModel_HiltModules.KeyModule.provide()).put(SearchViewModel_HiltModules_KeyModule_Provide_LazyMapKey.lazyClassKeyName, SearchViewModel_HiltModules.KeyModule.provide()).put(SettingsViewModel_HiltModules_KeyModule_Provide_LazyMapKey.lazyClassKeyName, SettingsViewModel_HiltModules.KeyModule.provide()).build());
    }

    @Override
    public ViewModelComponentBuilder getViewModelComponentBuilder() {
      return new ViewModelCBuilder(singletonCImpl, activityRetainedCImpl);
    }

    @Override
    public FragmentComponentBuilder fragmentComponentBuilder() {
      return new FragmentCBuilder(singletonCImpl, activityRetainedCImpl, activityCImpl);
    }

    @Override
    public ViewComponentBuilder viewComponentBuilder() {
      return new ViewCBuilder(singletonCImpl, activityRetainedCImpl, activityCImpl);
    }

    private MainActivity injectMainActivity2(MainActivity instance) {
      MainActivity_MembersInjector.injectYouTubeStreamExtractor(instance, singletonCImpl.youTubeStreamExtractorProvider.get());
      MainActivity_MembersInjector.injectImportYouTubePlaylistUseCase(instance, importYouTubePlaylistUseCase());
      MainActivity_MembersInjector.injectTikTokAudioExtractor(instance, singletonCImpl.tikTokAudioExtractorProvider.get());
      MainActivity_MembersInjector.injectPreferences(instance, singletonCImpl.haloPreferencesProvider.get());
      MainActivity_MembersInjector.injectGoogleAuthManager(instance, singletonCImpl.googleAuthManagerProvider.get());
      MainActivity_MembersInjector.injectDriveSyncQueueManager(instance, singletonCImpl.driveSyncQueueManagerProvider.get());
      return instance;
    }

    private ShareReceiverActivity injectShareReceiverActivity2(ShareReceiverActivity instance2) {
      ShareReceiverActivity_MembersInjector.injectPreferences(instance2, singletonCImpl.haloPreferencesProvider.get());
      ShareReceiverActivity_MembersInjector.injectPlaylistUseCases(instance2, playlistUseCases());
      return instance2;
    }
  }

  private static final class ViewModelCImpl extends HaloApplication_HiltComponents.ViewModelC {
    private final SavedStateHandle savedStateHandle;

    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl;

    private final ViewModelCImpl viewModelCImpl = this;

    private Provider<HomeViewModel> homeViewModelProvider;

    private Provider<LibraryViewModel> libraryViewModelProvider;

    private Provider<PlaybackViewModel> playbackViewModelProvider;

    private Provider<PlaylistDetailViewModel> playlistDetailViewModelProvider;

    private Provider<SearchViewModel> searchViewModelProvider;

    private Provider<SettingsViewModel> settingsViewModelProvider;

    private ViewModelCImpl(SingletonCImpl singletonCImpl,
        ActivityRetainedCImpl activityRetainedCImpl, SavedStateHandle savedStateHandleParam,
        ViewModelLifecycle viewModelLifecycleParam) {
      this.singletonCImpl = singletonCImpl;
      this.activityRetainedCImpl = activityRetainedCImpl;
      this.savedStateHandle = savedStateHandleParam;
      initialize(savedStateHandleParam, viewModelLifecycleParam);

    }

    private PlaylistUseCases playlistUseCases() {
      return new PlaylistUseCases(singletonCImpl.playlistRepositoryImplProvider.get());
    }

    private ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase() {
      return new ImportYouTubePlaylistUseCase(singletonCImpl.youTubeStreamExtractorProvider.get(), playlistUseCases());
    }

    private PlayTrackUseCase playTrackUseCase() {
      return new PlayTrackUseCase(singletonCImpl.playbackConnectionManagerProvider.get(), singletonCImpl.historyRepositoryImplProvider.get(), singletonCImpl.audioRepositoryImplProvider.get());
    }

    private PlayQueueUseCase playQueueUseCase() {
      return new PlayQueueUseCase(singletonCImpl.playbackConnectionManagerProvider.get(), singletonCImpl.historyRepositoryImplProvider.get(), singletonCImpl.audioRepositoryImplProvider.get());
    }

    @SuppressWarnings("unchecked")
    private void initialize(final SavedStateHandle savedStateHandleParam,
        final ViewModelLifecycle viewModelLifecycleParam) {
      this.homeViewModelProvider = new SwitchingProvider<>(singletonCImpl, activityRetainedCImpl, viewModelCImpl, 0);
      this.libraryViewModelProvider = new SwitchingProvider<>(singletonCImpl, activityRetainedCImpl, viewModelCImpl, 1);
      this.playbackViewModelProvider = new SwitchingProvider<>(singletonCImpl, activityRetainedCImpl, viewModelCImpl, 2);
      this.playlistDetailViewModelProvider = new SwitchingProvider<>(singletonCImpl, activityRetainedCImpl, viewModelCImpl, 3);
      this.searchViewModelProvider = new SwitchingProvider<>(singletonCImpl, activityRetainedCImpl, viewModelCImpl, 4);
      this.settingsViewModelProvider = new SwitchingProvider<>(singletonCImpl, activityRetainedCImpl, viewModelCImpl, 5);
    }

    @Override
    public Map<Class<?>, javax.inject.Provider<ViewModel>> getHiltViewModelMap() {
      return LazyClassKeyMap.<javax.inject.Provider<ViewModel>>of(ImmutableMap.<String, javax.inject.Provider<ViewModel>>builderWithExpectedSize(6).put(HomeViewModel_HiltModules_BindsModule_Binds_LazyMapKey.lazyClassKeyName, ((Provider) homeViewModelProvider)).put(LibraryViewModel_HiltModules_BindsModule_Binds_LazyMapKey.lazyClassKeyName, ((Provider) libraryViewModelProvider)).put(PlaybackViewModel_HiltModules_BindsModule_Binds_LazyMapKey.lazyClassKeyName, ((Provider) playbackViewModelProvider)).put(PlaylistDetailViewModel_HiltModules_BindsModule_Binds_LazyMapKey.lazyClassKeyName, ((Provider) playlistDetailViewModelProvider)).put(SearchViewModel_HiltModules_BindsModule_Binds_LazyMapKey.lazyClassKeyName, ((Provider) searchViewModelProvider)).put(SettingsViewModel_HiltModules_BindsModule_Binds_LazyMapKey.lazyClassKeyName, ((Provider) settingsViewModelProvider)).build());
    }

    @Override
    public Map<Class<?>, Object> getHiltViewModelAssistedMap() {
      return ImmutableMap.<Class<?>, Object>of();
    }

    private static final class SwitchingProvider<T> implements Provider<T> {
      private final SingletonCImpl singletonCImpl;

      private final ActivityRetainedCImpl activityRetainedCImpl;

      private final ViewModelCImpl viewModelCImpl;

      private final int id;

      SwitchingProvider(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
          ViewModelCImpl viewModelCImpl, int id) {
        this.singletonCImpl = singletonCImpl;
        this.activityRetainedCImpl = activityRetainedCImpl;
        this.viewModelCImpl = viewModelCImpl;
        this.id = id;
      }

      @SuppressWarnings("unchecked")
      @Override
      public T get() {
        switch (id) {
          case 0: // com.halo.player.ui.home.HomeViewModel 
          return (T) new HomeViewModel(singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.historyRepositoryImplProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.tikTokAudioExtractorProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get(), viewModelCImpl.importYouTubePlaylistUseCase(), singletonCImpl.haloPreferencesProvider.get(), singletonCImpl.clipboardLinkStateProvider.get());

          case 1: // com.halo.player.ui.library.LibraryViewModel 
          return (T) new LibraryViewModel(singletonCImpl.audioRepositoryImplProvider.get(), viewModelCImpl.playlistUseCases(), singletonCImpl.historyRepositoryImplProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get(), singletonCImpl.googleAuthManagerProvider.get(), singletonCImpl.driveSyncQueueManagerProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          case 2: // com.halo.player.ui.player.PlaybackViewModel 
          return (T) new PlaybackViewModel(singletonCImpl.playbackConnectionManagerProvider.get(), singletonCImpl.sleepTimerManagerProvider.get(), viewModelCImpl.playTrackUseCase(), viewModelCImpl.playQueueUseCase(), singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get(), singletonCImpl.haloPreferencesProvider.get(), singletonCImpl.youTubeAuthHeaderProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get());

          case 3: // com.halo.player.ui.playlist.PlaylistDetailViewModel 
          return (T) new PlaylistDetailViewModel(viewModelCImpl.savedStateHandle, viewModelCImpl.playlistUseCases(), singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get());

          case 4: // com.halo.player.ui.search.SearchViewModel 
          return (T) new SearchViewModel(singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.tikTokAudioExtractorProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get(), viewModelCImpl.importYouTubePlaylistUseCase());

          case 5: // com.halo.player.ui.settings.SettingsViewModel 
          return (T) new SettingsViewModel(singletonCImpl.haloPreferencesProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get(), singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.playlistRepositoryImplProvider.get(), singletonCImpl.playbackConnectionManagerProvider.get(), singletonCImpl.backupManagerProvider.get(), singletonCImpl.googleAuthManagerProvider.get(), singletonCImpl.googleDriveSyncManagerProvider.get(), singletonCImpl.driveSyncQueueManagerProvider.get(), singletonCImpl.youTubeAuthHeaderProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.appVisibilityTrackerProvider.get());

          default: throw new AssertionError(id);
        }
      }
    }
  }

  private static final class ActivityRetainedCImpl extends HaloApplication_HiltComponents.ActivityRetainedC {
    private final SingletonCImpl singletonCImpl;

    private final ActivityRetainedCImpl activityRetainedCImpl = this;

    private Provider<ActivityRetainedLifecycle> provideActivityRetainedLifecycleProvider;

    private ActivityRetainedCImpl(SingletonCImpl singletonCImpl,
        SavedStateHandleHolder savedStateHandleHolderParam) {
      this.singletonCImpl = singletonCImpl;

      initialize(savedStateHandleHolderParam);

    }

    @SuppressWarnings("unchecked")
    private void initialize(final SavedStateHandleHolder savedStateHandleHolderParam) {
      this.provideActivityRetainedLifecycleProvider = DoubleCheck.provider(new SwitchingProvider<ActivityRetainedLifecycle>(singletonCImpl, activityRetainedCImpl, 0));
    }

    @Override
    public ActivityComponentBuilder activityComponentBuilder() {
      return new ActivityCBuilder(singletonCImpl, activityRetainedCImpl);
    }

    @Override
    public ActivityRetainedLifecycle getActivityRetainedLifecycle() {
      return provideActivityRetainedLifecycleProvider.get();
    }

    private static final class SwitchingProvider<T> implements Provider<T> {
      private final SingletonCImpl singletonCImpl;

      private final ActivityRetainedCImpl activityRetainedCImpl;

      private final int id;

      SwitchingProvider(SingletonCImpl singletonCImpl, ActivityRetainedCImpl activityRetainedCImpl,
          int id) {
        this.singletonCImpl = singletonCImpl;
        this.activityRetainedCImpl = activityRetainedCImpl;
        this.id = id;
      }

      @SuppressWarnings("unchecked")
      @Override
      public T get() {
        switch (id) {
          case 0: // dagger.hilt.android.ActivityRetainedLifecycle 
          return (T) ActivityRetainedComponentManager_LifecycleModule_ProvideActivityRetainedLifecycleFactory.provideActivityRetainedLifecycle();

          default: throw new AssertionError(id);
        }
      }
    }
  }

  private static final class ServiceCImpl extends HaloApplication_HiltComponents.ServiceC {
    private final SingletonCImpl singletonCImpl;

    private final ServiceCImpl serviceCImpl = this;

    private Provider<PlayerManager> playerManagerProvider;

    private ServiceCImpl(SingletonCImpl singletonCImpl, Service serviceParam) {
      this.singletonCImpl = singletonCImpl;

      initialize(serviceParam);

    }

    @SuppressWarnings("unchecked")
    private void initialize(final Service serviceParam) {
      this.playerManagerProvider = DoubleCheck.provider(new SwitchingProvider<PlayerManager>(singletonCImpl, serviceCImpl, 0));
    }

    @Override
    public void injectOfflineDownloadForegroundService(
        OfflineDownloadForegroundService offlineDownloadForegroundService) {
      injectOfflineDownloadForegroundService2(offlineDownloadForegroundService);
    }

    @Override
    public void injectPlayItFloatingBubbleService(
        PlayItFloatingBubbleService playItFloatingBubbleService) {
      injectPlayItFloatingBubbleService2(playItFloatingBubbleService);
    }

    @Override
    public void injectHaloPlaybackService(HaloPlaybackService haloPlaybackService) {
      injectHaloPlaybackService2(haloPlaybackService);
    }

    @Override
    public void injectShareImportService(ShareImportService shareImportService) {
      injectShareImportService2(shareImportService);
    }

    private OfflineDownloadForegroundService injectOfflineDownloadForegroundService2(
        OfflineDownloadForegroundService instance) {
      OfflineDownloadForegroundService_MembersInjector.injectOfflineDownloadManager(instance, singletonCImpl.offlineDownloadManagerProvider.get());
      OfflineDownloadForegroundService_MembersInjector.injectNotificationHelper(instance, singletonCImpl.downloadNotificationHelperProvider.get());
      return instance;
    }

    private PlayItFloatingBubbleService injectPlayItFloatingBubbleService2(
        PlayItFloatingBubbleService instance2) {
      PlayItFloatingBubbleService_MembersInjector.injectPlaybackRepository(instance2, singletonCImpl.playbackConnectionManagerProvider.get());
      PlayItFloatingBubbleService_MembersInjector.injectPreferences(instance2, singletonCImpl.haloPreferencesProvider.get());
      PlayItFloatingBubbleService_MembersInjector.injectImageLoader(instance2, singletonCImpl.provideImageLoaderProvider.get());
      PlayItFloatingBubbleService_MembersInjector.injectAppVisibilityTracker(instance2, singletonCImpl.appVisibilityTrackerProvider.get());
      return instance2;
    }

    private HaloPlaybackService injectHaloPlaybackService2(HaloPlaybackService instance3) {
      HaloPlaybackService_MembersInjector.injectPlayerManager(instance3, playerManagerProvider.get());
      HaloPlaybackService_MembersInjector.injectAudioRepository(instance3, singletonCImpl.audioRepositoryImplProvider.get());
      HaloPlaybackService_MembersInjector.injectCoilBitmapLoader(instance3, singletonCImpl.coilBitmapLoaderProvider.get());
      HaloPlaybackService_MembersInjector.injectPreferences(instance3, singletonCImpl.haloPreferencesProvider.get());
      return instance3;
    }

    private ShareImportService injectShareImportService2(ShareImportService instance4) {
      ShareImportService_MembersInjector.injectShareImportCoordinator(instance4, singletonCImpl.shareImportCoordinatorProvider.get());
      ShareImportService_MembersInjector.injectOfflineDownloadManager(instance4, singletonCImpl.offlineDownloadManagerProvider.get());
      ShareImportService_MembersInjector.injectAudioRepository(instance4, singletonCImpl.audioRepositoryImplProvider.get());
      ShareImportService_MembersInjector.injectPlaybackRepository(instance4, singletonCImpl.playbackConnectionManagerProvider.get());
      return instance4;
    }

    private static final class SwitchingProvider<T> implements Provider<T> {
      private final SingletonCImpl singletonCImpl;

      private final ServiceCImpl serviceCImpl;

      private final int id;

      SwitchingProvider(SingletonCImpl singletonCImpl, ServiceCImpl serviceCImpl, int id) {
        this.singletonCImpl = singletonCImpl;
        this.serviceCImpl = serviceCImpl;
        this.id = id;
      }

      @SuppressWarnings("unchecked")
      @Override
      public T get() {
        switch (id) {
          case 0: // com.halo.player.playback.player.PlayerManager 
          return (T) new PlayerManager(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.queueManagerProvider.get(), singletonCImpl.provideDataSourceFactoryProvider.get(), singletonCImpl.provideAudioAttributesProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.tikTokAudioExtractorProvider.get(), singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.playbackStateDao(), singletonCImpl.haloPreferencesProvider.get());

          default: throw new AssertionError(id);
        }
      }
    }
  }

  private static final class SingletonCImpl extends HaloApplication_HiltComponents.SingletonC {
    private final ApplicationContextModule applicationContextModule;

    private final SingletonCImpl singletonCImpl = this;

    private Provider<HaloPreferences> haloPreferencesProvider;

    private Provider<YouTubeAuthHeaderProvider> youTubeAuthHeaderProvider;

    private Provider<OkHttpClient> provideOkHttpClientProvider;

    private Provider<OkHttpDownloader> okHttpDownloaderProvider;

    private Provider<ImageLoader> provideImageLoaderProvider;

    private Provider<YouTubeStreamExtractor> youTubeStreamExtractorProvider;

    private Provider<TikTokAudioExtractor> tikTokAudioExtractorProvider;

    private Provider<AppDatabase> provideAppDatabaseProvider;

    private Provider<AudioDownloadExecutor> audioDownloadExecutorProvider;

    private Provider<DownloadSessionTracker> downloadSessionTrackerProvider;

    private Provider<DownloadNotificationHelper> downloadNotificationHelperProvider;

    private Provider<DownloadNetworkMonitor> downloadNetworkMonitorProvider;

    private Provider<AudioDownloadWorker_AssistedFactory> audioDownloadWorker_AssistedFactoryProvider;

    private Provider<AudioRepositoryImpl> audioRepositoryImplProvider;

    private Provider<OfflineDownloadManager> offlineDownloadManagerProvider;

    private Provider<AppVisibilityTracker> appVisibilityTrackerProvider;

    private Provider<PlaylistRepositoryImpl> playlistRepositoryImplProvider;

    private Provider<GoogleAuthManager> googleAuthManagerProvider;

    private Provider<GoogleDriveSyncManager> googleDriveSyncManagerProvider;

    private Provider<DriveSyncQueueManager> driveSyncQueueManagerProvider;

    private Provider<HistoryRepositoryImpl> historyRepositoryImplProvider;

    private Provider<ClipboardLinkState> clipboardLinkStateProvider;

    private Provider<QueueManager> queueManagerProvider;

    private Provider<PlaybackConnectionManager> playbackConnectionManagerProvider;

    private Provider<SleepTimerManager> sleepTimerManagerProvider;

    private Provider<RoomBackupStore> roomBackupStoreProvider;

    private Provider<BackupManager> backupManagerProvider;

    private Provider<DataSource.Factory> provideDataSourceFactoryProvider;

    private Provider<AudioAttributes> provideAudioAttributesProvider;

    private Provider<CoilBitmapLoader> coilBitmapLoaderProvider;

    private Provider<ShareImportCoordinator> shareImportCoordinatorProvider;

    private SingletonCImpl(ApplicationContextModule applicationContextModuleParam) {
      this.applicationContextModule = applicationContextModuleParam;
      initialize(applicationContextModuleParam);
      initialize2(applicationContextModuleParam);

    }

    private TrackDao trackDao() {
      return DatabaseModule_ProvideTrackDaoFactory.provideTrackDao(provideAppDatabaseProvider.get());
    }

    private Map<String, javax.inject.Provider<WorkerAssistedFactory<? extends ListenableWorker>>> mapOfStringAndProviderOfWorkerAssistedFactoryOf(
        ) {
      return ImmutableMap.<String, javax.inject.Provider<WorkerAssistedFactory<? extends ListenableWorker>>>of("com.halo.player.download.AudioDownloadWorker", ((Provider) audioDownloadWorker_AssistedFactoryProvider));
    }

    private HiltWorkerFactory hiltWorkerFactory() {
      return WorkerFactoryModule_ProvideFactoryFactory.provideFactory(mapOfStringAndProviderOfWorkerAssistedFactoryOf());
    }

    private PlaylistDao playlistDao() {
      return DatabaseModule_ProvidePlaylistDaoFactory.providePlaylistDao(provideAppDatabaseProvider.get());
    }

    private HistoryDao historyDao() {
      return DatabaseModule_ProvideHistoryDaoFactory.provideHistoryDao(provideAppDatabaseProvider.get());
    }

    private PlaybackStateDao playbackStateDao() {
      return DatabaseModule_ProvidePlaybackStateDaoFactory.providePlaybackStateDao(provideAppDatabaseProvider.get());
    }

    private PlaylistUseCases playlistUseCases() {
      return new PlaylistUseCases(playlistRepositoryImplProvider.get());
    }

    private ImportYouTubePlaylistUseCase importYouTubePlaylistUseCase() {
      return new ImportYouTubePlaylistUseCase(youTubeStreamExtractorProvider.get(), playlistUseCases());
    }

    @SuppressWarnings("unchecked")
    private void initialize(final ApplicationContextModule applicationContextModuleParam) {
      this.haloPreferencesProvider = DoubleCheck.provider(new SwitchingProvider<HaloPreferences>(singletonCImpl, 3));
      this.youTubeAuthHeaderProvider = DoubleCheck.provider(new SwitchingProvider<YouTubeAuthHeaderProvider>(singletonCImpl, 2));
      this.provideOkHttpClientProvider = DoubleCheck.provider(new SwitchingProvider<OkHttpClient>(singletonCImpl, 1));
      this.okHttpDownloaderProvider = DoubleCheck.provider(new SwitchingProvider<OkHttpDownloader>(singletonCImpl, 0));
      this.provideImageLoaderProvider = DoubleCheck.provider(new SwitchingProvider<ImageLoader>(singletonCImpl, 4));
      this.youTubeStreamExtractorProvider = DoubleCheck.provider(new SwitchingProvider<YouTubeStreamExtractor>(singletonCImpl, 7));
      this.tikTokAudioExtractorProvider = DoubleCheck.provider(new SwitchingProvider<TikTokAudioExtractor>(singletonCImpl, 8));
      this.provideAppDatabaseProvider = DoubleCheck.provider(new SwitchingProvider<AppDatabase>(singletonCImpl, 9));
      this.audioDownloadExecutorProvider = DoubleCheck.provider(new SwitchingProvider<AudioDownloadExecutor>(singletonCImpl, 6));
      this.downloadSessionTrackerProvider = DoubleCheck.provider(new SwitchingProvider<DownloadSessionTracker>(singletonCImpl, 10));
      this.downloadNotificationHelperProvider = DoubleCheck.provider(new SwitchingProvider<DownloadNotificationHelper>(singletonCImpl, 11));
      this.downloadNetworkMonitorProvider = DoubleCheck.provider(new SwitchingProvider<DownloadNetworkMonitor>(singletonCImpl, 12));
      this.audioDownloadWorker_AssistedFactoryProvider = SingleCheck.provider(new SwitchingProvider<AudioDownloadWorker_AssistedFactory>(singletonCImpl, 5));
      this.audioRepositoryImplProvider = DoubleCheck.provider(new SwitchingProvider<AudioRepositoryImpl>(singletonCImpl, 14));
      this.offlineDownloadManagerProvider = DoubleCheck.provider(new SwitchingProvider<OfflineDownloadManager>(singletonCImpl, 13));
      this.appVisibilityTrackerProvider = DoubleCheck.provider(new SwitchingProvider<AppVisibilityTracker>(singletonCImpl, 15));
      this.playlistRepositoryImplProvider = DoubleCheck.provider(new SwitchingProvider<PlaylistRepositoryImpl>(singletonCImpl, 16));
      this.googleAuthManagerProvider = DoubleCheck.provider(new SwitchingProvider<GoogleAuthManager>(singletonCImpl, 17));
      this.googleDriveSyncManagerProvider = DoubleCheck.provider(new SwitchingProvider<GoogleDriveSyncManager>(singletonCImpl, 19));
      this.driveSyncQueueManagerProvider = DoubleCheck.provider(new SwitchingProvider<DriveSyncQueueManager>(singletonCImpl, 18));
      this.historyRepositoryImplProvider = DoubleCheck.provider(new SwitchingProvider<HistoryRepositoryImpl>(singletonCImpl, 20));
      this.clipboardLinkStateProvider = DoubleCheck.provider(new SwitchingProvider<ClipboardLinkState>(singletonCImpl, 21));
      this.queueManagerProvider = DoubleCheck.provider(new SwitchingProvider<QueueManager>(singletonCImpl, 23));
      this.playbackConnectionManagerProvider = DoubleCheck.provider(new SwitchingProvider<PlaybackConnectionManager>(singletonCImpl, 22));
      this.sleepTimerManagerProvider = DoubleCheck.provider(new SwitchingProvider<SleepTimerManager>(singletonCImpl, 24));
    }

    @SuppressWarnings("unchecked")
    private void initialize2(final ApplicationContextModule applicationContextModuleParam) {
      this.roomBackupStoreProvider = DoubleCheck.provider(new SwitchingProvider<RoomBackupStore>(singletonCImpl, 26));
      this.backupManagerProvider = DoubleCheck.provider(new SwitchingProvider<BackupManager>(singletonCImpl, 25));
      this.provideDataSourceFactoryProvider = DoubleCheck.provider(new SwitchingProvider<DataSource.Factory>(singletonCImpl, 27));
      this.provideAudioAttributesProvider = DoubleCheck.provider(new SwitchingProvider<AudioAttributes>(singletonCImpl, 28));
      this.coilBitmapLoaderProvider = DoubleCheck.provider(new SwitchingProvider<CoilBitmapLoader>(singletonCImpl, 29));
      this.shareImportCoordinatorProvider = DoubleCheck.provider(new SwitchingProvider<ShareImportCoordinator>(singletonCImpl, 30));
    }

    @Override
    public void injectHaloApplication(HaloApplication haloApplication) {
      injectHaloApplication2(haloApplication);
    }

    @Override
    public Set<Boolean> getDisableFragmentGetContextFix() {
      return ImmutableSet.<Boolean>of();
    }

    @Override
    public ActivityRetainedComponentBuilder retainedComponentBuilder() {
      return new ActivityRetainedCBuilder(singletonCImpl);
    }

    @Override
    public ServiceComponentBuilder serviceComponentBuilder() {
      return new ServiceCBuilder(singletonCImpl);
    }

    private HaloApplication injectHaloApplication2(HaloApplication instance) {
      HaloApplication_MembersInjector.injectOkHttpDownloader(instance, okHttpDownloaderProvider.get());
      HaloApplication_MembersInjector.injectImageLoader(instance, provideImageLoaderProvider.get());
      HaloApplication_MembersInjector.injectWorkerFactory(instance, hiltWorkerFactory());
      HaloApplication_MembersInjector.injectOfflineDownloadManager(instance, offlineDownloadManagerProvider.get());
      HaloApplication_MembersInjector.injectAppVisibilityTracker(instance, appVisibilityTrackerProvider.get());
      return instance;
    }

    private static final class SwitchingProvider<T> implements Provider<T> {
      private final SingletonCImpl singletonCImpl;

      private final int id;

      SwitchingProvider(SingletonCImpl singletonCImpl, int id) {
        this.singletonCImpl = singletonCImpl;
        this.id = id;
      }

      @SuppressWarnings("unchecked")
      @Override
      public T get() {
        switch (id) {
          case 0: // com.halo.player.integration.youtube.OkHttpDownloader 
          return (T) new OkHttpDownloader(singletonCImpl.provideOkHttpClientProvider.get(), singletonCImpl.youTubeAuthHeaderProvider.get());

          case 1: // okhttp3.OkHttpClient 
          return (T) NetworkModule_ProvideOkHttpClientFactory.provideOkHttpClient(singletonCImpl.youTubeAuthHeaderProvider.get());

          case 2: // com.halo.player.integration.youtube.YouTubeAuthHeaderProvider 
          return (T) new YouTubeAuthHeaderProvider(singletonCImpl.haloPreferencesProvider.get());

          case 3: // com.halo.player.core.datastore.HaloPreferences 
          return (T) new HaloPreferences(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 4: // coil.ImageLoader 
          return (T) NetworkModule_ProvideImageLoaderFactory.provideImageLoader(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.provideOkHttpClientProvider.get());

          case 5: // com.halo.player.download.AudioDownloadWorker_AssistedFactory 
          return (T) new AudioDownloadWorker_AssistedFactory() {
            @Override
            public AudioDownloadWorker create(Context appContext, WorkerParameters workerParams) {
              return new AudioDownloadWorker(appContext, workerParams, singletonCImpl.audioDownloadExecutorProvider.get(), singletonCImpl.trackDao(), singletonCImpl.haloPreferencesProvider.get(), singletonCImpl.downloadSessionTrackerProvider.get(), singletonCImpl.downloadNotificationHelperProvider.get(), singletonCImpl.downloadNetworkMonitorProvider.get());
            }
          };

          case 6: // com.halo.player.download.AudioDownloadExecutor 
          return (T) new AudioDownloadExecutor(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.provideOkHttpClientProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.tikTokAudioExtractorProvider.get(), singletonCImpl.trackDao());

          case 7: // com.halo.player.integration.youtube.YouTubeStreamExtractor 
          return (T) new YouTubeStreamExtractor(singletonCImpl.okHttpDownloaderProvider.get(), singletonCImpl.provideOkHttpClientProvider.get(), singletonCImpl.youTubeAuthHeaderProvider.get());

          case 8: // com.halo.player.integration.tiktok.TikTokAudioExtractor 
          return (T) new TikTokAudioExtractor(singletonCImpl.provideOkHttpClientProvider.get());

          case 9: // com.halo.player.core.database.AppDatabase 
          return (T) DatabaseModule_ProvideAppDatabaseFactory.provideAppDatabase(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 10: // com.halo.player.download.DownloadSessionTracker 
          return (T) new DownloadSessionTracker();

          case 11: // com.halo.player.download.DownloadNotificationHelper 
          return (T) new DownloadNotificationHelper(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 12: // com.halo.player.download.DownloadNetworkMonitor 
          return (T) new DownloadNetworkMonitor(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule));

          case 13: // com.halo.player.download.OfflineDownloadManager 
          return (T) new OfflineDownloadManager(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.audioRepositoryImplProvider.get(), singletonCImpl.downloadSessionTrackerProvider.get(), singletonCImpl.downloadNotificationHelperProvider.get(), singletonCImpl.audioDownloadExecutorProvider.get(), singletonCImpl.downloadNetworkMonitorProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          case 14: // com.halo.player.data.repository.AudioRepositoryImpl 
          return (T) new AudioRepositoryImpl(singletonCImpl.trackDao());

          case 15: // com.halo.player.overlay.AppVisibilityTracker 
          return (T) new AppVisibilityTracker();

          case 16: // com.halo.player.data.repository.PlaylistRepositoryImpl 
          return (T) new PlaylistRepositoryImpl(singletonCImpl.playlistDao(), singletonCImpl.trackDao());

          case 17: // com.halo.player.core.backup.cloud.GoogleAuthManager 
          return (T) new GoogleAuthManager(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.haloPreferencesProvider.get());

          case 18: // com.halo.player.core.backup.cloud.DriveSyncQueueManager 
          return (T) new DriveSyncQueueManager(singletonCImpl.googleDriveSyncManagerProvider.get(), singletonCImpl.playlistRepositoryImplProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          case 19: // com.halo.player.core.backup.cloud.GoogleDriveSyncManager 
          return (T) new GoogleDriveSyncManager(singletonCImpl.provideOkHttpClientProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          case 20: // com.halo.player.data.repository.HistoryRepositoryImpl 
          return (T) new HistoryRepositoryImpl(singletonCImpl.historyDao(), singletonCImpl.trackDao());

          case 21: // com.halo.player.integration.youtube.ClipboardLinkState 
          return (T) new ClipboardLinkState();

          case 22: // com.halo.player.playback.controller.PlaybackConnectionManager 
          return (T) new PlaybackConnectionManager(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.queueManagerProvider.get(), singletonCImpl.playbackStateDao(), singletonCImpl.audioRepositoryImplProvider.get());

          case 23: // com.halo.player.playback.queue.QueueManager 
          return (T) new QueueManager();

          case 24: // com.halo.player.smart.timer.SleepTimerManager 
          return (T) new SleepTimerManager(singletonCImpl.playbackConnectionManagerProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          case 25: // com.halo.player.core.backup.BackupManager 
          return (T) new BackupManager(singletonCImpl.roomBackupStoreProvider.get());

          case 26: // com.halo.player.core.backup.RoomBackupStore 
          return (T) new RoomBackupStore(singletonCImpl.provideAppDatabaseProvider.get(), singletonCImpl.trackDao(), singletonCImpl.playlistDao(), singletonCImpl.haloPreferencesProvider.get());

          case 27: // androidx.media3.datasource.DataSource.Factory 
          return (T) PlaybackModule_ProvideDataSourceFactoryFactory.provideDataSourceFactory(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.provideOkHttpClientProvider.get(), singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.tikTokAudioExtractorProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          case 28: // androidx.media3.common.AudioAttributes 
          return (T) PlaybackModule_ProvideAudioAttributesFactory.provideAudioAttributes();

          case 29: // com.halo.player.playback.service.CoilBitmapLoader 
          return (T) new CoilBitmapLoader(ApplicationContextModule_ProvideContextFactory.provideContext(singletonCImpl.applicationContextModule), singletonCImpl.provideImageLoaderProvider.get());

          case 30: // com.halo.player.share.ShareImportCoordinator 
          return (T) new ShareImportCoordinator(singletonCImpl.youTubeStreamExtractorProvider.get(), singletonCImpl.tikTokAudioExtractorProvider.get(), singletonCImpl.importYouTubePlaylistUseCase(), singletonCImpl.playlistRepositoryImplProvider.get(), singletonCImpl.backupManagerProvider.get(), singletonCImpl.googleAuthManagerProvider.get(), singletonCImpl.googleDriveSyncManagerProvider.get(), singletonCImpl.offlineDownloadManagerProvider.get(), singletonCImpl.haloPreferencesProvider.get());

          default: throw new AssertionError(id);
        }
      }
    }
  }
}
