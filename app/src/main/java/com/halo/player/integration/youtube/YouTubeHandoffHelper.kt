package com.halo.player.integration.youtube

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.halo.player.domain.model.YouTubeItem

object YouTubeHandoffHelper {

    /**
     * Chuyển giao phát nội dung sang ứng dụng YouTube chính thức hoặc trình duyệt hợp lệ.
     * Hoàn toàn tuân thủ chính sách YouTube API: không trích xuất trái phép, không can thiệp playback.
     */
    fun openInOfficialYouTube(context: Context, videoId: String) {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

        try {
            context.startActivity(appIntent)
        } catch (ex: ActivityNotFoundException) {
            context.startActivity(webIntent)
        }
    }

    /**
     * Tạo danh sách gợi ý video mẫu khi chưa cấu hình API Key.
     */
    fun getSampleCuratedContent(): List<YouTubeItem> {
        return listOf(
            YouTubeItem(
                videoId = "jfKfPfyJRdk",
                title = "lofi hip hop radio 📚 - beats to relax/study to",
                channelTitle = "Lofi Girl",
                thumbnailUrl = "https://i.ytimg.com/vi/jfKfPfyJRdk/hqdefault.jpg",
                description = "Relaxing lofi music stream"
            ),
            YouTubeItem(
                videoId = "5qap5aO4i9A",
                title = "Lofi Hip Hop Radio - Beats to Sleep/Chill to",
                channelTitle = "Lofi Girl",
                thumbnailUrl = "https://i.ytimg.com/vi/5qap5aO4i9A/hqdefault.jpg",
                description = "Peaceful sleep study beats"
            ),
            YouTubeItem(
                videoId = "4xDzrJKXOOY",
                title = "Synthwave Radio - Chill Synth / Retro Beats",
                channelTitle = "Lofi Geek",
                thumbnailUrl = "https://i.ytimg.com/vi/4xDzrJKXOOY/hqdefault.jpg",
                description = "Synthwave retro wave radio"
            )
        )
    }
}
