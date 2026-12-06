package com.halo.player.playback.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil.ImageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.halo.player.ui.theme.BitmapLetterboxCropper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Media3 BitmapLoader backed by the Singleton Coil ImageLoader.
 * Decodes and supplies un-letterboxed 512x512 software bitmaps for native MediaStyle playback controls.
 */
@OptIn(UnstableApi::class)
@Singleton
class CoilBitmapLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageLoader: ImageLoader
) : BitmapLoader {

    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/", ignoreCase = true)
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val job = loaderScope.launch {
            try {
                val decoded = BitmapFactory.decodeByteArray(data, 0, data.size)
                if (decoded != null) {
                    future.set(
                        BitmapLetterboxCropper.cropWithoutLetterbox(
                            ensureSoftwareBitmap(decoded),
                            forceSquare = true
                        )
                    )
                } else {
                    future.setException(IllegalArgumentException("Unable to decode image byte array"))
                }
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        future.addListener({
            if (future.isCancelled) {
                job.cancel()
            }
        }, Runnable::run)
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val job = loaderScope.launch {
            try {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(ARTWORK_SIZE_PX, ARTWORK_SIZE_PX)
                    .scale(Scale.FILL)
                    .allowHardware(false)
                    .build()
                when (val result = imageLoader.execute(request)) {
                    is SuccessResult -> {
                        val drawable = result.drawable
                        val rawBitmap = (drawable as? BitmapDrawable)?.bitmap
                            ?: drawable.toBitmap(
                                width = ARTWORK_SIZE_PX,
                                height = ARTWORK_SIZE_PX,
                                config = Bitmap.Config.ARGB_8888
                            )
                        val preparedSquare = BitmapLetterboxCropper.cropWithoutLetterbox(
                            ensureSoftwareBitmap(rawBitmap),
                            forceSquare = true
                        )
                        future.set(preparedSquare)
                    }
                    is ErrorResult -> {
                        future.setException(result.throwable)
                    }
                }
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        future.addListener({
            if (future.isCancelled) {
                job.cancel()
            }
        }, Runnable::run)
        return future
    }

    private fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap {
        return if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
    }

    companion object {
        const val ARTWORK_SIZE_PX = 512
    }
}
