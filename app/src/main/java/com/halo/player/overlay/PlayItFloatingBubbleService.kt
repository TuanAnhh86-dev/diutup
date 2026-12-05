package com.halo.player.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import coil.ImageLoader
import coil.request.ImageRequest
import coil.transform.CircleCropTransformation
import coil.transform.RoundedCornersTransformation
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.repository.PlaybackRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

@AndroidEntryPoint
class PlayItFloatingBubbleService : Service() {

    @Inject
    lateinit var playbackRepository: PlaybackRepository

    @Inject
    lateinit var preferences: HaloPreferences

    @Inject
    lateinit var imageLoader: ImageLoader

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var collapsedBubble: FrameLayout? = null
    private var bubbleStrokeDrawable: GradientDrawable? = null
    private var expandedPanel: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var bubbleArtworkView: ImageView? = null
    private var panelArtworkView: ImageView? = null
    private var titleView: TextView? = null
    private var artistView: TextView? = null
    private var progressBarView: ProgressBar? = null
    private var playPauseButton: ImageButton? = null

    private var lastLoadedArtwork: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        initOverlayViews()
        observePlaybackState()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initOverlayViews() {
        val wm = windowManager ?: return
        val screenBounds = getScreenBounds(wm)
        val screenWidth = screenBounds.first

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = (screenBounds.second * 0.28f).toInt()
        }
        layoutParams = params

        val container = FrameLayout(this)

