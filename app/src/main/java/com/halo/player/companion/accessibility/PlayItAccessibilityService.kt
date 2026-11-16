package com.halo.player.companion.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

    // Cơ chế quét chủ động tần số cao (250ms) xử lý triệt để quảng cáo kép (Dual Ads 1/2 -> 2/2)
    private var isAdWatchRunning = false
    private var adWatchIterations = 0
    private val MAX_AD_WATCH_ITERATIONS = 60 // 60 * 250ms = 15 giây liên tục

    private val adWatchRunnable = object : Runnable {
        override fun run() {
            if (!wasInYouTube || adWatchIterations >= MAX_AD_WATCH_ITERATIONS) {
                isAdWatchRunning = false
                return
            }
            adWatchIterations++
            val root = rootInActiveWindow
            if (root != null) {
                try {
                    val skipped = scanAndSkipAds(root)
                    if (skipped) {
                        // Vừa bấm bỏ qua 1 quảng cáo (Ad 1) -> kéo dài thêm 24 nhịp (6s)
                        // để xử lý luôn quảng cáo thứ 2 (Ad 2) trong tình huống quảng cáo kép!
                        adWatchIterations = (MAX_AD_WATCH_ITERATIONS - 24).coerceAtLeast(0)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    root.recycle()
                }
            }
            mainHandler.postDelayed(this, 250)
        }
    }

    private fun triggerAdWatch() {
        if (!YouTubeBackgroundEngine.isAutoSkipAds.value) return
        adWatchIterations = 0
        if (!isAdWatchRunning) {
            isAdWatchRunning = true
            mainHandler.post(adWatchRunnable)
        }
    }

    private fun stopAdWatch() {
        isAdWatchRunning = false
        mainHandler.removeCallbacks(adWatchRunnable)
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                if (wasInYouTube) {
                    wasInYouTube = false
                    stopAdWatch()
                    val estimatedSec = getEstimatedCurrentTimeInYouTube()
                    if (estimatedSec > 0) {
                        YouTubeBackgroundEngine.setDetectedCurrentTime(estimatedSec)
                    }
                    YouTubeBackgroundEngine.onUserExitedYouTube(this@PlayItAccessibilityService)
                }
            }
        }
    }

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
        try {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {}
        stopAdWatch()
        instance = null
        _isServiceConnected.value = false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: ""

        if (pkg == "com.google.android.youtube") {
            if (!wasInYouTube) {
                wasInYouTube = true
                YouTubeBackgroundEngine.onUserEnteredYouTube(this)
                triggerAdWatch()
            }

            val rootNode = rootInActiveWindow ?: return
            try {
                if (YouTubeBackgroundEngine.isAutoSkipAds.value) {
                    val skipped = scanAndSkipAds(rootNode)
                    if (skipped || checkIfAdActive(rootNode)) {
                        triggerAdWatch()
                    }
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
            if (wasInYouTube && pkg.isNotBlank() && pkg != "com.halo.player" && !pkg.contains("systemui")) {
                wasInYouTube = false
                stopAdWatch()
                val estimatedSec = getEstimatedCurrentTimeInYouTube()
                if (estimatedSec > 0) {
                    YouTubeBackgroundEngine.setDetectedCurrentTime(estimatedSec)
                }
                YouTubeBackgroundEngine.onUserExitedYouTube(this)
            }
        }
    }

    private fun checkIfAdActive(node: AccessibilityNodeInfo): Boolean {
        val adKeywords = listOf("quảng cáo", "ad 1", "ad 2", "1 / 2", "2 / 2", "skip in", "bỏ qua sau", "video sẽ phát")
        for (kw in adKeywords) {
            val matches = node.findAccessibilityNodeInfosByText(kw)
            if (!matches.isNullOrEmpty()) {
                return true
            }
        }
        val adIds = listOf(
            "com.google.android.youtube:id/ad_progress_text",
            "com.google.android.youtube:id/countdown_text",
            "com.google.android.youtube:id/ad_compact_view",
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/ad_skip_button",
            "com.google.android.youtube:id/modern_skip_ad_button"
        )
        for (id in adIds) {
            val matches = node.findAccessibilityNodeInfosByViewId(id)
            if (!matches.isNullOrEmpty()) {
                return true
            }
        }
        return false
    }

    private fun scanAndSkipAds(node: AccessibilityNodeInfo): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastClickTimestamp < 300) return false // Tránh bấm lặp lại quá nhanh

        val skipButtonIds = listOf(
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/ad_skip_button",
            "com.google.android.youtube:id/skip_ad_button_text",
            "com.google.android.youtube:id/modern_skip_ad_button",
            "com.google.android.youtube:id/modern_skip_ad_button_text",
            "com.google.android.youtube:id/subbutton",
            "com.google.android.youtube:id/companion_ad_action_button",
            "com.google.android.youtube:id/ad_skip_button_container",
            "com.google.android.youtube:id/fullscreen_skip_ad_button",
            "com.google.android.youtube:id/action_button",
            "com.google.android.youtube:id/skip_button"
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
                    val t = target.text?.toString()?.lowercase() ?: ""
                    val c = target.contentDescription?.toString()?.lowercase() ?: ""
                    if (t.contains("bỏ qua sau") || t.contains("skip in") || c.contains("bỏ qua sau") || c.contains("skip in")) {
                        continue
                    }
                    if (clickNodeWithGestureFallback(target)) {
                        lastClickTimestamp = now
                        onAdSkipped()
                        return true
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
                    val c = target.contentDescription?.toString()?.lowercase() ?: ""
                    // Nếu là bộ đếm ngược "bỏ qua sau 5s" thì chưa click
                    if (text.contains("bỏ qua sau") || text.contains("skip in") || c.contains("bỏ qua sau") || c.contains("skip in")) {
                        continue
                    }
                    if (skipTexts.any { text.contains(it) || c.contains(it) }) {
                        if (clickNodeWithGestureFallback(target)) {
                            lastClickTimestamp = now
                            onAdSkipped()
                            return true
                        }
                    }
                }
            }
        }

        // 3. Quét đệ quy toàn cây tìm nút có mô tả (contentDescription)
        return recursiveFindAndClickSkip(node, skipTexts)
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
            "com.google.android.youtube:id/player_title",
            "com.google.android.youtube:id/watch_metadata",
            "com.google.android.youtube:id/video_metadata_layout",
            "com.google.android.youtube:id/action_bar_title",
            "com.google.android.youtube:id/fullscreen_video_title"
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

        // Fallback 1: Trích xuất tiêu đề từ player_view contentDescription
        val playerViews = node.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/player_view")
        if (!playerViews.isNullOrEmpty()) {
            for (pv in playerViews) {
                val desc = pv.contentDescription?.toString()?.trim() ?: ""
                if (desc.isNotBlank() && desc.length > 5 && !desc.lowercase().contains("quảng cáo")) {
                    val cleanDesc = desc.replace(Regex("^(?:Video player[.,]?|Trình phát video[.,]?)\\s*", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("\\s*-\\s*(?:playing|đang phát|paused|đã tạm dừng).*$", RegexOption.IGNORE_CASE), "")
                        .trim()
                    if (cleanDesc.length > 3) {
                        _lastDetectedTitle.value = cleanDesc
                        YouTubeBackgroundEngine.updateMetadata(title = cleanDesc)
                        return
                    }
                }
            }
        }

        // Fallback 2: Quét đệ quy tìm tiêu đề bài hát trên màn hình xem video
        val recursiveTitle = findYouTubeTitleRecursively(node)
        if (!recursiveTitle.isNullOrBlank()) {
            _lastDetectedTitle.value = recursiveTitle
            YouTubeBackgroundEngine.updateMetadata(title = recursiveTitle)
        }
    }

    private fun findYouTubeTitleRecursively(node: AccessibilityNodeInfo?): String? {
        if (node == null) return null
        val text = node.text?.toString()?.trim()
        if (!text.isNullOrBlank() && text.length in 6..180) {
            val lower = text.lowercase()
            val isIgnored = lower.contains("quảng cáo") || lower.contains("skip") ||
                    lower.contains("bình luận") || lower.contains("comment") ||
                    lower.contains("đăng ký") || lower.contains("subscribe") ||
                    lower.contains("chia sẻ") || lower.contains("share") ||
                    lower.contains("lượt xem") || lower.contains("views") ||
                    lower.contains("thích") || lower.contains("tải xuống") ||
                    lower.matches(Regex("^[0-9:, .kKmMbB]+$"))
            if (!isIgnored) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.top in 250..1800 && bounds.width() > 300) {
                    return text
                }
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findYouTubeTitleRecursively(child)
            child.recycle()
            if (found != null) return found
        }
        return null
    }

    private var lastRecordedTimeSec = 0
    private var lastRecordedWallClockMs = 0L

    private val TIME_REGEX = Regex("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?")

    private fun detectPlaybackTime(node: AccessibilityNodeInfo) {
        val timeIds = listOf(
            "com.google.android.youtube:id/time_current",
            "com.google.android.youtube:id/player_current_time",
            "com.google.android.youtube:id/current_time",
            "com.google.android.youtube:id/inline_time_bar"
        )
        for (id in timeIds) {
            val nodes = node.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                for (target in nodes) {
                    val timeText = target.text?.toString()?.trim() ?: ""
                    val seconds = parseTimeToSeconds(timeText)
                    if (seconds > 0) {
                        recordDetectedTime(seconds)
                        return
                    }
                }
            }
        }

        // Quét thông tin trên SeekBar
        val seekBars = node.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/player_seek_bar")
        if (!seekBars.isNullOrEmpty()) {
            for (sb in seekBars) {
                val desc = sb.contentDescription?.toString() ?: ""
                val secFromDesc = parseTimeToSeconds(desc)
                if (secFromDesc > 0) {
                    recordDetectedTime(secFromDesc)
                    return
                }
                val range = sb.rangeInfo
                if (range != null && range.max > 0 && range.current > 0) {
                    recordDetectedTime(range.current.toInt())
                    return
                }
            }
        }
    }

    private fun recordDetectedTime(seconds: Int) {
        lastRecordedTimeSec = seconds
        lastRecordedWallClockMs = System.currentTimeMillis()
        YouTubeBackgroundEngine.setDetectedCurrentTime(seconds)
    }

    private fun getEstimatedCurrentTimeInYouTube(): Int {
        if (lastRecordedWallClockMs > 0 && lastRecordedTimeSec > 0) {
            val elapsed = ((System.currentTimeMillis() - lastRecordedWallClockMs) / 1000).toInt()
            if (elapsed in 0..7200) {
                return lastRecordedTimeSec + elapsed
            }
        }
        return lastRecordedTimeSec
    }

    private fun parseTimeToSeconds(text: String): Int {
        if (text.isBlank()) return 0
        val match = TIME_REGEX.find(text)
        if (match != null) {
            val g1 = match.groupValues[1].toIntOrNull() ?: 0
            val g2 = match.groupValues[2].toIntOrNull() ?: 0
            val g3 = match.groupValues[3].toIntOrNull()
            return if (g3 != null) {
                g1 * 3600 + g2 * 60 + g3
            } else {
                g1 * 60 + g2
            }
        }
        return 0
    }

    override fun onInterrupt() {
        _isServiceConnected.value = false
    }
}
