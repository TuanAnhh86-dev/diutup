package com.halo.player.download

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadEventBus @Inject constructor() {

    private val _downloadErrors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val downloadErrors: SharedFlow<String> = _downloadErrors.asSharedFlow()

    @Volatile
    private var lastMessage: String? = null

    @Volatile
    private var lastEmittedAtMs: Long = 0L

    fun emitError(message: String) {
        if (message.isBlank()) return
        val now = System.currentTimeMillis()
        if (message == lastMessage && (now - lastEmittedAtMs) < DEDUPE_WINDOW_MS) {
            return
        }
        lastMessage = message
        lastEmittedAtMs = now
        _downloadErrors.tryEmit(message)
    }

    companion object {
        private const val DEDUPE_WINDOW_MS = 8_000L
    }
}
