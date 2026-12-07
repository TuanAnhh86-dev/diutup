package com.halo.player.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private fun buildYouTubeLoginUrl(prefillEmail: String?): String {
    val cleanEmail = prefillEmail?.trim()?.takeIf { it.isNotEmpty() }
    val emailParam = if (cleanEmail != null) {
        "&Email=${URLEncoder.encode(cleanEmail, StandardCharsets.UTF_8.name())}"
    } else {
        ""
    }
    return "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true${emailParam}&continue=https%3A%2F%2Fm.youtube.com%2F&hl=vi"
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLoginDialog(
    prefillEmail: String? = null,
    onLoginSuccess: (cookie: String) -> Unit,
    onDismiss: () -> Unit
) {
    var progressPercent by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var completed by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
                webViewRef = null
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp)
                .clip(RoundedCornerShape(20.dp)),
            color = DarkSurface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkSurfaceVariant)
                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Đăng nhập YouTube",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        val cleanEmail = prefillEmail?.trim()?.takeIf { it.isNotEmpty() }
                        Text(
                            text = cleanEmail ?: "Khuyên dùng tài khoản phụ để nghe nhạc ổn định hơn",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Đóng",
                            tint = TextPrimary
                        )
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { (progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = OfflineGreen,
                        trackColor = DarkBackground
                    )
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportMultipleWindows(false)
                            settings.javaScriptCanOpenWindowsAutomatically = false

                            fun checkLoginCompletion(url: String?) {
                                if (completed) return
                                val host = url?.toHttpUrlOrNull()?.host?.lowercase() ?: return
                                if (host != "youtube.com" && !host.endsWith(".youtube.com")) return

                                runCatching { cookieManager.flush() }
                                val desktopCookies = cookieManager.getCookie("https://www.youtube.com").orEmpty()
                                val mobileCookies = cookieManager.getCookie("https://m.youtube.com").orEmpty()
                                val musicCookies = cookieManager.getCookie("https://music.youtube.com").orEmpty()
                                val merged = mergeCookieStrings(desktopCookies, mobileCookies, musicCookies)
                                val sapisid = YouTubeAuthHeaderProvider.parseSapisid(merged)
                                if (!sapisid.isNullOrBlank()) {
                                    completed = true
                                    onLoginSuccess(merged)
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progressPercent = newProgress
                                    isLoading = newProgress in 1..99
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    checkLoginCompletion(url)
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean
                                ) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    checkLoginCompletion(url)
                                }
                            }

                            webViewRef = this
                            loadUrl(buildYouTubeLoginUrl(prefillEmail))
                        }
                    }
                )
            }
        }
    }
}

fun clearYouTubeWebViewCookies() {
    runCatching {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
    }
}

private fun mergeCookieStrings(vararg cookieStrings: String): String {
    val map = linkedMapOf<String, String>()
    cookieStrings.forEach { raw ->
        raw.split(';').forEach { segment ->
            val eqIndex = segment.indexOf('=')
            if (eqIndex > 0) {
                val key = segment.substring(0, eqIndex).trim()
                val value = segment.substring(eqIndex + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    map[key] = value
                }
            }
        }
    }
    return map.entries.joinToString("; ") { (k, v) -> "$k=$v" }
}
