package com.halo.player.e2e.harness

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.MediaSessionCompanionController
import com.halo.player.companion.media.SupportedMediaActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class MockMediaSessionEnvironment : MediaSessionCompanionController {
    private val _activeSessionFlow = MutableStateFlow(ActiveSessionSnapshot())
    override val activeSessionFlow: StateFlow<ActiveSessionSnapshot> = _activeSessionFlow.asStateFlow()

    // Command invocation audit log
    val dispatchedCommands = CopyOnWriteArrayList<String>()
    var lastSeekPositionMs: Long? = null

    // Session prioritization registry
    val registeredSessions = ConcurrentHashMap<String, ActiveSessionSnapshot>()
    private val sessionOrder = CopyOnWriteArrayList<String>()

    @Synchronized
    fun registerSession(packageName: String, snapshot: ActiveSessionSnapshot) {
        if (!sessionOrder.contains(packageName)) {
            sessionOrder.add(packageName)
        }
        registeredSessions[packageName] = snapshot
        recomputeActiveSession()
    }

    @Synchronized
    fun removeSession(packageName: String) {
        sessionOrder.remove(packageName)
        registeredSessions.remove(packageName)
        recomputeActiveSession()
    }

    @Synchronized
    fun clearAllSessions() {
        sessionOrder.clear()
        registeredSessions.clear()
        _activeSessionFlow.value = ActiveSessionSnapshot(state = MediaCompanionState.UNAVAILABLE)
        dispatchedCommands.clear()
        lastSeekPositionMs = null
    }

    @Synchronized
    fun recomputeActiveSession() {
        // Build ordered session list preserving FIFO registration order
        val orderedKeys = sessionOrder + (registeredSessions.keys - sessionOrder.toSet())
        val orderedSnapshots = orderedKeys.mapNotNull { pkg ->
            registeredSessions[pkg]?.let { snapshot -> pkg to snapshot }
        }

        // YouTube Prioritization rule:
        val youtubeSession = orderedSnapshots.firstOrNull { (pkg, snapshot) ->
            pkg == "com.google.android.youtube" ||
            pkg == "com.google.android.apps.youtube.music" ||
            snapshot.isYouTube
        }
        val nonUnavailableSession = orderedSnapshots.firstOrNull { (_, snapshot) ->
            snapshot.state != MediaCompanionState.UNAVAILABLE
        }
        _activeSessionFlow.value = when {
            youtubeSession != null -> youtubeSession.second
            nonUnavailableSession != null -> nonUnavailableSession.second
            orderedSnapshots.isNotEmpty() -> orderedSnapshots.first().second
            else -> ActiveSessionSnapshot(state = MediaCompanionState.UNAVAILABLE)
        }
    }

    fun emitSnapshot(snapshot: ActiveSessionSnapshot) {
        _activeSessionFlow.value = snapshot
    }

    override fun play() { dispatchedCommands.add("PLAY") }
    override fun pause() { dispatchedCommands.add("PAUSE") }
    override fun skipToNext() { dispatchedCommands.add("SKIP_TO_NEXT") }
    override fun skipToPrevious() { dispatchedCommands.add("SKIP_TO_PREVIOUS") }
    override fun seekTo(positionMs: Long) {
        dispatchedCommands.add("SEEK_TO")
        lastSeekPositionMs = positionMs
    }
}
