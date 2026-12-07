package com.halo.player.di

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.integration.tiktok.TikTokAudioExtractor
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.OkHttpDownloader
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PlaybackModule {

    @Provides
    @Singleton
    fun provideAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    }

    @OptIn(UnstableApi::class)
    @Provides
    @Singleton
    fun provideDataSourceFactory(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient,
        youTubeStreamExtractor: YouTubeStreamExtractor,
        tikTokAudioExtractor: TikTokAudioExtractor,
        preferences: HaloPreferences
    ): DataSource.Factory {
        val playbackHttpClient = okHttpClient.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                val host = original.url.host.lowercase()
                if (host.contains("tiktokcdn") || host.contains("tiktok.com")) {
                    val updated = original.newBuilder()
                        .header("Referer", TikTokAudioExtractor.TIKTOK_REFERER)
                        .header("User-Agent", TikTokAudioExtractor.DESKTOP_USER_AGENT)
                        .build()
                    chain.proceed(updated)
                } else {
                    chain.proceed(original)
                }
            }
            .build()

        val okHttpFactory = OkHttpDataSource.Factory(playbackHttpClient)
            .setUserAgent(OkHttpDownloader.DEFAULT_USER_AGENT)
        val defaultFactory = DefaultDataSource.Factory(context, okHttpFactory)

        return ResolvingDataSource.Factory(defaultFactory) { dataSpec ->
            val rawUri = dataSpec.uri.toString()
            when {
                YouTubeUrlParser.isYouTubeUrl(rawUri) && !rawUri.contains("googlevideo.com") -> {
                    val streamUrl = try {
                        runBlocking {
                            val preferredQuality = preferences.audioDownloadQualityFlow.first()
                            youTubeStreamExtractor.getPlayableAudioUrl(
                                urlOrId = rawUri,
                                audioQuality = preferredQuality
                            )
                        }
                    } catch (e: Exception) {
                        throw IOException("Không thể phân giải luồng YouTube: ${e.message}", e)
                    }
                    dataSpec.withUri(Uri.parse(streamUrl))
                }
                TikTokUrlParser.isTikTokUrl(rawUri) && !rawUri.contains("tiktokcdn") -> {
                    val streamUrl = try {
                        runBlocking {
                            tikTokAudioExtractor.getPlayableAudioUrl(rawUri)
                        }
                    } catch (e: Exception) {
                        throw IOException("Không thể phân giải luồng TikTok: ${e.message}", e)
                    }
                    dataSpec.withUri(Uri.parse(streamUrl))
                }
                else -> dataSpec
            }
        }
    }
}
