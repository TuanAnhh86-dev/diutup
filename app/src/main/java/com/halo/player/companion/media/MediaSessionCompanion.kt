package com.halo.player.companion.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MediaSessionCompanion(
    private val context: Context
) : MediaSessionCompanionController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _activeSessionFlow = MutableStateFlow(ActiveSessionSnapshot())
    override val activeSessionFlow: StateFlow<ActiveSessionSnapshot> = _activeSessionFlow.asStateFlow()

    private val sessionManager: MediaSessionManager? =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

    private var activeController: MediaController? = null
    private var positionPollingActive = false

    private val listenerComponent = ComponentName(
        context, PlayItNotificationListenerService::class.java
    )

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            updateSnapshot()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            updateSnapshot()
        }

        override fun onSessionDestroyed() {
            detachController()
            refreshActiveSessions()
        }
    }

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            selectBestSession(controllers)
        }

    init {
        startListening()
    }

    private fun startListening() {
        try {
            sessionManager?.addOnActiveSessionsChangedListener(
                activeSessionsListener, listenerComponent
            )
            refreshActiveSessions()
            startPositionPolling()
        } catch (_: SecurityException) {
            _activeSessionFlow.value = ActiveSessionSnapshot(
                state = MediaCompanionState.ERROR
            )
        }
    }

    fun refreshActiveSessions() {
        try {
            val controllers = sessionManager?.getActiveSessions(listenerComponent)
            selectBestSession(controllers)
        } catch (_: SecurityException) {
            _activeSessionFlow.value = ActiveSessionSnapshot(
                state = MediaCompanionState.ERROR
            )
        }
    }

    private fun selectBestSession(controllers: List<MediaController>?) {
        if (controllers.isNullOrEmpty()) {
            detachController()
            _activeSessionFlow.value = ActiveSessionSnapshot(
                state = MediaCompanionState.IDLE
            )
            return
        }

        // Priority: YouTube > YouTube Music > any playing session > first session
        val prioritized = controllers.sortedWith(
            compareByDescending<MediaController> { it.packageName == PACKAGE_YOUTUBE }
                .thenByDescending { it.packageName == PACKAGE_YOUTUBE_MUSIC }
                .thenByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        )

        val best = prioritized.firstOrNull() ?: return
        attachController(best)
    }

    private fun attachController(controller: MediaController) {
        if (activeController?.sessionToken == controller.sessionToken) {
            updateSnapshot()
            return
        }
        detachController()
        activeController = controller
        controller.registerCallback(controllerCallback)
        updateSnapshot()
    }

    private fun detachController() {
        activeController?.unregisterCallback(controllerCallback)
        activeController = null
    }

    private fun updateSnapshot() {
        val controller = activeController
        if (controller == null) {
            _activeSessionFlow.value = ActiveSessionSnapshot(
                state = MediaCompanionState.IDLE
            )
            return
        }

        val playbackState = controller.playbackState
        val metadata = controller.metadata
        val pkg = controller.packageName ?: ""

        val companionState = when (playbackState?.state) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING -> MediaCompanionState.ACTIVE

            PlaybackState.STATE_PAUSED -> MediaCompanionState.PAUSED

            PlaybackState.STATE_STOPPED,
            PlaybackState.STATE_NONE -> MediaCompanionState.IDLE

            PlaybackState.STATE_ERROR -> MediaCompanionState.ERROR

            else -> MediaCompanionState.IDLE
        }

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val artworkUri = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)

        val currentPosition = playbackState?.position ?: 0L

        val actions = playbackState?.actions ?: 0L
        val supportedActions = SupportedMediaActions(
            canPlay = actions and PlaybackState.ACTION_PLAY != 0L,
            canPause = actions and PlaybackState.ACTION_PAUSE != 0L,
            canSkipToNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            canSkipToPrevious = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L
        )

        val isYouTube = pkg == PACKAGE_YOUTUBE || pkg == PACKAGE_YOUTUBE_MUSIC

        if (isYouTube && title.isNotBlank()) {
            com.halo.player.companion.youtube.YouTubeBackgroundEngine.updateMetadata(
                title = title,
                artist = artist,
                artworkUri = artworkUri
            )
        }

        _activeSessionFlow.value = ActiveSessionSnapshot(
            state = companionState,
            metadata = ActiveMediaMetadata(
                title = title,
                artistOrSource = artist,
                album = album,
                durationMs = durationMs,
                currentPositionMs = currentPosition,
                artworkBitmap = artwork,
                artworkUri = if (artworkUri != null) android.net.Uri.parse(artworkUri) else null,
                sourcePackage = pkg
            ),
            actions = supportedActions,
            isYouTube = isYouTube
        )
    }

    private fun startPositionPolling() {
        if (positionPollingActive) return
        positionPollingActive = true
        scope.launch {
            while (isActive) {
                delay(POSITION_POLL_INTERVAL_MS)
                if (activeController != null) {
                    updateSnapshot()
                }
            }
        }
    }

    // MediaSessionCompanionController actions

    override fun play() {
        activeController?.transportControls?.play()
    }

    override fun pause() {
        activeController?.transportControls?.pause()
    }

    override fun skipToNext() {
        activeController?.transportControls?.skipToNext()
    }

    override fun skipToPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    override fun seekTo(positionMs: Long) {
        activeController?.transportControls?.seekTo(positionMs)
    }

    fun destroy() {
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
        } catch (_: Exception) { }
        detachController()
        scope.cancel()
    }

    companion object {
        private const val PACKAGE_YOUTUBE = "com.google.android.youtube"
        private const val PACKAGE_YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
        private const val POSITION_POLL_INTERVAL_MS = 1000L
    }
}
