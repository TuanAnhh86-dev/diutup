package com.halo.player

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.youtube.OkHttpDownloader
import com.halo.player.overlay.AppVisibilityTracker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import javax.inject.Inject

@HiltAndroidApp
class HaloApplication : Application(), ImageLoaderFactory, Configuration.Provider {

    @Inject
    lateinit var okHttpDownloader: OkHttpDownloader

    @Inject
    lateinit var imageLoader: ImageLoader

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var offlineDownloadManager: OfflineDownloadManager

    @Inject
    lateinit var appVisibilityTracker: AppVisibilityTracker

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(appVisibilityTracker)
        try {
            NewPipe.init(okHttpDownloader, Localization("vi", "VN"), ContentCountry("VN"))
            YoutubeParsingHelper.setConsentAccepted(true)
        } catch (_: Exception) {
        }
        offlineDownloadManager.cancelPendingSystemWorkersImmediate()
        appScope.launch {
            runCatching { offlineDownloadManager.resetStaleDownloadsOnAppStart() }
        }
    }

    override fun newImageLoader(): ImageLoader = imageLoader
}
