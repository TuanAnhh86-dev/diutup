package com.halo.player.companion.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class YouTubeHeadlessPlayer(
    private val context: Context,
    private val onPlaybackStateChanged: (isPlaying: Boolean) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var isPlayerReady = false
    private var currentLoadedVideoId: String? = null
    private var isAttachedToWindow = false
    private var windowManager: WindowManager? = null

    init {
        mainHandler.post {
            initWebView()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView() {
        try {
            if (webView != null) return

            webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.domStorageEnabled = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

                addJavascriptInterface(WebAppInterface(), "AndroidBridge")
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        isPlayerReady = true
                        injectAutoplayAndListeners()
                    }
                }
            }

            // Gắn vào WindowManager (1x1 pixel vô hình) để Chromium duy trì audio mixer liên tục không bị tạm dừng
            if (Settings.canDrawOverlays(context)) {
                windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                val params = WindowManager.LayoutParams(
                    1, 1,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                )
                try {
                    windowManager?.addView(webView, params)
                    isAttachedToWindow = true
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onPlayerReady() {
            mainHandler.post {
                isPlayerReady = true
                play()
            }
        }

        @JavascriptInterface
        fun onStateChange(state: Int) {
            mainHandler.post {
                when (state) {
                    1 -> { // Playing
                        YouTubeBackgroundEngine.setBackgroundPlayingState(true)
                        onPlaybackStateChanged(true)
                    }
                    2 -> { // Paused
                        YouTubeBackgroundEngine.setBackgroundPlayingState(false)
                        onPlaybackStateChanged(false)
                    }
                    0 -> { // Ended - Tự động phát bài tiếp theo!
                        YouTubeBackgroundEngine.setBackgroundPlayingState(false)
                        onPlaybackStateChanged(false)
                        YouTubeBackgroundEngine.playNext()
                    }
                }
            }
        }
    }

    fun playVideo(videoId: String) {
        mainHandler.post {
            if (webView == null) initWebView()
            currentLoadedVideoId = videoId
            isPlayerReady = false

            // Sử dụng HTML player chính thống với YouTube Iframe API và HTML5 video element
            val html = """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <style>
                    * { margin:0; padding:0; background-color:#000; }
                    html, body, iframe { width:100%; height:100%; border:none; overflow:hidden; }
                  </style>
                </head>
                <body>
                  <iframe id="player"
                          src="https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&enablejsapi=1&playsinline=1&controls=0&fs=0"
                          allow="autoplay; encrypted-media">
                  </iframe>
                  <script>
                    var tag = document.createElement('script');
                    tag.src = "https://www.youtube.com/iframe_api";
                    document.body.appendChild(tag);

                    var ytPlayer = null;
                    function onYouTubeIframeAPIReady() {
                      ytPlayer = new YT.Player('player', {
                        events: {
                          'onReady': function(e) {
                            e.target.playVideo();
                            if (window.AndroidBridge) window.AndroidBridge.onPlayerReady();
                          },
                          'onStateChange': function(e) {
                            if (window.AndroidBridge) window.AndroidBridge.onStateChange(e.data);
                          }
                        }
                      });
                    }

                    function triggerPlay() {
                      if (ytPlayer && ytPlayer.playVideo) {
                        ytPlayer.playVideo();
                      }
                      var iframe = document.getElementById('player');
                      if (iframe && iframe.contentWindow) {
                        iframe.contentWindow.postMessage('{"event":"command","func":"playVideo","args":""}', '*');
                      }
                    }

                    function triggerPause() {
                      if (ytPlayer && ytPlayer.pauseVideo) {
                        ytPlayer.pauseVideo();
                      }
                      var iframe = document.getElementById('player');
                      if (iframe && iframe.contentWindow) {
                        iframe.contentWindow.postMessage('{"event":"command","func":"pauseVideo","args":""}', '*');
                      }
                    }
                  </script>
                </body>
                </html>
            """.trimIndent()

            webView?.loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "UTF-8", null)
        }
    }

    fun searchAndPlay(query: String) {
        YouTubeBackgroundEngine.updateMetadata(title = query)
    }

    private fun injectAutoplayAndListeners() {
        val js = """
            javascript:(function() {
                try {
                    triggerPlay();
                } catch(e) {}
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }

    fun play() {
        mainHandler.post {
            if (currentLoadedVideoId == null) {
                val videoId = YouTubeBackgroundEngine.currentVideoId.value
                if (!videoId.isNullOrBlank()) {
                    playVideo(videoId)
                    return@post
                }
            }

            val js = """
                javascript:(function() {
                    try {
                        triggerPlay();
                    } catch(e) {}
                })();
            """.trimIndent()
            webView?.evaluateJavascript(js, null)
            YouTubeBackgroundEngine.setBackgroundPlayingState(true)
        }
    }

    fun pause() {
        mainHandler.post {
            val js = """
                javascript:(function() {
                    try {
                        triggerPause();
                    } catch(e) {}
                })();
            """.trimIndent()
            webView?.evaluateJavascript(js, null)
            YouTubeBackgroundEngine.setBackgroundPlayingState(false)
        }
    }

    fun stop() {
        mainHandler.post {
            pause()
            webView?.loadUrl("about:blank")
            currentLoadedVideoId = null
        }
    }

    fun release() {
        mainHandler.post {
            try {
                if (isAttachedToWindow && blackOverlayOrViewAttached()) {
                    windowManager?.removeView(webView)
                    isAttachedToWindow = false
                }
                webView?.stopLoading()
                webView?.loadUrl("about:blank")
                webView?.destroy()
                webView = null
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun blackOverlayOrViewAttached(): Boolean {
        return webView?.windowToken != null
    }
}
