package com.halo.player.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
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
import android.widget.TextView
import coil.ImageLoader
import coil.request.ImageRequest
import coil.transform.CircleCropTransformation
import com.halo.player.MainActivity
import com.halo.player.R
import com.halo.player.core.datastore.HaloPreferences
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
    private var expandedPanel: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var bubbleArtworkView: ImageView? = null
    private var panelArtworkView: ImageView? = null
    private var titleView: TextView? = null
    private var artistView: TextView? = null
    private var playPauseButton: ImageButton? = null

    private var isExpanded = false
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

        // 1. Collapsed Floating Bubble
        val bubbleSize = dp(56)
        val bubble = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF1A1A1E"))
                setStroke(dp(2), Color.parseColor("#FF1DB954"))
            }
            elevation = dp(8).toFloat()
        }
        val artworkImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_play)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        bubble.addView(artworkImg, FrameLayout.LayoutParams(bubbleSize, bubbleSize))
        bubbleArtworkView = artworkImg

        // 2. Expanded Spotify-like Compact Control Pill
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#EE1A1A1E"))
                setStroke(dp(1), Color.parseColor("#44FFFFFF"))
            }
            setPadding(dp(14), dp(12), dp(14), dp(10))
            elevation = dp(10).toFloat()
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val smallArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_play)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        panelArtworkView = smallArt
        topRow.addView(smallArt, LinearLayout.LayoutParams(dp(40), dp(40)))

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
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
            setTextColor(Color.parseColor("#FFB0B0BB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleView = titleTv
        artistView = artistTv
        textCol.addView(titleTv)
        textCol.addView(artistTv)
        topRow.addView(textCol, LinearLayout.LayoutParams(dp(156), LinearLayout.LayoutParams.WRAP_CONTENT))

        val closeBtn = createIconButton(R.drawable.ic_close, "Đóng bong bóng") {
            serviceScope.launch { preferences.setFloatingBubbleEnabled(false) }
            stopSelf()
        }
        topRow.addView(closeBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
        panel.addView(topRow)

        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }

        val prevBtn = createIconButton(R.drawable.ic_skip_previous, "Bài trước") {
            playbackRepository.playPrevious()
        }
        val toggleBtn = createIconButton(R.drawable.ic_play, "Phát/Tạm dừng") {
            playbackRepository.togglePlayPause()
        }
        playPauseButton = toggleBtn
        val nextBtn = createIconButton(R.drawable.ic_skip_next, "Tiếp theo") {
            playbackRepository.playNext()
        }
        val collapseBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_play)
            background = null
            setColorFilter(Color.parseColor("#FF1DB954"))
            contentDescription = "Thu nhỏ"
            setOnClickListener { setExpanded(false) }
        }
        panel.setOnClickListener { openMainApp() }

        controlsRow.addView(prevBtn, LinearLayout.LayoutParams(dp(44), dp(40)))
        controlsRow.addView(toggleBtn, LinearLayout.LayoutParams(dp(48), dp(44)))
        controlsRow.addView(nextBtn, LinearLayout.LayoutParams(dp(44), dp(40)))
        controlsRow.addView(collapseBtn, LinearLayout.LayoutParams(dp(38), dp(38)))
        panel.addView(controlsRow)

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

    private fun createIconButton(iconRes: Int, desc: String, onClick: () -> Unit): ImageButton {
        return ImageButton(this).apply {
            setImageResource(iconRes)
            background = null
            setColorFilter(Color.WHITE)
            contentDescription = desc
            setOnClickListener { onClick() }
        }
    }

    private fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        collapsedBubble?.visibility = if (expanded) View.GONE else View.VISIBLE
        expandedPanel?.visibility = if (expanded) View.VISIBLE else View.GONE
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        if (expanded) {
            val bounds = getScreenBounds(wm)
            val maxX = (bounds.first - dp(260)).coerceAtLeast(dp(8))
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
                val track = state.currentTrack
                titleView?.text = track?.title ?: "Play It"
                artistView?.text = track?.artist ?: "Sẵn sàng phát nhạc"
                playPauseButton?.setImageResource(
                    if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                )

                val artwork = track?.artworkUri
                if (artwork != lastLoadedArtwork) {
                    lastLoadedArtwork = artwork
                    loadBubbleArtwork(artwork)
                }
            }
        }
    }

    private fun loadBubbleArtwork(uri: String?) {
        if (uri.isNullOrBlank()) {
            bubbleArtworkView?.setImageResource(R.drawable.ic_play)
            panelArtworkView?.setImageResource(R.drawable.ic_play)
            return
        }
        val req = ImageRequest.Builder(this)
            .data(uri)
            .size(128, 128)
            .transformations(CircleCropTransformation())
            .target(
                onSuccess = { drawable ->
                    bubbleArtworkView?.setPadding(0, 0, 0, 0)
                    bubbleArtworkView?.setImageDrawable(drawable)
                    panelArtworkView?.setPadding(0, 0, 0, 0)
                    panelArtworkView?.setImageDrawable(drawable)
                },
                onError = {
                    bubbleArtworkView?.setImageResource(R.drawable.ic_play)
                    panelArtworkView?.setImageResource(R.drawable.ic_play)
                }
            )
            .build()
        imageLoader.enqueue(req)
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
