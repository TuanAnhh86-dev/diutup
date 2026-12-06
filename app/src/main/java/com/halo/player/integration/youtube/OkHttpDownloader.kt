package com.halo.player.integration.youtube

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OkHttpDownloader @Inject constructor(
    private val client: OkHttpClient,
    private val youTubeAuthHeaderProvider: YouTubeAuthHeaderProvider
) : Downloader() {

    constructor(client: OkHttpClient) : this(
        client = client,
        youTubeAuthHeaderProvider = YouTubeAuthHeaderProvider.createForTest()
    )

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = okhttp3.Request.Builder()
            .url(url)

        var contentType: String? = null
        var hasUserAgent = false
        var hasAcceptLanguage = false
        var clientNameHeader: String? = null
        var userAgentHeader: String? = null
        for ((headerName, headerValues) in headers) {
            if (headerName.equals("Content-Type", ignoreCase = true)) {
                contentType = headerValues.firstOrNull()
            } else if (headerName.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
                userAgentHeader = headerValues.firstOrNull()
            } else if (headerName.equals("Accept-Language", ignoreCase = true)) {
                hasAcceptLanguage = true
            } else if (headerName.equals("X-YouTube-Client-Name", ignoreCase = true)) {
                clientNameHeader = headerValues.firstOrNull()
            }
            for (headerValue in headerValues) {
                requestBuilder.addHeader(headerName, headerValue)
            }
        }
        if (!hasUserAgent) {
            requestBuilder.header("User-Agent", DEFAULT_USER_AGENT)
            userAgentHeader = DEFAULT_USER_AGENT
        }
        if (!hasAcceptLanguage) {
            requestBuilder.header("Accept-Language", DEFAULT_ACCEPT_LANGUAGE)
        }
        val bodyText = if (dataToSend != null &&
            (contentType == null || contentType.contains("json", ignoreCase = true)) &&
            dataToSend.size <= 64 * 1024
        ) {
            String(dataToSend, StandardCharsets.UTF_8)
        } else {
            null
        }
        youTubeAuthHeaderProvider.applyAuthHeaders(
            requestBuilder = requestBuilder,
            url = url,
            clientNameHeader = clientNameHeader,
            userAgent = userAgentHeader,
            bodyText = bodyText
        )

        val requestBody = when {
            dataToSend != null -> {
                val mediaType = contentType?.toMediaTypeOrNull()
                dataToSend.toRequestBody(mediaType)
            }
            httpMethod.equals("POST", ignoreCase = true) || httpMethod.equals("PUT", ignoreCase = true) -> {
                ByteArray(0).toRequestBody(null)
            }
            else -> null
        }

        requestBuilder.method(httpMethod, requestBody)

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }

            val responseBody = response.body?.string()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                responseBody,
                response.request.url.toString()
            )
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val DEFAULT_ACCEPT_LANGUAGE = "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7"
    }
}
