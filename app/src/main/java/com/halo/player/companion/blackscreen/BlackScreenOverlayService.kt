package com.halo.player.companion.blackscreen

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.halo.player.companion.youtube.YouTubeBackgroundEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BlackScreenOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var blackOverlayView: FrameLayout? = null

    companion object {
        private val _isBlackScreenActive = MutableStateFlow(false)
        val isBlackScreenActive: StateFlow<Boolean> = _isBlackScreenActive.asStateFlow()

        const val ACTION_START = "com.halo.player.action.START_BLACK_SCREEN"
        const val ACTION_STOP = "com.halo.player.action.STOP_BLACK_SCREEN"

        fun start(context: Context) {
            val intent = Intent(context, BlackScreenOverlayService::class.java).apply {
                action = ACTION_START
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BlackScreenOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> showBlackOverlay()
            ACTION_STOP -> stopSelf()
            else -> showBlackOverlay()
        }
        return START_NOT_STICKY
    }

    private fun showBlackOverlay() {
        if (blackOverlayView != null) return

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.FLAG_FULLSCREEN or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            screenBrightness = 0.01f // Giảm độ sáng tối thiểu để tiết kiệm 90% pin
            gravity = Gravity.FILL
        }

        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK) // Đen tuyền 100% cho màn hình OLED
            isClickable = true
            isFocusable = true
        }

        // Layout trung tâm chứa nút sáng và hướng dẫn
        val centerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // Nút sáng nổi bật theo yêu cầu của người dùng để mở lại màn hình tức thì
        val wakeButton = Button(this).apply {
            text = "☀️ Chạm để mở lại màn hình"
            setTextColor(Color.WHITE)
            textSize = 15f
            isAllCaps = false

            // Viền phát sáng và bo góc mềm mại
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 60f
                setColor(Color.parseColor("#336C63FF")) // Tím mờ hiện đại
                setStroke(4, Color.parseColor("#CCFFFFFF")) // Viền trắng sáng rõ ràng
            }

            setPadding(50, 30, 50, 30)
            setOnClickListener {
                stopSelf()
            }
        }

        val hintTextView = TextView(this).apply {
            text = "🌙 Chế độ tiết kiệm pin OLED đang chạy\nÂm thanh YouTube vẫn tiếp tục phát dưới nền"
            setTextColor(Color.parseColor("#88AAAAAA"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 0)
        }

        centerLayout.addView(wakeButton)
        centerLayout.addView(hintTextView)

        val centerParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        overlay.addView(centerLayout, centerParams)

        // Cử chỉ chạm đúp 2 lần ở bất kỳ đâu làm phương án dự phòng
        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                stopSelf()
                return true
            }
        })

        overlay.setOnTouchListener { v, event ->
            gestureDetector.onTouchEvent(event)
            // Nếu chạm trúng nút bấm thì để nút bấm xử lý
            false
        }

        try {
            windowManager?.addView(overlay, params)
            blackOverlayView = overlay
            _isBlackScreenActive.value = true
            YouTubeBackgroundEngine.setOledBlackScreenEnabled(true)
            Toast.makeText(this, "Đã bật màn hình đen. Chạm nút sáng để mở lại!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    override fun onDestroy() {
        if (blackOverlayView != null && windowManager != null) {
            try {
                windowManager?.removeView(blackOverlayView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            blackOverlayView = null
        }
        _isBlackScreenActive.value = false
        YouTubeBackgroundEngine.setOledBlackScreenEnabled(false)
        super.onDestroy()
    }
}
