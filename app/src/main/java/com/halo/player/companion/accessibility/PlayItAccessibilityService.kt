package com.halo.player.companion.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.halo.player.companion.youtube.YouTubeBackgroundEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PlayItAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastClickTimestamp = 0L
    private var wasInYouTube = false

    companion object {
        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        private val _skippedAdsCount = MutableStateFlow(0)
        val skippedAdsCount: StateFlow<Int> = _skippedAdsCount.asStateFlow()

        private val _lastDetectedTitle = MutableStateFlow<String?>(null)
        val lastDetectedTitle: StateFlow<String?> = _lastDetectedTitle.asStateFlow()

        @Volatile
        var instance: PlayItAccessibilityService? = null
            private set

        fun isAccessibilitySettingsEnabled(context: Context): Boolean {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val colonSplitter = enabledServices.split(":")
            val myServiceName = "${context.packageName}/${PlayItAccessibilityService::class.java.name}"
            val canonicalServiceName = "${context.packageName}/${PlayItAccessibilityService::class.java.canonicalName}"
            return colonSplitter.any {
                it.equals(myServiceName, ignoreCase = true) || it.equals(canonicalServiceName, ignoreCase = true)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isServiceConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: ""

        if (pkg == "com.google.android.youtube") {
            if (!wasInYouTube) {
                wasInYouTube = true
                YouTubeBackgroundEngine.onUserEnteredYouTube(this)
            }

            val rootNode = rootInActiveWindow ?: return
            try {
                if (YouTubeBackgroundEngine.isAutoSkipAds.value) {
                    scanAndSkipAds(rootNode)
                }
                detectPlayingVideoTitleAndPlaylist(rootNode)
                detectPlaybackTime(rootNode)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                rootNode.recycle()
            }
        } else {
            // Khi người dùng chuyển sang app khác hoặc về màn hình chính
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && wasInYouTube) {
                wasInYouTube = false
                YouTubeBackgroundEngine.onUserExitedYouTube(this)
            }
        }
    }

    private fun scanAndSkipAds(node: AccessibilityNodeInfo) {
        val now = System.currentTimeMillis()
        if (now - lastClickTimestamp < 350) return // Tránh bấm lặp lại quá nhanh

        val skipButtonIds = listOf(
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/ad_skip_button",
            "com.google.android.youtube:id/skip_ad_button_text",
            "com.google.android.youtube:id/modern_skip_ad_button",
            "com.google.android.youtube:id/modern_skip_ad_button_text",
            "com.google.android.youtube:id/subbutton",
            "com.google.android.youtube:id/companion_ad_action_button",
            "com.google.android.youtube:id/ad_skip_button_container",
            "com.google.android.youtube:id/fullscreen_skip_ad_button"
        )

        val skipTexts = listOf(
            "bỏ qua quảng cáo",
            "bỏ qua",
            "skip ad",
            "skip ads",
            "skip",
            "tiếp tục sau",
            "跳过",
            "跳过广告"
        )

        // 1. Quét theo Resource ID cụ thể của nút Skip
        for (id in skipButtonIds) {
            val nodes = node.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                for (target in nodes) {
                    if (clickNodeWithGestureFallback(target)) {
                        lastClickTimestamp = now
                        onAdSkipped()
                        return
                    }
                }
            }
        }

        // 2. Quét theo Text hiển thị
        for (skipText in skipTexts) {
            val nodes = node.findAccessibilityNodeInfosByText(skipText)
            if (!nodes.isNullOrEmpty()) {
                for (target in nodes) {
                    val text = target.text?.toString()?.lowercase() ?: ""
                    // Nếu là bộ đếm ngược "bỏ qua sau 5s" thì chưa click
                    if (text.contains("bỏ qua sau") || text.contains("skip in")) {
                        continue
                    }
                    if (skipTexts.any { text.contains(it) }) {
                        if (clickNodeWithGestureFallback(target)) {
                            lastClickTimestamp = now
                            onAdSkipped()
                            return
                        }
                    }
                }
            }
        }

        // 3. Quét đệ quy toàn cây tìm nút có mô tả (contentDescription)
        recursiveFindAndClickSkip(node, skipTexts)
    }

    private fun recursiveFindAndClickSkip(node: AccessibilityNodeInfo?, skipTexts: List<String>): Boolean {
        if (node == null) return false

        val text = node.text?.toString()?.lowercase() ?: ""
        val contentDesc = node.contentDescription?.toString()?.lowercase() ?: ""

        val isMatch = skipTexts.any {
            (text.contains(it) || contentDesc.contains(it)) &&
                    !text.contains("bỏ qua sau") && !contentDesc.contains("bỏ qua sau")
        }

        if (isMatch) {
            if (clickNodeWithGestureFallback(node)) {
                lastClickTimestamp = System.currentTimeMillis()
                onAdSkipped()
                return true
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (recursiveFindAndClickSkip(child, skipTexts)) {
                child.recycle()
                return true
            }
            child.recycle()
        }
        return false
    }

    private fun clickNodeWithGestureFallback(node: AccessibilityNodeInfo): Boolean {
        // Cách 1: Thử ACTION_CLICK tiêu chuẩn
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }

        // Cách 2: Tìm phần tử cha có thể click
        var parent = node.parent
        while (parent != null) {
            if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                parent.recycle()
                return true
            }
            val temp = parent.parent
            parent.recycle()
            parent = temp
        }

        // Cách 3: Mô phỏng cử chỉ chạm ngón tay vật lý (Touch Gesture) tại toạ độ nút
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() > 0 && bounds.height() > 0) {
            return dispatchPhysicalClick(bounds.centerX().toFloat(), bounds.centerY().toFloat())
        }

        return false
    }

    private fun dispatchPhysicalClick(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val clickPath = Path().apply {
                moveTo(x, y)
            }
            val stroke = GestureDescription.StrokeDescription(clickPath, 0, 50)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            return dispatchGesture(gesture, null, null)
        }
        return false
    }

    private fun onAdSkipped() {
        _skippedAdsCount.value += 1
        YouTubeBackgroundEngine.incrementSkippedAds()
    }

    private fun detectPlayingVideoTitleAndPlaylist(node: AccessibilityNodeInfo) {
        val titleNodeIds = listOf(
            "com.google.android.youtube:id/title",
            "com.google.android.youtube:id/video_title",
            "com.google.android.youtube:id/player_title"
        )

        for (id in titleNodeIds) {
            val nodes = node.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                val validTitles = mutableListOf<String>()
                for (target in nodes) {
                    val title = target.text?.toString()?.trim()
                    if (!title.isNullOrBlank() && title.length > 2 &&
                        !title.lowercase().contains("quảng cáo") &&
                        !title.lowercase().contains("ad")
                    ) {
                        validTitles.add(title)
                    }
                }
                if (validTitles.isNotEmpty()) {
                    val mainTitle = validTitles[0]
                    _lastDetectedTitle.value = mainTitle
                    YouTubeBackgroundEngine.updateMetadata(title = mainTitle)
                    if (validTitles.size > 1) {
                        YouTubeBackgroundEngine.enqueueDetectedTitles(validTitles.drop(1))
                    }
                    return
                }
            }
        }
    }

    private fun detectPlaybackTime(node: AccessibilityNodeInfo) {
        val timeIds = listOf(
            "com.google.android.youtube:id/time_current",
            "com.google.android.youtube:id/player_current_time",
            "com.google.android.youtube:id/current_time"
        )
        for (id in timeIds) {
            val nodes = node.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                for (target in nodes) {
                    val timeText = target.text?.toString()?.trim() ?: ""
                    val seconds = parseTimeToSeconds(timeText)
                    if (seconds > 0) {
                        YouTubeBackgroundEngine.setDetectedCurrentTime(seconds)
                        return
                    }
                }
            }
        }
    }

    private fun parseTimeToSeconds(text: String): Int {
        val parts = text.split(":")
        if (parts.size == 2) {
            val m = parts[0].toIntOrNull() ?: return 0
            val s = parts[1].toIntOrNull() ?: return 0
            return m * 60 + s
        } else if (parts.size == 3) {
            val h = parts[0].toIntOrNull() ?: return 0
            val m = parts[1].toIntOrNull() ?: return 0
            val s = parts[2].toIntOrNull() ?: return 0
            return h * 3600 + m * 60 + s
        }
        return 0
    }

    override fun onInterrupt() {
        _isServiceConnected.value = false
    }

    override fun onDestroy() {
        instance = null
        _isServiceConnected.value = false
        super.onDestroy()
    }
}
