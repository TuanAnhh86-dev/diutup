package com.halo.player.di

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.halo.player.integration.youtube.OkHttpDownloader
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.downloader.Downloader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(
        youTubeAuthHeaderProvider: YouTubeAuthHeaderProvider
    ): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 12
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .cookieJar(InMemoryCookieJar(youTubeAuthHeaderProvider))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private class InMemoryCookieJar(
        private val authHeaderProvider: YouTubeAuthHeaderProvider
    ) : CookieJar {
        private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            if (url.encodedPath.startsWith("/youtubei/") ||
                (authHeaderProvider.shouldHandleHost(host) && authHeaderProvider.hasValidSession())
            ) {
                return
            }
            val existing = cookieStore[host].orEmpty().associateBy { it.name }.toMutableMap()
            val now = System.currentTimeMillis()
            for (cookie in cookies) {
                if (cookie.expiresAt < now) {
                    existing.remove(cookie.name)
                } else {
                    existing[cookie.name] = cookie
                }
            }
            cookieStore[host] = existing.values.toList()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val host = url.host
            if (url.encodedPath.startsWith("/youtubei/") ||
                (authHeaderProvider.shouldHandleHost(host) && authHeaderProvider.hasValidSession())
            ) {
                return emptyList()
            }
            val now = System.currentTimeMillis()
            val current = cookieStore[host].orEmpty().filter { it.expiresAt >= now }
            cookieStore[host] = current
            return current
        }
    }

    @Provides
    @Singleton
    fun provideNewPipeDownloader(okHttpDownloader: OkHttpDownloader): Downloader {
        return okHttpDownloader
    }

    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient
    ): ImageLoader {
        return ImageLoader.Builder(context)
            .okHttpClient(okHttpClient)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }
}
