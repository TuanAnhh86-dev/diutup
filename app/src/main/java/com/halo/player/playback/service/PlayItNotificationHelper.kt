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
import android.net.Uri
import android.util.LruCache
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
import com.halo.player.companion.youtube.YouTubeBackgroundEngine
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PlayItNotificationHelper {

    const val ACTION_PLAY_PAUSE = "com.halo.player.ACTION_PLAY_PAUSE"
    const val ACTION_PREVIOUS = "com.halo.player.ACTION_PREVIOUS"
    const val ACTION_NEXT = "com.halo.player.ACTION_NEXT"
    const val ACTION_FAVORITE = "com.halo.player.ACTION_FAVORITE"

    // Bộ nhớ đệm Bitmap tức thì trong RAM để không bao giờ phải tải lại ảnh khi đổi trạng thái Play/Pause
    private val bitmapCache = LruCache<String, Bitmap>(20)

    fun formatTitle(title: String?): String = (if (title.isNullOrBlank()) "Play It" else title).uppercase()

    fun formatArtist(artist: String?): String = artist ?: "Sẵn sàng phát nhạc"

    /**
     * Làm sạch tiêu đề video YouTube, loại bỏ các tag rác [Official MV], (Lyrics), (Audio)
     * giúp thông báo trông cực kỳ gọn gàng, thanh lịch và dễ nhìn như Spotify.
     */
    fun cleanDisplayTitle(raw: String?): String {
        if (raw.isNullOrBlank()) return "Play It"
        var title = raw.trim()

        val bracketRegex = Regex("\\[.*?(official|mv|video|audio|lyrics|4k|hd|remix|full).*?\\]", RegexOption.IGNORE_CASE)
        title = bracketRegex.replace(title, "")

        val parenRegex = Regex("\\((official music video|official video|official audio|lyric video|official visualizer|mv chính thức|video ca khúc).*?\\)", RegexOption.IGNORE_CASE)
        title = parenRegex.replace(title, "")

        val pipeRegex = Regex("\\|\\s*(official|mv|video|audio|lyrics|4k|hd).*$", RegexOption.IGNORE_CASE)
        title = pipeRegex.replace(title, "")

        val trailingPunct = Regex("\\s+[-|/]\\s*$")
        title = trailingPunct.replace(title, "")

        val clean = title.replace(Regex("\\s+"), " ").trim()
        return if (clean.length > 1) clean else raw.trim()
    }

    fun createActionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, PlayItMediaActionReceiver::class.java).apply { this.action = action },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun getRoundedSquareBitmap(src: Bitmap, cornerRadiusRatio: Float = 0.16f): Bitmap {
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
        // Nhấn vào thân thông báo: Nếu đang phát YouTube thì mở thẳng YouTube đúng video & mốc thời gian không độ trễ
        val contentPendingIntent = if (track?.sourceType == AudioSourceType.YOUTUBE) {
            val vid = track.id
            val curSec = YouTubeBackgroundEngine.currentTimeSeconds.value
            val targetUri = Uri.parse("https://www.youtube.com/watch?v=$vid&t=${curSec}s")
            val ytIntent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                setPackage("com.google.android.youtube")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            PendingIntent.getActivity(
                context,
                0,
                ytIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else {
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        val prevPendingIntent = createActionPendingIntent(context, ACTION_PREVIOUS, 1)
        val playPausePendingIntent = createActionPendingIntent(context, ACTION_PLAY_PAUSE, 2)
        val nextPendingIntent = createActionPendingIntent(context, ACTION_NEXT, 3)

        // Tiêu đề được làm sạch tinh tế, dễ đọc
        val displayTitle = cleanDisplayTitle(track?.title)
        val artist = formatArtist(track?.artist)

        // MediaStyle chuẩn Android hiện đại (3 nút: Prev, Play/Pause, Next)
        val mediaStyle = MediaStyleNotificationHelper.MediaStyle(mediaSession)
            .setShowActionsInCompactView(0, 1, 2)

        val builder = NotificationCompat.Builder(context, HaloPlaybackService.CHANNEL_ID)
            .setStyle(mediaStyle)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(displayTitle)
            .setContentText(artist)
            .setSubText("PLAY IT • NỀN YOUTUBE")
            .setContentIntent(contentPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setColor(0xFF6C63FF.toInt()) // Tím ánh neon thương hiệu nổi bật
            .setColorized(true) // Đồng bộ màu nền phát sáng mượt mà trên thanh trạng thái & màn hình khóa
            .setShowWhen(false) // Ẩn mốc thời gian thừa thãi giúp giao diện gọn gàng tuyệt đối
            .setOngoing(isPlaying)
            .addAction(R.drawable.ic_skip_previous, "Previous", prevPendingIntent)
            .addAction(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) "Pause" else "Play",
                playPausePendingIntent
            )
            .addAction(R.drawable.ic_skip_next, "Next", nextPendingIntent)

        // Ảnh bìa thumbnail YouTube sắc nét với góc bo Squircle sang trọng
        if (largeIcon != null) {
            val roundedIcon = try {
                getRoundedSquareBitmap(largeIcon, 0.16f)
            } catch (e: Exception) {
                largeIcon
            }
            builder.setLargeIcon(roundedIcon)
        }

        return builder.build()
    }

    suspend fun loadArtworkBitmap(context: Context, artworkUri: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (artworkUri.isNullOrBlank()) return@withContext null

        // 1. Kiểm tra RAM cache trước - tốc độ 0ms
        synchronized(bitmapCache) {
            val cached = bitmapCache.get(artworkUri)
            if (cached != null && !cached.isRecycled) {
                return@withContext cached
            }
        }

        // 2. Tải qua Coil với cấu hình tối ưu bộ nhớ
        try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(artworkUri)
                .allowHardware(false) // Software Bitmap cho RemoteViews
                .size(320, 320) // Tối ưu kích thước chuẩn cho Notification, tiết kiệm RAM
                .build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                if (bitmap != null) {
                    synchronized(bitmapCache) {
                        bitmapCache.put(artworkUri, bitmap)
                    }
                    return@withContext bitmap
                }
            }
        } catch (e: Exception) {
            // fallback
        }
        null
    }
}