        // 1. Bong bóng thu gọn với viền phát sáng #7C4DFF khi phát nhạc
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
        }
        val artworkImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        bubble.addView(artworkImg, FrameLayout.LayoutParams(bubbleSize, bubbleSize))
        bubbleArtworkView = artworkImg

        // 2. Bảng điều khiển mở rộng chuẩn frosted glass tối
        val panel = buildQuickPanelView()

        container.addView(bubble, FrameLayout.LayoutParams(bubbleSize, bubbleSize))
        container.addView(panel)

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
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

        collapsedBubble = bubble
        expandedPanel = panel
        rootContainer = container

        try {
            wm.addView(container, params)
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun buildQuickPanelView(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(COLOR_GLASS_BG)
                setStroke(dp(1), COLOR_GLASS_BORDER)
            }
            setPadding(dp(16), dp(14), dp(14), dp(14))
            elevation = dp(14).toFloat()
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val artContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(COLOR_ART_PLACEHOLDER_BG)
            }
            clipToOutline = true
        }
        val smallArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        panelArtworkView = smallArt
        artContainer.addView(smallArt, FrameLayout.LayoutParams(dp(48), dp(48)))
        artContainer.setOnClickListener { openMainApp() }
        topRow.addView(artContainer, LinearLayout.LayoutParams(dp(48), dp(48)))

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            setOnClickListener { openMainApp() }
        }
        val titleTv = TextView(this).apply {
            text = "Play It"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val artistTv = TextView(this).apply {
            text = "Sẵn sàng phát nhạc"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleView = titleTv
        artistView = artistTv
        textCol.addView(titleTv)
        textCol.addView(artistTv)
        topRow.addView(textCol, LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT))

        val collapseBtn = createIconButton(R.drawable.ic_collapse, "Thu gọn", COLOR_TEXT_SECONDARY) {
            setExpanded(false)
        }
        val closeBtn = createIconButton(R.drawable.ic_close, "Đóng cửa sổ nổi", COLOR_TEXT_SECONDARY) {
            serviceScope.launch { preferences.setFloatingBubbleEnabled(false) }
            stopSelf()
        }
        topRow.addView(collapseBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        topRow.addView(closeBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        panel.addView(topRow)

        // Thanh tiến trình mảnh bo tròn màu #7C4DFF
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
            bottomMargin = dp(12)
        }
        panel.addView(progress, progressParams)

        // Cụm điều khiển duy nhất 3 nút chuẩn: [Previous], [Play/Pause], [Next]
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val prevBtn = createIconButton(R.drawable.ic_skip_previous, "Bài trước", Color.WHITE) {
            playbackRepository.playPrevious()
        }
        val toggleBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_play)
            setColorFilter(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_ACCENT)
            }
            elevation = dp(4).toFloat()
            contentDescription = "Phát hoặc tạm dừng"
            setOnClickListener { playbackRepository.togglePlayPause() }
        }
        playPauseButton = toggleBtn
        val nextBtn = createIconButton(R.drawable.ic_skip_next, "Tiếp theo", Color.WHITE) {
            playbackRepository.playNext()
        }

        val sideBtnSize = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
        }
        val centerBtnSize = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
            marginStart = dp(8)
            marginEnd = dp(8)
        }
        controlsRow.addView(prevBtn, sideBtnSize)
        controlsRow.addView(toggleBtn, centerBtnSize)
        controlsRow.addView(nextBtn, sideBtnSize)
        panel.addView(controlsRow)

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

    private fun setExpanded(expanded: Boolean) {
        collapsedBubble?.visibility = if (expanded) View.GONE else View.VISIBLE
        expandedPanel?.visibility = if (expanded) View.VISIBLE else View.GONE
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        if (expanded) {
            val bounds = getScreenBounds(wm)
            val maxX = (bounds.first - dp(296)).coerceAtLeast(dp(8))
            if (params.x > maxX) params.x = maxX
        }
        runCatching { wm.updateViewLayout(container, params) }
    }

    private fun openMainApp() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        runCatching { startActivity(launchIntent) }
        setExpanded(false)
    }

    private fun observePlaybackState() {
        serviceScope.launch {
            playbackRepository.playbackState.collectLatest { state ->
                updateQuickPanelUi(state)
            }
        }
    }

    private fun updateQuickPanelUi(state: PlaybackState) {
        val track = state.currentTrack
        titleView?.text = track?.title ?: "Play It"
        artistView?.text = track?.artist ?: "Sẵn sàng phát nhạc"
        playPauseButton?.setImageResource(
            if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )

        val progress = if (state.durationMs > 0L) {
            ((state.currentPositionMs * 1000L) / state.durationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        progressBarView?.progress = progress

        bubbleStrokeDrawable?.setStroke(
            if (state.isPlaying) dp(3) else dp(2),
            if (state.isPlaying) COLOR_ACCENT else COLOR_ACCENT_DIM
        )

        val artwork = track?.artworkUri
        if (artwork != lastLoadedArtwork) {
            lastLoadedArtwork = artwork
            loadBubbleArtwork(artwork)
        }
    }

    private fun loadBubbleArtwork(uri: String?) {
        if (uri.isNullOrBlank()) {
            setDefaultMusicNoteIcon()
            return
        }

        val bubbleReq = ImageRequest.Builder(this)
            .data(uri)
            .size(128, 128)
            .transformations(CircleCropTransformation())
            .target(
                onSuccess = { drawable ->
                    bubbleArtworkView?.apply {
                        clearColorFilter()
                        setPadding(0, 0, 0, 0)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                },
                onError = { setDefaultBubbleIconOnly() }
            )
            .build()
        imageLoader.enqueue(bubbleReq)

        val panelReq = ImageRequest.Builder(this)
            .data(uri)
            .size(128, 128)
            .transformations(RoundedCornersTransformation(dp(12).toFloat()))
            .target(
                onSuccess = { drawable ->
                    panelArtworkView?.apply {
                        clearColorFilter()
                        setPadding(0, 0, 0, 0)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(drawable)
                    }
                },
                onError = { setDefaultPanelIconOnly() }
            )
            .build()
        imageLoader.enqueue(panelReq)
    }

    private fun setDefaultMusicNoteIcon() {
        setDefaultBubbleIconOnly()
        setDefaultPanelIconOnly()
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
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setImageResource(R.drawable.ic_music_note)
            setColorFilter(COLOR_ACCENT)
        }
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

    companion object {
        private val COLOR_ACCENT = Color.parseColor("#FF7C4DFF")
        private val COLOR_ACCENT_DIM = Color.parseColor("#667C4DFF")
        private val COLOR_BUBBLE_BG = Color.parseColor("#FF141620")
        private val COLOR_GLASS_BG = Color.parseColor("#EB141620")
        private val COLOR_GLASS_BORDER = Color.parseColor("#26FFFFFF")
        private val COLOR_ART_PLACEHOLDER_BG = Color.parseColor("#FF222536")
        private val COLOR_PROGRESS_TRACK = Color.parseColor("#28FFFFFF")
        private val COLOR_TEXT_SECONDARY = Color.parseColor("#FFB0B0BB")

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
