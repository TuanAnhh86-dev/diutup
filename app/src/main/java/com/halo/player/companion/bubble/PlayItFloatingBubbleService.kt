package com.halo.player.companion.bubble

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.halo.player.HaloApplication
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlin.math.hypot

class PlayItFloatingBubbleService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleIconView: ImageView? = null

    private var quickPanelView: View? = null
    private var quickPanelParams: WindowManager.LayoutParams? = null

    // Panel UI references for real-time updates
    private var panelTitleView: TextView? = null
    private var panelArtistView: TextView? = null
    private var panelSourceBadge: TextView? = null
    private var panelArtworkView: ImageView? = null
    private var panelProgressBar: ProgressBar? = null
    private var panelPrevButton: ImageButton? = null
    private var panelPlayPauseButton: ImageButton? = null
    private var panelNextButton: ImageButton? = null

    // Touch & Drag state
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false

    // Config cache from DataStore
    private var bubbleSizeScale = 1.0f
    private var bubbleAlpha = 0.9f
    private var edgeSnappingEnabled = true

    companion object {
        private const val NOTIFICATION_ID = 2001
        private const val CHANNEL_ID = "play_it_companion"
        private const val CHANNEL_NAME = "Play It Media Companion"

        private val _isBubbleShowing = MutableStateFlow(false)
        val isBubbleShowing: StateFlow<Boolean> = _isBubbleShowing.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, PlayItFloatingBubbleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PlayItFloatingBubbleService::class.java)
            context.stopService(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundWithNotification()
        observePreferencesAndState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (bubbleView == null) {
            serviceScope.launch {
                val prefs = try {
                    HaloApplication.instance.overlayPreferences.overlayPreferences.firstOrNull()
                } catch (_: Exception) {
                    null
                }
                val startX = prefs?.lastBubbleX ?: 30
                val startY = prefs?.lastBubbleY ?: 300
                bubbleSizeScale = prefs?.bubbleSizeScale ?: 1.0f
                bubbleAlpha = prefs?.bubbleAlpha ?: 0.9f
                edgeSnappingEnabled = prefs?.edgeSnapping ?: true

                createFloatingBubble(startX, startY)
            }
        }
        return START_STICKY
    }

    private fun startForegroundWithNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Điều khiển media nổi trên màn hình"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Play It Media Companion")
            .setContentText("Bong bóng điều khiển phương tiện đang hoạt động")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun observePreferencesAndState() {
        serviceScope.launch {
            try {
                HaloApplication.instance.overlayPreferences.overlayPreferences.collect { prefs ->
                    bubbleSizeScale = prefs.bubbleSizeScale
                    bubbleAlpha = prefs.bubbleAlpha
                    edgeSnappingEnabled = prefs.edgeSnapping
                    bubbleView?.alpha = bubbleAlpha
                }
            } catch (_: Exception) { }
        }

        serviceScope.launch {
            try {
                HaloApplication.instance.mediaSessionCompanion.activeSessionFlow.collect { snapshot ->
                    updateBubbleVisualState(snapshot.state)
                    updateQuickPanelUi(snapshot)
                }
            } catch (_: Exception) { }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createFloatingBubble(startX: Int, startY: Int) {
        val wm = windowManager ?: return

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val density = resources.displayMetrics.density
        val baseSizePx = (56 * density * bubbleSizeScale).toInt().coerceAtLeast(100)

        val params = WindowManager.LayoutParams(
            baseSizePx,
            baseSizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }
        bubbleParams = params

        val bubbleLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            alpha = bubbleAlpha
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#F012141C"))
                setStroke((3 * density).toInt(), Color.parseColor("#7C4DFF"))
            }
            elevation = 20f * density
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_play)
            setColorFilter(Color.parseColor("#7C4DFF"))
            val iconSize = (28 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        bubbleIconView = icon
        bubbleLayout.addView(icon)

        bubbleLayout.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (hypot(dx.toDouble(), dy.toDouble()) > 10) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        clampPosition(params)
                        wm.updateViewLayout(bubbleLayout, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        if (edgeSnappingEnabled) {
                            snapToNearestEdge(params, bubbleLayout)
                        }
                        serviceScope.launch {
                            try {
                                HaloApplication.instance.overlayPreferences.updateBubblePosition(params.x, params.y)
                            } catch (_: Exception) { }
                        }
                    } else {
                        toggleQuickPanel(params.x, params.y)
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(bubbleLayout, params)
            bubbleView = bubbleLayout
            _isBubbleShowing.value = true
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun snapToNearestEdge(params: WindowManager.LayoutParams, view: View) {
        val wm = windowManager ?: return
        val displayMetrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getMetrics(displayMetrics)
        val screenWidth = displayMetrics.widthPixels
        val density = resources.displayMetrics.density
        val marginPx = (16 * density).toInt()

        val snapX = if (params.x + view.width / 2 < screenWidth / 2) {
            marginPx
        } else {
            screenWidth - view.width - marginPx
        }
        params.x = snapX
        clampPosition(params)
        wm.updateViewLayout(view, params)
    }

    private fun clampPosition(params: WindowManager.LayoutParams) {
        val wm = windowManager ?: return
        val displayMetrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getMetrics(displayMetrics)
        val screenHeight = displayMetrics.heightPixels
        val density = resources.displayMetrics.density
        val topBound = (32 * density).toInt()
        val bottomBound = screenHeight - (100 * density).toInt()
        params.y = params.y.coerceIn(topBound, bottomBound)
    }

    private fun updateBubbleVisualState(state: MediaCompanionState) {
        val bubble = bubbleView as? LinearLayout ?: return
        val icon = bubbleIconView ?: return
        val density = resources.displayMetrics.density

        val (strokeColor, iconRes, iconColor) = when (state) {
            MediaCompanionState.ACTIVE -> Triple(
                Color.parseColor("#7C4DFF"),
                R.drawable.ic_pause,
                Color.parseColor("#7C4DFF")
            )
            MediaCompanionState.PAUSED -> Triple(
                Color.parseColor("#5C35D0"),
                R.drawable.ic_play,
                Color.parseColor("#FFFFFF")
            )
            MediaCompanionState.IDLE -> Triple(
                Color.parseColor("#44475A"),
                R.drawable.ic_play,
                Color.parseColor("#8E92A8")
            )
            MediaCompanionState.ERROR -> Triple(
                Color.parseColor("#EF5350"),
                R.drawable.ic_play,
                Color.parseColor("#EF5350")
            )
            MediaCompanionState.UNAVAILABLE -> Triple(
                Color.parseColor("#333333"),
                R.drawable.ic_play,
                Color.parseColor("#666666")
            )
        }

        bubble.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#F012141C"))
            setStroke((3 * density).toInt(), strokeColor)
        }
        icon.setImageResource(iconRes)
        icon.setColorFilter(iconColor)
    }

    private fun toggleQuickPanel(bubbleX: Int, bubbleY: Int) {
        if (quickPanelView != null) {
            dismissQuickPanel()
            return
        }

        val wm = windowManager ?: return
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val density = resources.displayMetrics.density
        val displayMetrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getMetrics(displayMetrics)
        val screenWidth = displayMetrics.widthPixels
        val panelWidth = (320 * density).toInt().coerceAtMost(screenWidth - (32 * density).toInt())

        val targetX = (bubbleX - panelWidth / 4).coerceIn(
            (16 * density).toInt(),
            screenWidth - panelWidth - (16 * density).toInt()
        )
        val targetY = (bubbleY + (64 * density).toInt()).coerceIn(
            (60 * density).toInt(),
            displayMetrics.heightPixels - (360 * density).toInt()
        )

        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }
        quickPanelParams = params

        val panel = buildQuickPanelView(density)

        panel.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                dismissQuickPanel()
                true
            } else {
                false
            }
        }

        try {
            wm.addView(panel, params)
            quickPanelView = panel

            val currentSnapshot = HaloApplication.instance.mediaSessionCompanion.activeSessionFlow.value
            updateQuickPanelUi(currentSnapshot)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildQuickPanelView(density: Float): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24 * density
                setColor(Color.parseColor("#F5141620"))
                setStroke((1.5f * density).toInt(), Color.parseColor("#337C4DFF"))
            }
            elevation = 30f * density
        }

        // Header Row: App name & YouTube Badge & Close Button
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val appTitle = TextView(this).apply {
            text = "PLAY IT COMPANION"
            setTextColor(Color.parseColor("#7C4DFF"))
            textSize = 11f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(appTitle)

        val sourceBadge = TextView(this).apply {
            text = "YOUTUBE"
            setTextColor(Color.parseColor("#FF5252"))
            textSize = 10f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            visibility = View.GONE
            val bPadH = (6 * density).toInt()
            val bPadV = (2 * density).toInt()
            setPadding(bPadH, bPadV, bPadH, bPadV)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 6 * density
                setColor(Color.parseColor("#33FF5252"))
            }
        }
        panelSourceBadge = sourceBadge
        headerRow.addView(sourceBadge)

        val closeBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(Color.parseColor("#8E92A8"))
            setBackgroundColor(Color.TRANSPARENT)
            val btnSize = (32 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                setMargins((8 * density).toInt(), 0, 0, 0)
            }
            setOnClickListener { dismissQuickPanel() }
        }
        headerRow.addView(closeBtn)
        root.addView(headerRow)

        // Metadata Row: Artwork + Title & Artist
        val metaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val topMargin = (14 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, topMargin, 0, (12 * density).toInt())
            }
        }

        val artSize = (52 * density).toInt()
        val artwork = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(artSize, artSize)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12 * density
                setColor(Color.parseColor("#222533"))
            }
            setImageResource(R.drawable.ic_play)
            setColorFilter(Color.parseColor("#7C4DFF"))
            clipToOutline = true
        }
        panelArtworkView = artwork
        metaRow.addView(artwork)

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val leftMargin = (12 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(leftMargin, 0, 0, 0)
            }
        }

        val titleText = TextView(this).apply {
            text = "Chưa phát media nào"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        panelTitleView = titleText
        textCol.addView(titleText)

        val artistText = TextView(this).apply {
            text = "Mở YouTube hoặc ứng dụng media để đồng bộ"
            setTextColor(Color.parseColor("#8E92A8"))
            textSize = 12f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            val topP = (3 * density).toInt()
            setPadding(0, topP, 0, 0)
        }
        panelArtistView = artistText
        textCol.addView(artistText)
        metaRow.addView(textCol)
        root.addView(metaRow)

        // Progress bar
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (4 * density).toInt()
            ).apply {
                setMargins(0, 0, 0, (14 * density).toInt())
            }
            max = 1000
            progress = 0
            visibility = View.GONE
        }
        panelProgressBar = progressBar
        root.addView(progressBar)

        // Controls Row: Prev, Play/Pause, Next
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val ctrlBtnSize = (44 * density).toInt()
        val playBtnSize = (52 * density).toInt()

        val prevBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_skip_previous)
            setColorFilter(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ctrlBtnSize, ctrlBtnSize).apply {
                setMargins(0, 0, (16 * density).toInt(), 0)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#222533"))
            }
            setOnClickListener {
                HaloApplication.instance.mediaSessionCompanion.skipToPrevious()
            }
        }
        panelPrevButton = prevBtn
        controlsRow.addView(prevBtn)

        val playPauseBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_play)
            setColorFilter(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(playBtnSize, playBtnSize)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#7C4DFF"))
            }
            setOnClickListener {
                val current = HaloApplication.instance.mediaSessionCompanion.activeSessionFlow.value
                if (current.state == MediaCompanionState.ACTIVE) {
                    HaloApplication.instance.mediaSessionCompanion.pause()
                } else {
                    HaloApplication.instance.mediaSessionCompanion.play()
                    if (current.isYouTube) {
                        Toast.makeText(
                            this@PlayItFloatingBubbleService,
                            "Gợi ý: Bấm '🌙 Tắt màn hình' để nghe YouTube không bị dừng!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
        panelPlayPauseButton = playPauseBtn
        controlsRow.addView(playPauseBtn)

        val nextBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_skip_next)
            setColorFilter(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ctrlBtnSize, ctrlBtnSize).apply {
                setMargins((16 * density).toInt(), 0, 0, 0)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#222533"))
            }
            setOnClickListener {
                HaloApplication.instance.mediaSessionCompanion.skipToNext()
            }
        }
        panelNextButton = nextBtn
        controlsRow.addView(nextBtn)
        root.addView(controlsRow)

        // Nút "🌙 Tắt màn hình nghe nhạc"
        val blackScreenBtn = TextView(this).apply {
            text = "🌙 Tắt màn hình nghe nhạc (OLED)"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val bPadH = (16 * density).toInt()
            val bPadV = (10 * density).toInt()
            setPadding(bPadH, bPadV, bPadH, bPadV)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, (14 * density).toInt(), 0, 0)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12 * density
                setColor(Color.parseColor("#7C4DFF"))
            }
            isClickable = true
            setOnClickListener {
                dismissQuickPanel()
                com.halo.player.companion.blackscreen.BlackScreenOverlayService.start(this@PlayItFloatingBubbleService)
            }
        }
        root.addView(blackScreenBtn)

        // Trạng thái Tự động Skip Ads
        val isA11yEnabled = com.halo.player.companion.accessibility.PlayItAccessibilityService.isAccessibilitySettingsEnabled(this)
        val skipAdsBtn = TextView(this).apply {
            val count = com.halo.player.companion.accessibility.PlayItAccessibilityService.skippedAdsCount.value
            text = if (isA11yEnabled) {
                "⚡ Đang tự động Skip quảng cáo ($count)"
            } else {
                "⚠️ Bật tự động Bỏ qua quảng cáo YouTube"
            }
            setTextColor(if (isA11yEnabled) Color.parseColor("#4CAF50") else Color.parseColor("#FFB74D"))
            textSize = 11f
            gravity = Gravity.CENTER
            val sPad = (6 * density).toInt()
            setPadding(0, sPad, 0, sPad)
            isClickable = !isA11yEnabled
            setOnClickListener {
                if (!isA11yEnabled) {
                    val intent = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(intent)
                    Toast.makeText(this@PlayItFloatingBubbleService, "Tìm 'Play It' và BẬT công tắc để tự động bỏ qua quảng cáo!", Toast.LENGTH_LONG).show()
                }
            }
        }
        root.addView(skipAdsBtn)

        // Stop Bubble Button
        val stopBtn = TextView(this).apply {
            text = "✕ Tắt bong bóng"
            setTextColor(Color.parseColor("#8E92A8"))
            textSize = 12f
            gravity = Gravity.CENTER
            val btnPad = (6 * density).toInt()
            setPadding(0, btnPad, 0, 0)
            isClickable = true
            setOnClickListener {
                dismissQuickPanel()
                stopSelf()
            }
        }
        root.addView(stopBtn)

        return root
    }

    private fun updateQuickPanelUi(snapshot: ActiveSessionSnapshot) {
        val root = quickPanelView ?: return

        // Metadata
        val hasTitle = snapshot.metadata.title.isNotBlank()
        panelTitleView?.text = if (hasTitle) snapshot.metadata.title else "Chưa phát media nào"
        panelArtistView?.text = if (snapshot.metadata.artistOrSource.isNotBlank()) {
            snapshot.metadata.artistOrSource
        } else if (hasTitle) {
            snapshot.metadata.sourcePackage
        } else {
            "Mở YouTube hoặc ứng dụng media để đồng bộ"
        }

        // YouTube badge
        if (snapshot.isYouTube) {
            panelSourceBadge?.visibility = View.VISIBLE
        } else {
            panelSourceBadge?.visibility = View.GONE
        }

        // Artwork
        if (snapshot.metadata.artworkBitmap != null) {
            panelArtworkView?.setImageBitmap(snapshot.metadata.artworkBitmap)
            panelArtworkView?.clearColorFilter()
        } else {
            panelArtworkView?.setImageResource(R.drawable.ic_play)
            panelArtworkView?.setColorFilter(Color.parseColor("#7C4DFF"))
        }

        // Progress bar
        val dur = snapshot.metadata.durationMs
        val pos = snapshot.metadata.currentPositionMs
        if (dur > 0) {
            panelProgressBar?.visibility = View.VISIBLE
            panelProgressBar?.progress = ((pos.toDouble() / dur.toDouble()) * 1000).toInt().coerceIn(0, 1000)
        } else {
            panelProgressBar?.visibility = View.GONE
        }

        // Transport controls
        val isPlaying = snapshot.state == MediaCompanionState.ACTIVE
        panelPlayPauseButton?.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)

        val canPlayPause = snapshot.actions.canPlay || snapshot.actions.canPause
        panelPlayPauseButton?.isEnabled = canPlayPause
        panelPlayPauseButton?.alpha = if (canPlayPause) 1.0f else 0.4f

        panelPrevButton?.isEnabled = snapshot.actions.canSkipToPrevious
        panelPrevButton?.alpha = if (snapshot.actions.canSkipToPrevious) 1.0f else 0.4f

        panelNextButton?.isEnabled = snapshot.actions.canSkipToNext
        panelNextButton?.alpha = if (snapshot.actions.canSkipToNext) 1.0f else 0.4f
    }

    private fun dismissQuickPanel() {
        val wm = windowManager ?: return
        val panel = quickPanelView ?: return
        try {
            wm.removeView(panel)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        quickPanelView = null
        panelTitleView = null
        panelArtistView = null
        panelSourceBadge = null
        panelArtworkView = null
        panelProgressBar = null
        panelPrevButton = null
        panelPlayPauseButton = null
        panelNextButton = null
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val bubble = bubbleView ?: return
        val params = bubbleParams ?: return
        clampPosition(params)
        if (edgeSnappingEnabled) {
            snapToNearestEdge(params, bubble)
        } else {
            windowManager?.updateViewLayout(bubble, params)
        }
        dismissQuickPanel()
    }

    override fun onDestroy() {
        dismissQuickPanel()
        if (bubbleView != null && windowManager != null) {
            try {
                windowManager?.removeView(bubbleView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            bubbleView = null
        }
        _isBubbleShowing.value = false
        serviceScope.cancel()
        super.onDestroy()
    }
}
