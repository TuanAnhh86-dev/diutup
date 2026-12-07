package com.halo.player.overlay

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.transform.CircleCropTransformation
import coil.transform.RoundedCornersTransformation
import com.halo.player.playback.service.HaloPlaybackService
import com.halo.player.R
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.OverlayDisplayMode
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.repository.PlaybackRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.sin

/**
 * Displays either a Top Origin Island capsule (auto-appearing when leaving the app to Home
 * or another app, expandable into an interactive playback card) or a classic draggable
 * floating control bubble, powered purely by Android's `SYSTEM_ALERT_WINDOW` permission.
 */
@AndroidEntryPoint
class PlayItFloatingBubbleService : Service() {

    @Inject
    lateinit var playbackRepository: PlaybackRepository

    @Inject
    lateinit var preferences: HaloPreferences

    @Inject
    lateinit var imageLoader: ImageLoader

    @Inject
    lateinit var appVisibilityTracker: AppVisibilityTracker

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    // Shared / active state
    private var currentMode: OverlayDisplayMode = OverlayDisplayMode.ORIGIN_ISLAND
    private var currentTopOffsetDp: Int = 6
    private var onlyInBackground: Boolean = true
    private var isAppInForeground: Boolean = true
    private var lastPreviewTriggerMs: Long = 0L
    private var isExpanded: Boolean = false
    private var currentDynamicAccent: Int = COLOR_ACCENT
    private var lastAppliedAccent: Int = 0
    private var lastAppliedPlaying: Boolean? = null
    private var lastLoadedArtwork: String? = null
    private var latestPlaybackState: PlaybackState = PlaybackState()

    // Classic Bubble views
    private var collapsedBubble: FrameLayout? = null
    private var bubbleStrokeDrawable: GradientDrawable? = null
    private var bubbleArtworkView: ImageView? = null

    // Origin Island Pill views
    private var collapsedIslandPill: LinearLayout? = null
    private var islandPillDrawable: GradientDrawable? = null
    private var islandPillArtworkView: ImageView? = null
    private var islandPillTitleView: SmoothMarqueeTextView? = null
    private var islandEqualizerView: IslandEqualizerView? = null

    // Shared Expanded Card views
    private var expandedPanel: LinearLayout? = null
    private var expandedCardDrawable: GradientDrawable? = null
    private var panelArtworkView: ImageView? = null
    private var titleView: TextView? = null
    private var artistView: TextView? = null
    private var progressBarView: ProgressBar? = null
    private var progressFillDrawable: GradientDrawable? = null
    private var elapsedTimeView: TextView? = null
    private var totalTimeView: TextView? = null
    private var playPauseButton: ImageButton? = null
    private var playPauseBgDrawable: GradientDrawable? = null

