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
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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
        youTubeStreamExtractor: YouTubeStreamExtractor
    ): DataSource.Factory {
        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(PLAYBACK_USER_AGENT)
        val defaultFactory = DefaultDataSource.Factory(context, okHttpFactory)

        return ResolvingDataSource.Factory(defaultFactory) { dataSpec ->
            val rawUri = dataSpec.uri.toString()
            if (YouTubeUrlParser.isYouTubeUrl(rawUri) && !rawUri.contains("googlevideo.com")) {
                val streamUrl = try {
                    runBlocking {
                        youTubeStreamExtractor.getPlayableAudioUrl(rawUri)
                    }
                } catch (e: Exception) {
                    throw IOException("Không thể phân giải luồng YouTube: ${e.message}", e)
                }
                dataSpec.withUri(Uri.parse(streamUrl))
            } else {
                dataSpec
            }
        }
    }

    private const val PLAYBACK_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
}
