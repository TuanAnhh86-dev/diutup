package com.halo.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.halo.player.integration.youtube.OkHttpDownloader
import dagger.hilt.android.HiltAndroidApp
import org.schabi.newpipe.extractor.NewPipe
import javax.inject.Inject

@HiltAndroidApp
class HaloApplication : Application(), ImageLoaderFactory {

    @Inject
    lateinit var okHttpDownloader: OkHttpDownloader

    @Inject
    lateinit var imageLoader: ImageLoader

    override fun onCreate() {
        super.onCreate()
        try {
            NewPipe.init(okHttpDownloader)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun newImageLoader(): ImageLoader = imageLoader
}