    private val previewTimeoutRunnable = Runnable {
        updateOverlayVisibilityAndLayout()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        initOverlayViews()
        observePreferencesAndState()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val state = playbackRepository.playbackState.value
        val keepAlive = state.currentTrack != null && (state.isPlaying || state.isBuffering)
        if (!keepAlive) {
            stopSelf()
        } else {
            updateOverlayVisibilityAndLayout()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initOverlayViews() {
        val wm = windowManager ?: return

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(currentTopOffsetDp)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        layoutParams = params

        val container = FrameLayout(this)
        container.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE && isExpanded) {
                setExpanded(false)
                true
            } else {
                false
            }
        }

        val islandPill = buildOriginIslandPillView()
        val bubble = buildClassicBubbleView(container)
        val panel = buildExpandedIslandCardView()

        collapsedIslandPill = islandPill
        collapsedBubble = bubble
        expandedPanel = panel
        rootContainer = container

        container.addView(islandPill)
        container.addView(bubble)
        container.addView(panel)

        applyModeWindowParams(wm, container, params, forceResetPosition = true)

        try {
            wm.addView(container, params)
            updateOverlayVisibilityAndLayout()
        } catch (_: Exception) {
            stopSelf()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOriginIslandPillView(): LinearLayout {
        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(COLOR_ISLAND_BLACK)
            setStroke(dp(1), COLOR_ISLAND_BORDER_IDLE)
        }
        islandPillDrawable = pillBg

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            elevation = dp(12).toFloat()
            setPadding(dp(7), dp(5), dp(10), dp(5))
            minimumWidth = dp(168)
        }

        val artHolder = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_ART_PLACEHOLDER_BG)
            }
            clipToOutline = true
        }
        val artView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        islandPillArtworkView = artView
        artHolder.addView(artView, FrameLayout.LayoutParams(dp(24), dp(24)))
        pill.addView(artHolder, LinearLayout.LayoutParams(dp(24), dp(24)))

        val titleView = SmoothMarqueeTextView(this).apply {
            setTitleText("Play It")
            setPadding(dp(8), 0, dp(8), 0)
        }
        islandPillTitleView = titleView
        pill.addView(
            titleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        )

        val eqView = IslandEqualizerView(this).apply {
            setAccentColor(COLOR_ACCENT)
        }
        islandEqualizerView = eqView
        pill.addView(eqView, LinearLayout.LayoutParams(dp(18), dp(14)))

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startRawY = 0
        var dragged = false
        var downTimeMs = 0L
        var lastTapUpMs = 0L
        var pendingSingleTapRunnable: Runnable? = null

        pill.setOnTouchListener { v, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            val container = rootContainer ?: return@setOnTouchListener false
            val params = layoutParams ?: return@setOnTouchListener false

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startRawY = params.y
                    dragged = false
                    downTimeMs = System.currentTimeMillis()
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragged = true
                        pendingSingleTapRunnable?.let { mainHandler.removeCallbacks(it) }
                        pendingSingleTapRunnable = null
                    }
                    if (dragged) {
                        val nextY = (startRawY + dy.toInt()).coerceIn(0, dp(96))
                        params.y = nextY
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                    if (!dragged) {
                        val now = System.currentTimeMillis()
                        val heldMs = now - downTimeMs
                        if (heldMs > 360L) {
                            pendingSingleTapRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingSingleTapRunnable = null
                            lastTapUpMs = 0L
                            openMainApp()
                        } else if (now - lastTapUpMs < 240L) {
                            pendingSingleTapRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingSingleTapRunnable = null
                            lastTapUpMs = 0L
                            openMainApp()
                        } else {
                            lastTapUpMs = now
                            val action = Runnable {
                                pendingSingleTapRunnable = null
                                setExpanded(true)
                            }
                            pendingSingleTapRunnable = action
                            mainHandler.postDelayed(action, 200L)
                        }
                    } else {
                        val savedDp = (params.y / resources.displayMetrics.density).toInt().coerceIn(0, 48)
                        currentTopOffsetDp = savedDp
                        serviceScope.launch { preferences.setIslandTopOffsetDp(savedDp) }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(90L).start()
                    true
                }
                else -> false
            }
        }

        return pill
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildClassicBubbleView(container: FrameLayout): FrameLayout {
        val bubbleSize = dp(56)
        val bubbleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_BUBBLE_BG)
            setStroke(dp(2), COLOR_ACCENT_DIM)
        }
        bubbleStrokeDrawable = bubbleBg

        val bubble = FrameLayout(this).apply {
            background = bubbleBg
            elevation = dp(10).toFloat()
            layoutParams = FrameLayout.LayoutParams(bubbleSize, bubbleSize)
        }
        val artworkImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        bubble.addView(artworkImg, FrameLayout.LayoutParams(bubbleSize, bubbleSize))
        bubbleArtworkView = artworkImg

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            val wm = windowManager ?: return@setOnTouchListener false
            val params = layoutParams ?: return@setOnTouchListener false
            val screenWidth = getScreenBounds(wm).first

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                    }
                    if (moved) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        setExpanded(true)
                    } else {
                        val snapX = if (params.x + bubbleSize / 2 >= screenWidth / 2) {
                            screenWidth - bubbleSize - dp(8)
                        } else {
                            dp(8)
                        }
                        params.x = snapX
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                else -> false
            }
        }

        return bubble
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildExpandedIslandCardView(): LinearLayout {
        val wm = windowManager
        val screenWidth = if (wm != null) getScreenBounds(wm).first else dp(360)
        val cardWidth = minOf(screenWidth - dp(24), dp(356))

        val cardBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(COLOR_ISLAND_CARD_BG)
            setStroke(dp(1), COLOR_GLASS_BORDER)
        }
        expandedCardDrawable = cardBg

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = cardBg
            setPadding(dp(16), dp(14), dp(14), dp(14))
            elevation = dp(16).toFloat()
            layoutParams = FrameLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val artContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(COLOR_ART_PLACEHOLDER_BG)
            }
            clipToOutline = true
        }
        val smallArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
            setPadding(dp(11), dp(11), dp(11), dp(11))
        }
        panelArtworkView = smallArt
        artContainer.addView(smallArt, FrameLayout.LayoutParams(dp(52), dp(52)))
        artContainer.setOnClickListener { openMainApp() }
        topRow.addView(artContainer, LinearLayout.LayoutParams(dp(52), dp(52)))

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            setOnClickListener { openMainApp() }
        }
        val titleTv = TextView(this).apply {
            text = "Play It"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val artistTv = TextView(this).apply {
            text = "Chạm để mở trình phát"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleView = titleTv
        artistView = artistTv
        textCol.addView(titleTv)
        textCol.addView(artistTv)
        topRow.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val openAppBtn = TextView(this).apply {
            text = "Mở"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#24FFFFFF"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { openMainApp() }
        }
        val collapseBtn = createIconButton(R.drawable.ic_collapse, "Thu gọn", COLOR_TEXT_SECONDARY) {
            setExpanded(false)
        }
        val closeBtn = createIconButton(R.drawable.ic_close, "Tắt phát", COLOR_TEXT_SECONDARY) {
            setExpanded(false)
            playbackRepository.stop()
            runCatching {
                startService(
                    Intent(this, HaloPlaybackService::class.java).apply {
                        action = HaloPlaybackService.ACTION_STOP_AND_CLOSE
                    }
                )
            }
            stopSelf()
        }
        val openParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(4) }
        topRow.addView(openAppBtn, openParams)
        topRow.addView(collapseBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        topRow.addView(closeBtn, LinearLayout.LayoutParams(dp(28), dp(28)))
        panel.addView(topRow)

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressDrawable = buildRoundedProgressDrawable()
        }
        progressBarView = progress
        val progressParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(4)
        ).apply {
            topMargin = dp(12)
            bottomMargin = dp(4)
        }
        panel.addView(progress, progressParams)

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val elapsedTv = TextView(this).apply {
            text = "00:00"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        val totalTv = TextView(this).apply {
            text = "00:00"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.END
        }
        elapsedTimeView = elapsedTv
        totalTimeView = totalTv
        timeRow.addView(elapsedTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        timeRow.addView(totalTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(timeRow)

        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }

        val prevBtn = createIconButton(R.drawable.ic_skip_previous, "Bài trước", Color.WHITE) {
            playbackRepository.playPrevious()
        }
        val playBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_ACCENT)
        }
        playPauseBgDrawable = playBg
        val toggleBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_play)
            setColorFilter(Color.BLACK)
            background = playBg
            elevation = dp(4).toFloat()
            contentDescription = "Phát hoặc tạm dừng"
            setOnClickListener { playbackRepository.togglePlayPause() }
        }
        playPauseButton = toggleBtn
        val nextBtn = createIconButton(R.drawable.ic_skip_next, "Tiếp theo", Color.WHITE) {
            playbackRepository.playNext()
        }

        val sideBtnSize = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(16)
            marginEnd = dp(16)
        }
        val centerBtnSize = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
            marginStart = dp(10)
            marginEnd = dp(10)
        }
        controlsRow.addView(prevBtn, sideBtnSize)
        controlsRow.addView(toggleBtn, centerBtnSize)
        controlsRow.addView(nextBtn, sideBtnSize)
        panel.addView(controlsRow)

        // Swipe up on expanded card collapses back into Origin Island pill
        var swipeStartY = 0f
        panel.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeStartY = event.rawY
                    false
                }
                MotionEvent.ACTION_UP -> {
                    if (event.rawY - swipeStartY < -dp(32)) {
                        setExpanded(false)
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        return panel
    }

    private fun buildRoundedProgressDrawable(): LayerDrawable {
        val radius = dp(2).toFloat()
        val track = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(COLOR_PROGRESS_TRACK)
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(COLOR_ACCENT)
        }
        progressFillDrawable = fill
        val clip = ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(track, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    private fun createIconButton(
        iconRes: Int,
        desc: String,
        tintColor: Int,
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(this).apply {
            setImageResource(iconRes)
            background = null
            setColorFilter(tintColor)
            contentDescription = desc
            setOnClickListener { onClick() }
        }
    }

    private fun applyModeWindowParams(
        wm: WindowManager,
        container: FrameLayout,
        params: WindowManager.LayoutParams,
        forceResetPosition: Boolean = false
    ) {
        if (currentMode == OverlayDisplayMode.ORIGIN_ISLAND) {
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.x = 0
            params.y = dp(currentTopOffsetDp)
        } else if (forceResetPosition) {
            val bounds = getScreenBounds(wm)
            params.gravity = Gravity.TOP or Gravity.START
            params.x = dp(12)
            params.y = (bounds.second * 0.28f).toInt()
        } else if (params.gravity == (Gravity.TOP or Gravity.CENTER_HORIZONTAL)) {
            val bounds = getScreenBounds(wm)
            params.gravity = Gravity.TOP or Gravity.START
            params.x = dp(12)
            params.y = (bounds.second * 0.28f).toInt()
        }
        if (container.isAttachedToWindow) {
            runCatching { wm.updateViewLayout(container, params) }
        }
    }

    private fun setExpanded(expanded: Boolean) {
        if (isExpanded == expanded) return
        isExpanded = expanded

        rootContainer?.let { container ->
            val transition = TransitionSet()
                .addTransition(ChangeBounds().setDuration(220))
                .addTransition(Fade().setDuration(170))
            runCatching { TransitionManager.beginDelayedTransition(container, transition) }
        }

        updateOverlayVisibilityAndLayout()
    }

    private fun updateOverlayVisibilityAndLayout() {
        val container = rootContainer ?: return
        val wm = windowManager ?: return
        val params = layoutParams ?: return

        val inPreviewWindow = (System.currentTimeMillis() - lastPreviewTriggerMs) < PREVIEW_DURATION_MS
        val hasTrack = latestPlaybackState.currentTrack != null
        val shouldShow = when (currentMode) {
            OverlayDisplayMode.ORIGIN_ISLAND -> {
                inPreviewWindow || (hasTrack && (!onlyInBackground || !isAppInForeground))
            }
            OverlayDisplayMode.BUBBLE -> true
        }

        if (!shouldShow) {
            if (isExpanded) isExpanded = false
            container.visibility = View.GONE
            islandEqualizerView?.setPlaying(false)
            return
        }

        container.visibility = View.VISIBLE
        if (isExpanded) {
            collapsedIslandPill?.visibility = View.GONE
            collapsedBubble?.visibility = View.GONE
            expandedPanel?.visibility = View.VISIBLE
            islandEqualizerView?.setPlaying(false)
            if (currentMode == OverlayDisplayMode.BUBBLE) {
                val bounds = getScreenBounds(wm)
                val maxX = (bounds.first - dp(356)).coerceAtLeast(dp(8))
                if (params.x > maxX) params.x = maxX
            } else {
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.x = 0
                params.y = dp(currentTopOffsetDp)
            }
        } else {
            expandedPanel?.visibility = View.GONE
            if (currentMode == OverlayDisplayMode.ORIGIN_ISLAND) {
                collapsedBubble?.visibility = View.GONE
                collapsedIslandPill?.visibility = View.VISIBLE
                islandEqualizerView?.setPlaying(latestPlaybackState.isPlaying)
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.x = 0
                params.y = dp(currentTopOffsetDp)
            } else {
                collapsedIslandPill?.visibility = View.GONE
                collapsedBubble?.visibility = View.VISIBLE
                islandEqualizerView?.setPlaying(false)
            }
        }

        if (container.isAttachedToWindow) {
            runCatching { wm.updateViewLayout(container, params) }
        }
    }

    private fun openMainApp() {
        val launchIntent = HaloPlaybackService.buildSessionActivityIntent(this)
        val optionsBundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
                .toBundle()
        } else {
            null
        }
        val pi = PendingIntent.getActivity(
            this,
            HaloPlaybackService.NOTIFICATION_ID + 1,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sent = runCatching {
            if (optionsBundle != null) {
                pi.send(this, 0, null, null, null, null, optionsBundle)
            } else {
                pi.send()
            }
        }.isSuccess
        if (!sent) {
            runCatching {
                if (optionsBundle != null) {
                    startActivity(launchIntent, optionsBundle)
                } else {
                    startActivity(launchIntent)
                }
            }
        }
        setExpanded(false)
    }

    private fun observePreferencesAndState() {
        serviceScope.launch {
            playbackRepository.playbackState.collectLatest { state ->
                val trackChanged = latestPlaybackState.currentTrack?.id != state.currentTrack?.id
                latestPlaybackState = state
                updateQuickPanelUi(state)
                if (trackChanged) {
                    updateOverlayVisibilityAndLayout()
                }
            }
        }

        serviceScope.launch {
            combine(
                preferences.overlayDisplayModeFlow,
                preferences.islandTopOffsetDpFlow,
                preferences.islandOnlyInBackgroundFlow,
                appVisibilityTracker.isAppInForeground,
                appVisibilityTracker.previewTriggerAtMs
            ) { mode, topOffsetDp, onlyBg, inFg, previewMs ->
                OverlayConfigSnapshot(mode, topOffsetDp, onlyBg, inFg, previewMs)
            }.collectLatest { cfg ->
                val modeChanged = currentMode != cfg.mode
                currentMode = cfg.mode
                currentTopOffsetDp = cfg.topOffsetDp
                onlyInBackground = cfg.onlyInBackground
                isAppInForeground = cfg.isAppInForeground

                if (cfg.previewTriggerAtMs > lastPreviewTriggerMs) {
                    lastPreviewTriggerMs = cfg.previewTriggerAtMs
                    mainHandler.removeCallbacks(previewTimeoutRunnable)
                    mainHandler.postDelayed(previewTimeoutRunnable, PREVIEW_DURATION_MS + 60L)
                }

                val wm = windowManager
                val container = rootContainer
                val params = layoutParams
                if (wm != null && container != null && params != null) {
                    applyModeWindowParams(wm, container, params, forceResetPosition = modeChanged)
                }
                updateOverlayVisibilityAndLayout()
            }
        }
    }

    private fun updateQuickPanelUi(state: PlaybackState) {
        val track = state.currentTrack
        val displayTitle = track?.title ?: "Play It"
        islandPillTitleView?.setTitleText(displayTitle)
        if (titleView?.text?.toString() != displayTitle) {
            titleView?.text = displayTitle
        }
        val displayArtist = track?.artist ?: "Sẵn sàng phát nhạc"
        if (artistView?.text?.toString() != displayArtist) {
            artistView?.text = displayArtist
        }

        if (lastAppliedPlaying != state.isPlaying) {
            playPauseButton?.setImageResource(
                if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            )
        }

        val progress = if (state.durationMs > 0L) {
            ((state.currentPositionMs * 1000L) / state.durationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        progressBarView?.progress = progress
        elapsedTimeView?.text = formatMmSs(state.currentPositionMs)
        totalTimeView?.text = formatMmSs(state.durationMs)

        islandEqualizerView?.setPlaying(
            state.isPlaying && !isExpanded && currentMode == OverlayDisplayMode.ORIGIN_ISLAND &&
                rootContainer?.visibility == View.VISIBLE
        )

        if (lastAppliedAccent != currentDynamicAccent || lastAppliedPlaying != state.isPlaying) {
            lastAppliedAccent = currentDynamicAccent
            lastAppliedPlaying = state.isPlaying
            applyAccentTint(currentDynamicAccent, isPlaying = state.isPlaying)
        }

        val artwork = track?.artworkUri
        if (artwork != lastLoadedArtwork) {
            lastLoadedArtwork = artwork
            loadBubbleArtwork(artwork)
        }
    }

    private fun applyAccentTint(accentColor: Int, isPlaying: Boolean) {
        val activeBorder = Color.argb(
            if (isPlaying) 140 else 56,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        islandPillDrawable?.setStroke(dp(1), activeBorder)
        expandedCardDrawable?.setStroke(dp(1), activeBorder)
        bubbleStrokeDrawable?.setStroke(
            if (isPlaying) dp(3) else dp(2),
            if (isPlaying) accentColor else COLOR_ACCENT_DIM
        )
        islandEqualizerView?.setAccentColor(accentColor)
        progressFillDrawable?.setColor(accentColor)
        playPauseBgDrawable?.setColor(Color.WHITE)
    }

    private fun loadBubbleArtwork(uri: String?) {
        if (uri.isNullOrBlank()) {
            currentDynamicAccent = COLOR_ACCENT
            applyAccentTint(currentDynamicAccent, latestPlaybackState.isPlaying)
            setDefaultMusicNoteIcon()
            return
        }

        val pillReq = ImageRequest.Builder(this)
            .data(uri)
            .size(96, 96)
            .transformations(CircleCropTransformation())
            .target(
                onSuccess = { drawable ->
                    islandPillArtworkView?.apply {
                        clearColorFilter()
                        setPadding(0, 0, 0, 0)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                    bubbleArtworkView?.apply {
                        clearColorFilter()
                        setPadding(0, 0, 0, 0)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                },
                onError = {
                    setDefaultPillIconOnly()
                    setDefaultBubbleIconOnly()
                }
            )
            .build()
        imageLoader.enqueue(pillReq)

        val panelReq = ImageRequest.Builder(this)
            .data(uri)
            .size(160, 160)
            .allowHardware(false)
            .transformations(RoundedCornersTransformation(dp(14).toFloat()))
            .target(
                onSuccess = { drawable ->
                    panelArtworkView?.apply {
                        clearColorFilter()
                        setPadding(0, 0, 0, 0)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                    (drawable as? BitmapDrawable)?.bitmap?.let { extractPaletteAccent(it) }
                },
                onError = { setDefaultPanelIconOnly() }
            )
            .build()
        imageLoader.enqueue(panelReq)
    }

    private fun extractPaletteAccent(bitmap: Bitmap) {
        Palette.from(bitmap).generate { palette ->
            val picked = palette?.getVibrantColor(0)?.takeIf { it != 0 }
                ?: palette?.getLightVibrantColor(0)?.takeIf { it != 0 }
                ?: palette?.getDominantColor(COLOR_ACCENT)
                ?: COLOR_ACCENT
            currentDynamicAccent = picked
            applyAccentTint(picked, latestPlaybackState.isPlaying)
        }
    }

    private fun setDefaultMusicNoteIcon() {
        setDefaultPillIconOnly()
        setDefaultBubbleIconOnly()
        setDefaultPanelIconOnly()
    }

    private fun setDefaultPillIconOnly() {
        islandPillArtworkView?.apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
        }
    }

    private fun setDefaultBubbleIconOnly() {
        bubbleArtworkView?.apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
        }
    }

    private fun setDefaultPanelIconOnly() {
        panelArtworkView?.apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
        }
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    private fun getScreenBounds(wm: WindowManager): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    override fun onDestroy() {
        _isRunning.value = false
        mainHandler.removeCallbacks(previewTimeoutRunnable)
        islandEqualizerView?.setPlaying(false)
        islandPillTitleView?.stopScrolling()
        serviceScope.cancel()
        val wm = windowManager
        val container = rootContainer
        if (wm != null && container != null && container.isAttachedToWindow) {
            runCatching { wm.removeViewImmediate(container) }
        }
        rootContainer = null
        windowManager = null
        super.onDestroy()
    }

    private data class OverlayConfigSnapshot(
        val mode: OverlayDisplayMode,
        val topOffsetDp: Int,
        val onlyInBackground: Boolean,
        val isAppInForeground: Boolean,
        val previewTriggerAtMs: Long
    )

    companion object {
        private const val PREVIEW_DURATION_MS = 4500L

        private val COLOR_ACCENT = Color.parseColor("#FF1DB954")
        private val COLOR_ACCENT_DIM = Color.parseColor("#661DB954")
        private val COLOR_BUBBLE_BG = Color.parseColor("#FF141620")
        private val COLOR_ISLAND_BLACK = Color.parseColor("#F507080B")
        private val COLOR_ISLAND_CARD_BG = Color.parseColor("#F50B0C11")
        private val COLOR_ISLAND_BORDER_IDLE = Color.parseColor("#38FFFFFF")
        private val COLOR_GLASS_BORDER = Color.parseColor("#2AFFFFFF")
        private val COLOR_ART_PLACEHOLDER_BG = Color.parseColor("#FF20232E")
        private val COLOR_PROGRESS_TRACK = Color.parseColor("#28FFFFFF")
        private val COLOR_TEXT_SECONDARY = Color.parseColor("#FFB4B7C5")

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, PlayItFloatingBubbleService::class.java)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PlayItFloatingBubbleService::class.java)
            runCatching { context.stopService(intent) }
            _isRunning.value = false
        }
    }
}

/**
 * High-refresh Choreographer-driven marquee text view for the compact Origin Island capsule.
 * Never resets on unrelated 500ms progress ticks and applies soft horizontal fade edges while scrolling.
 */
private class SmoothMarqueeTextView(context: Context) : View(context), Choreographer.FrameCallback {

    private val density = resources.displayMetrics.density
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            12f,
            resources.displayMetrics
        )
        typeface = Typeface.DEFAULT_BOLD
    }

    private var currentTitle: String = ""
    private var textWidth: Float = 0f
    private var scrollOffsetPx: Float = 0f
    private var initialHoldSec: Float = INITIAL_HOLD_SEC
    private var lastFrameNanos: Long = 0L
    private var isTicking: Boolean = false
    private var fadeShader: LinearGradient? = null

    private val gapPx: Float = 36f * density
    private val speedPxPerSec: Float = 34f * density
    private val maxDesiredWidthPx: Int = (156f * density).toInt()

    fun setTitleText(newTitle: String) {
        if (newTitle == currentTitle) return
        currentTitle = newTitle
        textWidth = textPaint.measureText(newTitle)
        scrollOffsetPx = 0f
        initialHoldSec = INITIAL_HOLD_SEC
        lastFrameNanos = 0L
        requestLayout()
        updateFadeShader()
        updateTickerState()
        invalidate()
    }

    fun stopScrolling() {
        if (isTicking) {
            isTicking = false
            Choreographer.getInstance().removeFrameCallback(this)
        }
        lastFrameNanos = 0L
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val fm = textPaint.fontMetrics
        val textHeight = kotlin.math.ceil((fm.descent - fm.ascent).toDouble()).toInt()
        val desiredW = (textWidth.toInt() + paddingLeft + paddingRight)
            .coerceAtLeast((56f * density).toInt())
            .coerceAtMost(maxDesiredWidthPx)
        val desiredH = textHeight + paddingTop + paddingBottom
        setMeasuredDimension(
            resolveSize(desiredW, widthMeasureSpec),
            resolveSize(desiredH, heightMeasureSpec)
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateFadeShader()
        updateTickerState()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateTickerState()
    }

    override fun onDetachedFromWindow() {
        stopScrolling()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateTickerState()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateTickerState()
    }

    private fun availableWidth(): Float {
        return (width - paddingLeft - paddingRight).toFloat().coerceAtLeast(0f)
    }

    private fun needsScroll(): Boolean {
        val avail = availableWidth()
        return avail > 0f && textWidth > avail + 1.5f
    }

    private fun updateFadeShader() {
        val avail = availableWidth()
        if (width <= 0 || !needsScroll()) {
            fadeShader = null
            textPaint.shader = null
            return
        }
        val fadeWidth = (9f * density).coerceAtMost(avail * 0.2f)
        val leftStart = (paddingLeft.toFloat() / width).coerceIn(0f, 0.45f)
        val leftEnd = ((paddingLeft + fadeWidth) / width).coerceIn(leftStart + 0.001f, 0.48f)
        val rightStart = ((width - paddingRight - fadeWidth) / width).coerceIn(0.52f, 0.999f)
        val rightEnd = ((width - paddingRight).toFloat() / width).coerceIn(rightStart + 0.001f, 1f)

        fadeShader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            0f,
            intArrayOf(
                0x00FFFFFF,
                Color.WHITE,
                Color.WHITE,
                0x00FFFFFF
            ),
            floatArrayOf(leftStart, leftEnd, rightStart, rightEnd),
            Shader.TileMode.CLAMP
        )
    }

    private fun updateTickerState() {
        val shouldRun = isAttachedToWindow && isShown && windowVisibility == VISIBLE && needsScroll()
        if (shouldRun && !isTicking) {
            isTicking = true
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        } else if (!shouldRun && isTicking) {
            stopScrolling()
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isTicking || !isAttachedToWindow || !isShown || !needsScroll()) {
            stopScrolling()
            return
        }

        if (lastFrameNanos > 0L) {
            val dtSec = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            if (initialHoldSec > 0f) {
                initialHoldSec = (initialHoldSec - dtSec).coerceAtLeast(0f)
            } else {
                val loopSpan = textWidth + gapPx
                scrollOffsetPx += speedPxPerSec * dtSec
                if (scrollOffsetPx >= loopSpan) {
                    scrollOffsetPx %= loopSpan
                }
                invalidate()
            }
        }
        lastFrameNanos = frameTimeNanos
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val avail = availableWidth()
        if (avail <= 0f || currentTitle.isEmpty()) return

        val fm = textPaint.fontMetrics
        val baseline = (height - fm.ascent - fm.descent) / 2f

        canvas.save()
        canvas.clipRect(paddingLeft, 0, width - paddingRight, height)

        if (!needsScroll()) {
            textPaint.shader = null
            canvas.drawText(currentTitle, paddingLeft.toFloat(), baseline, textPaint)
        } else {
            textPaint.shader = fadeShader
            val loopSpan = textWidth + gapPx
            val x1 = paddingLeft - scrollOffsetPx
            canvas.drawText(currentTitle, x1, baseline, textPaint)
            val x2 = x1 + loopSpan
            if (x2 < width - paddingRight) {
                canvas.drawText(currentTitle, x2, baseline, textPaint)
            }
        }

        canvas.restore()
    }

    companion object {
        private const val INITIAL_HOLD_SEC = 0.65f
    }
}

