package com.halo.player.playback.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PlayItNotificationHelper {

    const val ACTION_PLAY_PAUSE = "com.halo.player.ACTION_PLAY_PAUSE"
    const val ACTION_PREVIOUS = "com.halo.player.ACTION_PREVIOUS"
    const val ACTION_NEXT = "com.halo.player.ACTION_NEXT"
    const val ACTION_FAVORITE = "com.halo.player.ACTION_FAVORITE"

    fun formatTitle(title: String?): String = (if (title.isNullOrBlank()) "Play It" else title).uppercase()

    fun formatArtist(artist: String?): String = artist ?: "Sẵn sàng phát nhạc"

    fun createActionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, PlayItMediaActionReceiver::class.java).apply { this.action = action },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun getRoundedSquareBitmap(src: Bitmap, cornerRadiusRatio: Float = 0.18f): Bitmap {
        val size = minOf(src.width, src.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val radius = size * cornerRadiusRatio
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val left = (src.width - size) / 2
        val top = (src.height - size) / 2
        val srcRect = Rect(left, top, left + size, top + size)
        val dstRect = Rect(0, 0, size, size)
        canvas.drawBitmap(src, srcRect, dstRect, paint)
        return output
    }

    @OptIn(UnstableApi::class)
    fun buildMediaNotification(
        context: Context,
        mediaSession: MediaSession,
        track: Track?,
        isPlaying: Boolean,
        largeIcon: Bitmap? = null
    ): Notification {
        // Chạm vào thông báo để mở app
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val prevPendingIntent = createActionPendingIntent(context, ACTION_PREVIOUS, 1)
        val playPausePendingIntent = createActionPendingIntent(context, ACTION_PLAY_PAUSE, 2)
        val nextPendingIntent = createActionPendingIntent(context, ACTION_NEXT, 3)
        val favPendingIntent = createActionPendingIntent(context, ACTION_FAVORITE, 4)

        val title = formatTitle(track?.title)
        val artist = formatArtist(track?.artist)

        // Chuẩn Android MediaStyle hiện đại giống Spotify
        val mediaStyle = MediaStyleNotificationHelper.MediaStyle(mediaSession)
            .setShowActionsInCompactView(0, 1, 2)

        val builder = NotificationCompat.Builder(context, HaloPlaybackService.CHANNEL_ID)
            .setStyle(mediaStyle)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText("PLAY IT • NỀN YOUTUBE")
            .setContentIntent(contentPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setColor(0xFF6C63FF.toInt()) // Tím ánh neon thương hiệu sang trọng
            .setColorized(true) // Đồng bộ màu nền thông báo và màn hình khóa theo màu chủ đạo
            .setShowWhen(false) // Ẩn mốc thời gian giúp thanh điều khiển gọn gàng
            .setOngoing(isPlaying)
            .addAction(R.drawable.ic_skip_previous, "Previous", prevPendingIntent)
            .addAction(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) "Pause" else "Play",
                playPausePendingIntent
            )
            .addAction(R.drawable.ic_skip_next, "Next", nextPendingIntent)
            .addAction(R.drawable.ic_favorite, "Favorite", favPendingIntent)

        // Ảnh bìa thumbnail vuông bo góc phong cách Spotify
        if (largeIcon != null) {
            val roundedIcon = try {
                getRoundedSquareBitmap(largeIcon)
            } catch (e: Exception) {
                largeIcon
            }
            builder.setLargeIcon(roundedIcon)
        }

        return builder.build()
    }

    suspend fun loadArtworkBitmap(context: Context, artworkUri: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (artworkUri.isNullOrBlank()) return@withContext null
        try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(artworkUri)
                .allowHardware(false) // Software Bitmap cho RemoteViews
                .build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
