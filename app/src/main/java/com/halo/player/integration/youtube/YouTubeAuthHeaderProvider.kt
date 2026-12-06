package com.halo.player.integration.youtube

import com.halo.player.core.datastore.HaloPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeAuthHeaderProvider internal constructor(
    private val preferences: HaloPreferences?,
    private val clockSeconds: () -> Long,
    initialCookie: String = "",
    initialVisitorData: String = ""
) {
    @Inject
    constructor(preferences: HaloPreferences) : this(
        preferences = preferences,
        clockSeconds = { System.currentTimeMillis() / 1000L }
    )

    private val cookieRef = AtomicReference(initialCookie.trim())
    private val visitorDataRef = AtomicReference(initialVisitorData.trim())
    private val hydrated = AtomicBoolean(preferences == null)
    private val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        if (preferences != null) {
            observerScope.launch {
                preferences.youTubeCookieFlow.collect { cookie ->
                    cookieRef.set(cookie.trim())
                    hydrated.set(true)
                }
            }
            observerScope.launch {
                preferences.youTubeVisitorDataFlow.collect { visitor ->
                    visitorDataRef.set(visitor.trim())
                    hydrated.set(true)
                }
            }
        }
    }

    private fun ensureHydratedSynchronously() {
        val prefs = preferences ?: return
        if (hydrated.get()) return
        runCatching {
            val (cookie, visitor) = runBlocking { prefs.getYouTubeAuthSnapshot() }
            if (hydrated.compareAndSet(false, true)) {
                cookieRef.set(cookie.trim())
                visitorDataRef.set(visitor.trim())
            }
        }
    }

    fun updateSession(cookie: String, visitorData: String? = null) {
        cookieRef.set(cookie.trim())
        if (visitorData != null) {
            visitorDataRef.set(visitorData.trim())
        }
        hydrated.set(true)
    }

    fun clearSession() {
        cookieRef.set("")
        visitorDataRef.set("")
        hydrated.set(true)
    }

    suspend fun persistSession(cookie: String) {
        updateSession(cookie)
        preferences?.setYouTubeCookie(cookie)
    }

    suspend fun clearPersistedSession() {
        clearSession()
        preferences?.clearYouTubeSession()
    }

    fun hasValidSession(): Boolean {
        ensureHydratedSynchronously()
        return !extractSapisid(cookieRef.get()).isNullOrBlank()
    }

    fun extractSapisid(cookie: String): String? = parseSapisid(cookie)

    fun buildSapisidHash(sapisid: String, origin: String = YOUTUBE_ORIGIN): String {
        val timestamp = clockSeconds()
        val input = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        val sha1Hex = buildString(digest.size * 2) {
            for (byte in digest) {
                append(((byte.toInt() ushr 4) and 0xF).toString(16))
                append((byte.toInt() and 0xF).toString(16))
            }
        }
        return "SAPISIDHASH ${timestamp}_${sha1Hex}"
    }

    fun shouldHandleHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val normalized = host.lowercase()
        return normalized == "youtube.com" ||
            normalized.endsWith(".youtube.com") ||
            normalized == "youtubei.googleapis.com"
    }

    fun applyAuthHeaders(
        requestBuilder: Request.Builder,
        url: String,
        clientNameHeader: String? = null,
        userAgent: String? = null,
        bodyText: String? = null
    ) {
        val host = url.toHttpUrlOrNull()?.host ?: return
        if (!shouldHandleHost(host)) return

        if (!isWebOrTvClientRequest(host, clientNameHeader, userAgent, bodyText)) {
            return
        }

        ensureHydratedSynchronously()
        val cookie = cookieRef.get()
        val visitorData = visitorDataRef.get()

        val sapisid = extractSapisid(cookie)
        if (!sapisid.isNullOrBlank() && cookie.isNotBlank()) {
            requestBuilder.header("Cookie", cookie)
            requestBuilder.header("Origin", YOUTUBE_ORIGIN)
            requestBuilder.header("X-Origin", YOUTUBE_ORIGIN)
            requestBuilder.header("X-Goog-AuthUser", "0")
            requestBuilder.header("Authorization", buildSapisidHash(sapisid, YOUTUBE_ORIGIN))
        }
        if (visitorData.isNotBlank()) {
            requestBuilder.header("X-Goog-Visitor-Id", visitorData)
        }
    }

    fun isWebOrTvClientRequest(
        host: String,
        clientNameHeader: String?,
        userAgent: String?,
        bodyText: String?
    ): Boolean {
        if (!shouldHandleHost(host)) return false

        val normalizedClientId = clientNameHeader?.trim()?.takeIf { it.isNotEmpty() }
        if (normalizedClientId != null && normalizedClientId !in WEB_TV_CLIENT_IDS) {
            return false
        }

        val normalizedUa = userAgent?.lowercase().orEmpty()
        if (NATIVE_UA_MARKERS.any { marker -> normalizedUa.contains(marker) }) {
            return false
        }

        val bodyClientName = extractClientNameFromJson(bodyText)
        if (bodyClientName != null) {
            return bodyClientName.uppercase() in WEB_TV_CLIENT_NAMES
        }

        if (normalizedClientId != null) {
            return normalizedClientId in WEB_TV_CLIENT_IDS
        }

        val normalizedHost = host.lowercase()
        // Never blindly inject Web cookies into googleapis InnerTube calls without explicit Web/TV client identification
        return normalizedHost == "youtube.com" || normalizedHost.endsWith(".youtube.com")
    }

    companion object {
        const val YOUTUBE_ORIGIN = "https://www.youtube.com"

        private val WEB_TV_CLIENT_IDS = setOf("1", "2", "7", "67", "85")
        private val WEB_TV_CLIENT_NAMES = setOf(
            "WEB",
            "MWEB",
            "TVHTML5",
            "WEB_REMIX",
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER"
        )
        private val NATIVE_UA_MARKERS = listOf(
            "visionos",
            "realitydevice",
            "com.google.android.youtube",
            "com.google.ios.youtube"
        )
        private val CLIENT_NAME_JSON_REGEX = Regex("\"clientName\"\\s*:\\s*\"([^\"]+)\"")

        internal fun extractClientNameFromJson(bodyText: String?): String? {
            if (bodyText.isNullOrBlank()) return null
            return CLIENT_NAME_JSON_REGEX.find(bodyText)?.groupValues?.getOrNull(1)?.trim()
        }

        fun parseSapisid(cookie: String): String? {
            if (cookie.isBlank()) return null
            var fallback3P: String? = null
            for (segment in cookie.split(';')) {
                val eqIndex = segment.indexOf('=')
                if (eqIndex <= 0) continue
                val key = segment.substring(0, eqIndex).trim()
                val value = segment.substring(eqIndex + 1).trim()
                if (value.isBlank()) continue
                if (key == "SAPISID") {
                    return value
                }
                if (key == "__Secure-3PAPISID" && fallback3P == null) {
                    fallback3P = value
                }
            }
            return fallback3P
        }

        internal fun createForTest(
            cookie: String = "",
            visitorData: String = "",
            clockSeconds: () -> Long = { System.currentTimeMillis() / 1000L }
        ): YouTubeAuthHeaderProvider {
            return YouTubeAuthHeaderProvider(
                preferences = null,
                clockSeconds = clockSeconds,
                initialCookie = cookie,
                initialVisitorData = visitorData
            )
        }
    }
}
