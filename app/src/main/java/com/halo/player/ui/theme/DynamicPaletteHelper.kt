package com.halo.player.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val artworkPaletteCache = LruCache<String, Color>(48)

@Composable
fun rememberArtworkPaletteColor(
    artworkUri: String?,
    fallbackColor: Color = AccentPrimary
): Color {
    val context = LocalContext.current
    var targetColor by remember(artworkUri, fallbackColor) {
        mutableStateOf(artworkUri?.let { artworkPaletteCache.get(it) } ?: fallbackColor)
    }

    LaunchedEffect(artworkUri) {
        if (artworkUri.isNullOrBlank()) {
            targetColor = fallbackColor
            return@LaunchedEffect
        }

        artworkPaletteCache.get(artworkUri)?.let { cached ->
            targetColor = cached
            return@LaunchedEffect
        }

        val extracted = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                if (result is SuccessResult) {
                    val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                        ?: result.drawable.toBitmap(128, 128, Bitmap.Config.ARGB_8888)
                    val palette = Palette.from(bitmap).generate()
                    val rgb = palette.darkVibrantSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                        ?: palette.darkMutedSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                    rgb?.let { rawRgb ->
                        lerp(Color(rawRgb), DarkSurface, 0.25f)
                    }
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
        if (extracted != null) {
            artworkPaletteCache.put(artworkUri, extracted)
        }
        targetColor = extracted ?: fallbackColor
    }

    val animated by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 450),
        label = "artwork_palette_color"
    )
    return animated
}

fun formatDurationReadable(totalMs: Long): String {
    val totalSeconds = (totalMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "${hours}g ${minutes}p"
    } else if (minutes > 0L) {
        "${minutes} phút"
    } else {
        "${seconds} giây"
    }
}