/**
 * Lightweight 4-bar equalizer animation rendered on the compact Origin Island capsule.
 */
private class IslandEqualizerView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF1DB954")
    }
    private val rect = RectF()
    private var playing = false
    private var phase = 0f

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!playing) return
            phase += 0.35f
            invalidate()
            postDelayed(this, 50L)
        }
    }

    fun setAccentColor(color: Int) {
        paint.color = color
        invalidate()
    }

    fun setPlaying(isPlaying: Boolean) {
        if (playing == isPlaying) return
        playing = isPlaying
        removeCallbacks(tickRunnable)
        if (isPlaying) {
            post(tickRunnable)
        } else {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val barCount = 4
        val gap = w * 0.14f
        val barWidth = (w - gap * (barCount - 1)) / barCount
        val radius = barWidth / 2f

        for (i in 0 until barCount) {
            val fraction = if (playing) {
                val wave = (sin((phase + i * 1.3f).toDouble()).toFloat() + 1f) * 0.5f
                0.28f + wave * 0.72f
            } else {
                when (i) {
                    0 -> 0.40f
                    1 -> 0.75f
                    2 -> 0.55f
                    else -> 0.35f
                }
            }
            val barH = (h * fraction).coerceAtLeast(barWidth)
            val left = i * (barWidth + gap)
            val top = (h - barH) / 2f
            rect.set(left, top, left + barWidth, top + barH)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
