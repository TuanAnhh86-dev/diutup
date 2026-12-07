package com.halo.player.playback.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.halo.player.core.database.dao.PlaybackStateDao
import com.halo.player.core.database.entity.PlaybackStateEntity
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.integration.tiktok.TikTokAudioExtractor
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.playback.queue.QueueManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ServiceScoped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(UnstableApi::class)
@ServiceScoped
class PlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    val queueManager: QueueManager,
    dataSourceFactory: DataSource.Factory,
    audioAttributes: AudioAttributes,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val tikTokAudioExtractor: TikTokAudioExtractor,
    private val audioRepository: AudioRepository,
    private val playbackStateDao: PlaybackStateDao,
    private val preferences: HaloPreferences
) {
    val exoPlayer: ExoPlayer

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var resolveJob: Job? = null
    private var restoreJob: Job? = null
    private var progressTrackingJob: Job? = null
    private var hasRetriedHttp403 = false
    private var lastPersistedAtMs = 0L
    @Volatile
    private var lastEnsuredTrackId: String? = null

    init {
        exoPlayer = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        coroutineScope.launch {
            preferences.pauseOnHeadphoneDisconnectFlow.collect { enabled ->
                exoPlayer.setHandleAudioBecomingNoisy(enabled)
            }
        }

        restoreJob = coroutineScope.launch {
            val defaultSpeed = preferences.defaultPlaybackSpeedFlow.first().coerceIn(0.25f, 2.0f)
            if (defaultSpeed != 1.0f) {
                exoPlayer.playbackParameters = PlaybackParameters(defaultSpeed)
                _playbackState.update { it.copy(playbackSpeed = defaultSpeed) }
            }
            restoreLastSavedPlayback()
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val isBuffering = state == Player.STATE_BUFFERING
                val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: _playbackState.value.currentTrack?.durationMs ?: 0L

                _playbackState.update { current ->
                    current.copy(
                        isBuffering = isBuffering,
                        durationMs = duration,
                        errorMessage = if (state == Player.STATE_READY) null else current.errorMessage
                    )
                }

                if (state == Player.STATE_READY) {
                    hasRetriedHttp403 = false
                    startProgressTracking()
                } else if (state == Player.STATE_ENDED) {
                    stopProgressTracking()
                    if (exoPlayer.repeatMode == Player.REPEAT_MODE_OFF && !exoPlayer.hasNextMediaItem()) {
                        _playbackState.update { it.copy(isPlaying = false, isBuffering = false, currentPositionMs = 0L) }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playbackState.update { current ->
                    current.copy(isPlaying = isPlaying)
                }
                if (isPlaying) {
                    startProgressTracking()
                } else {
                    stopProgressTracking()
                    persistCurrentPlaybackState(force = true)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                hasRetriedHttp403 = false
                val currentIdx = exoPlayer.currentMediaItemIndex
                if (currentIdx in queueManager.getQueue().indices) {
                    queueManager.setCurrentIndex(currentIdx)
                }
                val activeTrack = queueManager.getCurrentTrack() ?: TrackMediaMapper.fromMediaItem(mediaItem)
                val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: activeTrack?.durationMs ?: 0L

                _playbackState.update { current ->
                    current.copy(
                        currentTrack = activeTrack,
                        queue = queueManager.getQueue(),
                        queueIndex = currentIdx,
                        durationMs = duration,
                        currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        errorMessage = null
                    )
                }
                persistCurrentPlaybackState(force = true)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                queueManager.setShuffleEnabled(shuffleModeEnabled)
                _playbackState.update { it.copy(isShuffle = shuffleModeEnabled) }
                persistCurrentPlaybackState(force = true)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                val mappedMode = when (repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                }
                queueManager.setRepeatMode(mappedMode)
                _playbackState.update { it.copy(repeatMode = mappedMode) }
                persistCurrentPlaybackState(force = true)
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                _playbackState.update { it.copy(playbackSpeed = playbackParameters.speed) }
                persistCurrentPlaybackState(force = true)
            }

            override fun onPlayerError(error: PlaybackException) {
                val activeTrack = _playbackState.value.currentTrack
                if (activeTrack != null &&
                    (isYouTubeTrack(activeTrack) || isTikTokTrack(activeTrack)) &&
                    isRecoverableStreamError(error) &&
                    !hasRetriedHttp403
                ) {
                    hasRetriedHttp403 = true
                    refreshExpiredOnlineStream(activeTrack)
                    return
                }

                _playbackState.update { current ->
                    current.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = formatPlaybackError(error)
                    )
                }
                stopProgressTracking()
            }
        })
    }

    fun playTrack(track: Track, startPositionMs: Long = 0L) {
        restoreJob?.cancel()
        resolveJob?.cancel()
        val shouldForceRefresh = _playbackState.value.errorMessage != null &&
            _playbackState.value.currentTrack?.id == track.id
        queueManager.setQueue(listOf(track), 0)

        if (TrackMediaMapper.hasValidOfflineFile(track)) {
            loadQueueIntoExoPlayer(listOf(track), startIndex = 0, startPositionMs = startPositionMs)
            return
        }

        if (isYouTubeTrack(track) || isTikTokTrack(track)) {
            val isTikTok = isTikTokTrack(track)
            _playbackState.update { current ->
                current.copy(
                    currentTrack = track,
                    isPlaying = false,
                    isBuffering = true,
                    errorMessage = null,
                    currentPositionMs = startPositionMs,
                    durationMs = track.durationMs,
                    queue = queueManager.getQueue(),
                    queueIndex = 0,
                    isShuffle = queueManager.isShuffle,
                    repeatMode = queueManager.repeatMode
                )
            }

            resolveJob = coroutineScope.launch {
                try {
                    val saved = audioRepository.getTrackById(track.id)
                    if (saved != null && TrackMediaMapper.hasValidOfflineFile(saved)) {
                        val offlineTrack = track.copy(
                            isFavorite = saved.isFavorite || track.isFavorite,
                            localFilePath = saved.localFilePath,
                            downloadStatus = saved.downloadStatus,
                            downloadProgress = saved.downloadProgress,
                            fileSizeBytes = saved.fileSizeBytes,
                            downloadedBytes = saved.downloadedBytes,
                            totalBytes = saved.totalBytes
                        )
                        queueManager.setQueue(listOf(offlineTrack), 0)
                        loadQueueIntoExoPlayer(listOf(offlineTrack), startIndex = 0, startPositionMs = startPositionMs)
                        return@launch
                    }

                    if (isTikTok) {
                        if (shouldForceRefresh) {
                            tikTokAudioExtractor.invalidateCache(track.mediaUri)
                        }
                        val resolved = tikTokAudioExtractor.resolveStream(
                            rawUrlOrText = track.mediaUri,
                            forceRefresh = shouldForceRefresh
                        )
                        val enrichedTrack = resolved.track.copy(
                            isFavorite = saved?.isFavorite ?: track.isFavorite,
                            localFilePath = saved?.localFilePath ?: track.localFilePath,
                            downloadStatus = saved?.downloadStatus ?: track.downloadStatus,
                            downloadProgress = saved?.downloadProgress ?: track.downloadProgress,
                            fileSizeBytes = saved?.fileSizeBytes ?: track.fileSizeBytes,
                            downloadedBytes = saved?.downloadedBytes ?: track.downloadedBytes,
                            totalBytes = saved?.totalBytes ?: track.totalBytes
                        )
                        val fullQueue = listOf(enrichedTrack)
                        queueManager.setQueue(fullQueue, 0)
                        loadQueueIntoExoPlayer(
                            tracks = fullQueue,
                            startIndex = 0,
                            startPositionMs = startPositionMs,
                            overrideStreamUri = resolved.streamUrl,
                            overrideMimeType = resolved.mimeType
                        )
                    } else {
                        if (shouldForceRefresh) {
                            youTubeStreamExtractor.invalidateCache(track.mediaUri)
                        }
                        val preferredQuality = preferences.audioDownloadQualityFlow.first()
                        val resolved = youTubeStreamExtractor.resolveStream(
                            urlOrId = track.mediaUri,
                            forceRefresh = shouldForceRefresh,
                            audioQuality = preferredQuality
                        )
                        val enrichedTrack = resolved.track.copy(
                            isFavorite = saved?.isFavorite ?: track.isFavorite,
                            localFilePath = saved?.localFilePath ?: track.localFilePath,
                            downloadStatus = saved?.downloadStatus ?: track.downloadStatus,
                            downloadProgress = saved?.downloadProgress ?: track.downloadProgress,
                            fileSizeBytes = saved?.fileSizeBytes ?: track.fileSizeBytes,
                            downloadedBytes = saved?.downloadedBytes ?: track.downloadedBytes,
                            totalBytes = saved?.totalBytes ?: track.totalBytes
                        )
                        val fullQueue = listOf(enrichedTrack) + resolved.relatedTracks
                        queueManager.setQueue(fullQueue, 0)

                        loadQueueIntoExoPlayer(
                            tracks = fullQueue,
                            startIndex = 0,
                            startPositionMs = startPositionMs,
                            overrideStreamUri = resolved.streamUrl,
                            overrideMimeType = resolved.mimeType
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _playbackState.update { current ->
                        current.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = e.localizedMessage ?: "Không thể trích xuất luồng phát"
                        )
                    }
                }
            }
        } else {
            loadQueueIntoExoPlayer(listOf(track), startIndex = 0, startPositionMs = startPositionMs)
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        restoreJob?.cancel()
        resolveJob?.cancel()
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        queueManager.setQueue(tracks, safeIndex)

        val targetTrack = tracks[safeIndex]
        if (TrackMediaMapper.hasValidOfflineFile(targetTrack)) {
            loadQueueIntoExoPlayer(tracks, startIndex = safeIndex, startPositionMs = 0L)
            return
        }

        if (isYouTubeTrack(targetTrack) || isTikTokTrack(targetTrack)) {
            val isTikTok = isTikTokTrack(targetTrack)
            _playbackState.update { current ->
                current.copy(
                    currentTrack = targetTrack,
                    isPlaying = false,
                    isBuffering = true,
                    errorMessage = null,
                    currentPositionMs = 0L,
                    durationMs = targetTrack.durationMs,
                    queue = tracks,
                    queueIndex = safeIndex,
                    isShuffle = queueManager.isShuffle,
                    repeatMode = queueManager.repeatMode
                )
            }

            resolveJob = coroutineScope.launch {
                try {
                    val updatedList = tracks.toMutableList()
                    val savedById = audioRepository.getTracksByIds(updatedList.map { it.id })
                        .associateBy { it.id }
                    for (i in updatedList.indices) {
                        val saved = savedById[updatedList[i].id]
                        if (saved != null) {
                            updatedList[i] = updatedList[i].copy(
                                isFavorite = saved.isFavorite || updatedList[i].isFavorite,
                                localFilePath = saved.localFilePath ?: updatedList[i].localFilePath,
                                downloadStatus = if (TrackMediaMapper.hasValidOfflineFile(saved)) saved.downloadStatus else updatedList[i].downloadStatus,
                                downloadProgress = saved.downloadProgress,
                                fileSizeBytes = saved.fileSizeBytes,
                                downloadedBytes = saved.downloadedBytes,
                                totalBytes = saved.totalBytes
                            )
                        }
                    }

                    val targetAfterDb = updatedList[safeIndex]
                    if (TrackMediaMapper.hasValidOfflineFile(targetAfterDb)) {
                        queueManager.setQueue(updatedList, safeIndex)
                        loadQueueIntoExoPlayer(updatedList, startIndex = safeIndex, startPositionMs = 0L)
                        return@launch
                    }

                    val (resolvedTrack, resolvedUrl, resolvedMime) = if (isTikTok) {
                        val resolved = tikTokAudioExtractor.resolveStream(targetAfterDb.mediaUri)
                        Triple(resolved.track, resolved.streamUrl, resolved.mimeType)
                    } else {
                        val preferredQuality = preferences.audioDownloadQualityFlow.first()
                        val resolved = youTubeStreamExtractor.resolveStream(
                            urlOrId = targetAfterDb.mediaUri,
                            audioQuality = preferredQuality
                        )
                        Triple(resolved.track, resolved.streamUrl, resolved.mimeType)
                    }

                    updatedList[safeIndex] = resolvedTrack.copy(
                        isFavorite = targetAfterDb.isFavorite,
                        localFilePath = targetAfterDb.localFilePath,
                        downloadStatus = targetAfterDb.downloadStatus,
                        downloadProgress = targetAfterDb.downloadProgress,
                        fileSizeBytes = targetAfterDb.fileSizeBytes,
                        downloadedBytes = targetAfterDb.downloadedBytes,
                        totalBytes = targetAfterDb.totalBytes
                    )
                    queueManager.setQueue(updatedList, safeIndex)
                    loadQueueIntoExoPlayer(
                        tracks = updatedList,
                        startIndex = safeIndex,
                        startPositionMs = 0L,
                        overrideStreamUri = resolvedUrl,
                        overrideMimeType = resolvedMime
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _playbackState.update { current ->
                        current.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = e.localizedMessage ?: "Không thể phát hàng đợi"
                        )
                    }
                }
            }
        } else {
            loadQueueIntoExoPlayer(tracks, startIndex = safeIndex, startPositionMs = 0L)
        }
    }

    fun playCurrentQueue() {
        val queue = queueManager.getQueue()
        if (queue.isEmpty()) return
        val index = queueManager.getCurrentIndex().coerceIn(0, queue.lastIndex)
        playQueue(queue, index)
    }

    private fun loadQueueIntoExoPlayer(
        tracks: List<Track>,
        startIndex: Int,
        startPositionMs: Long,
        overrideStreamUri: String? = null,
        overrideMimeType: String? = null
    ) {
        val mediaItems = tracks.mapIndexed { index, track ->
            if (index == startIndex && !overrideStreamUri.isNullOrBlank() && !TrackMediaMapper.hasValidOfflineFile(track)) {
                TrackMediaMapper.toMediaItem(
                    track = track,
                    overrideStreamUri = overrideStreamUri,
                    overrideMimeType = overrideMimeType
                )
            } else {
                TrackMediaMapper.toMediaItem(track)
            }
        }
        val activeTrack = tracks[startIndex]

        exoPlayer.setMediaItems(mediaItems, startIndex, startPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.play()

        _playbackState.update { current ->
            current.copy(
                currentTrack = activeTrack,
                isPlaying = true,
                isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
                errorMessage = null,
                currentPositionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = activeTrack.durationMs,
                queue = tracks,
                queueIndex = startIndex,
                isShuffle = exoPlayer.shuffleModeEnabled,
                repeatMode = when (exoPlayer.repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                }
            )
        }
        startProgressTracking()
    }

    private fun refreshExpiredOnlineStream(track: Track) {
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val currentIdx = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)

        _playbackState.update { current ->
            current.copy(isBuffering = true, errorMessage = null)
        }

        resolveJob?.cancel()
        resolveJob = coroutineScope.launch {
            try {
                val (streamUrl, mimeType) = if (isTikTokTrack(track)) {
                    tikTokAudioExtractor.invalidateCache(track.mediaUri)
                    val refreshed = tikTokAudioExtractor.resolveStream(
                        rawUrlOrText = track.mediaUri,
                        forceRefresh = true
                    )
                    refreshed.streamUrl to refreshed.mimeType
                } else {
                    youTubeStreamExtractor.invalidateCache(track.mediaUri)
                    val preferredQuality = preferences.audioDownloadQualityFlow.first()
                    val refreshed = youTubeStreamExtractor.resolveStream(
                        urlOrId = track.mediaUri,
                        forceRefresh = true,
                        audioQuality = preferredQuality
                    )
                    refreshed.streamUrl to refreshed.mimeType
                }
                val updatedItem = TrackMediaMapper.toMediaItem(
                    track = track,
                    overrideStreamUri = streamUrl,
                    overrideMimeType = mimeType
                )
                if (currentIdx in 0 until exoPlayer.mediaItemCount) {
                    exoPlayer.replaceMediaItem(currentIdx, updatedItem)
                    exoPlayer.seekTo(currentIdx, resumePos)
                } else {
                    exoPlayer.setMediaItem(updatedItem, resumePos)
                }
                exoPlayer.prepare()
                exoPlayer.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _playbackState.update { current ->
                    current.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = e.localizedMessage ?: "Luồng phát đã hết hạn (403)"
                    )
                }
            }
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun resume() {
        val currentTrack = _playbackState.value.currentTrack
        if (exoPlayer.mediaItemCount == 0 && currentTrack != null) {
            playTrack(currentTrack, _playbackState.value.currentPositionMs)
            return
        }
        if (exoPlayer.playbackState == Player.STATE_IDLE && currentTrack != null) {
            exoPlayer.prepare()
        }
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
        persistCurrentPlaybackState(force = true)
    }

    fun playNext() {
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
            exoPlayer.play()
        } else {
            pause()
            seekTo(0L)
        }
    }

    fun playPrevious() {
        exoPlayer.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, duration)
        exoPlayer.seekTo(target)
        _playbackState.update { it.copy(currentPositionMs = target) }
        persistCurrentPlaybackState(force = true)
    }

    fun seekForward(intervalMs: Long = 10000L) {
        seekTo(exoPlayer.currentPosition + intervalMs)
    }

    fun seekBackward(intervalMs: Long = 10000L) {
        seekTo(exoPlayer.currentPosition - intervalMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 2.0f)
        exoPlayer.playbackParameters = PlaybackParameters(safeSpeed)
        _playbackState.update { it.copy(playbackSpeed = safeSpeed) }
    }

    fun toggleShuffle() {
        val nextShuffle = !exoPlayer.shuffleModeEnabled
        exoPlayer.shuffleModeEnabled = nextShuffle
        queueManager.setShuffleEnabled(nextShuffle)
        _playbackState.update { it.copy(isShuffle = nextShuffle) }
    }

    fun toggleRepeatMode() {
        val nextExoRepeat = when (exoPlayer.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        exoPlayer.repeatMode = nextExoRepeat
        val nextDomainMode = when (nextExoRepeat) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        queueManager.setRepeatMode(nextDomainMode)
        _playbackState.update { it.copy(repeatMode = nextDomainMode) }
    }

    fun setVolume(volume: Float) {
        exoPlayer.volume = volume.coerceIn(0f, 1f)
    }

    fun updateTrackFavorite(trackId: String, isFavorite: Boolean) {
        val currentQueue = queueManager.getQueue()
        val updatedQueue = currentQueue.map { item ->
            if (item.id == trackId) item.copy(isFavorite = isFavorite) else item
        }
        if (updatedQueue != currentQueue) {
            queueManager.setQueue(updatedQueue, queueManager.getCurrentIndex())
        }
        _playbackState.update { state ->
            val updatedCurrent = if (state.currentTrack?.id == trackId) {
                state.currentTrack.copy(isFavorite = isFavorite)
            } else {
                state.currentTrack
            }
            val updatedStateQueue = state.queue.map { item ->
                if (item.id == trackId) item.copy(isFavorite = isFavorite) else item
            }
            state.copy(
                currentTrack = updatedCurrent,
                queue = updatedStateQueue
            )
        }
    }

    fun syncFavoriteIds(favoriteIds: Set<String>) {
        val currentQueue = queueManager.getQueue()
        val updatedQueue = currentQueue.map { item ->
            val fav = item.id in favoriteIds
            if (item.isFavorite != fav) item.copy(isFavorite = fav) else item
        }
        if (updatedQueue != currentQueue) {
            queueManager.setQueue(updatedQueue, queueManager.getCurrentIndex())
        }
        _playbackState.update { state ->
            val updatedCurrent = state.currentTrack?.let { current ->
                val fav = current.id in favoriteIds
                if (current.isFavorite != fav) current.copy(isFavorite = fav) else current
            }
            val updatedStateQueue = state.queue.map { item ->
                val fav = item.id in favoriteIds
                if (item.isFavorite != fav) item.copy(isFavorite = fav) else item
            }
            state.copy(
                currentTrack = updatedCurrent,
                queue = updatedStateQueue
            )
        }
    }

    private fun applyOfflineCopyState(track: Track, offlineCopy: Track?): Track {
        return if (offlineCopy != null) {
            if (track.localFilePath != offlineCopy.localFilePath ||
                track.downloadStatus != offlineCopy.downloadStatus ||
                track.downloadProgress != offlineCopy.downloadProgress ||
                track.fileSizeBytes != offlineCopy.fileSizeBytes
            ) {
                track.copy(
                    localFilePath = offlineCopy.localFilePath,
                    downloadStatus = offlineCopy.downloadStatus,
                    downloadProgress = offlineCopy.downloadProgress,
                    fileSizeBytes = offlineCopy.fileSizeBytes
                )
            } else {
                track
            }
        } else if (track.downloadStatus == DownloadStatus.DOWNLOADED || !track.localFilePath.isNullOrBlank()) {
            track.copy(
                localFilePath = null,
                downloadStatus = DownloadStatus.NONE,
                downloadProgress = 0,
                fileSizeBytes = 0L
            )
        } else {
            track
        }
    }

    fun syncDownloadedTracks(downloadedById: Map<String, Track>) {
        val currentQueue = queueManager.getQueue()
        val updatedQueue = currentQueue.map { item ->
            applyOfflineCopyState(item, downloadedById[item.id])
        }
        if (updatedQueue != currentQueue) {
            queueManager.setQueue(updatedQueue, queueManager.getCurrentIndex())
        }
        _playbackState.update { state ->
            val updatedCurrent = state.currentTrack?.let { current ->
                applyOfflineCopyState(current, downloadedById[current.id])
            }
            val updatedStateQueue = state.queue.map { item ->
                applyOfflineCopyState(item, downloadedById[item.id])
            }
            state.copy(
                currentTrack = updatedCurrent,
                queue = updatedStateQueue
            )
        }
    }

    fun syncTrackState(dbTrack: Track) {
        _playbackState.update { state ->
            val current = state.currentTrack
            val updatedCurrent = if (current != null && current.id == dbTrack.id && (
                    current.isFavorite != dbTrack.isFavorite ||
                    current.localFilePath != dbTrack.localFilePath ||
                    current.downloadStatus != dbTrack.downloadStatus ||
                    current.downloadProgress != dbTrack.downloadProgress ||
                    current.fileSizeBytes != dbTrack.fileSizeBytes ||
                    current.downloadedBytes != dbTrack.downloadedBytes ||
                    current.totalBytes != dbTrack.totalBytes
                )
            ) {
                current.copy(
                    isFavorite = dbTrack.isFavorite,
                    localFilePath = dbTrack.localFilePath,
                    downloadStatus = dbTrack.downloadStatus,
                    downloadProgress = dbTrack.downloadProgress,
                    fileSizeBytes = dbTrack.fileSizeBytes,
                    downloadedBytes = dbTrack.downloadedBytes,
                    totalBytes = dbTrack.totalBytes
                )
            } else {
                current
            }
            state.copy(currentTrack = updatedCurrent)
        }
    }

    fun moveTrackInQueue(movedTrackId: String, orderedPlaylistTrackIds: List<String>) {
        val move = queueManager.moveTrackRelativeToOrder(movedTrackId, orderedPlaylistTrackIds) ?: return
        val (fromIdx, toIdx) = move
        if (fromIdx in 0 until exoPlayer.mediaItemCount && toIdx in 0 until exoPlayer.mediaItemCount) {
            exoPlayer.moveMediaItem(fromIdx, toIdx)
        }
        val currentIdx = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
        queueManager.setCurrentIndex(currentIdx)
        _playbackState.update { state ->
            state.copy(
                queue = queueManager.getQueue(),
                queueIndex = currentIdx
            )
        }
        persistCurrentPlaybackState(force = true)
    }

    fun removeTrackFromQueue(trackId: String) {
        val currentQueue = queueManager.getQueue()
        if (currentQueue.none { it.id == trackId }) return
        if (currentQueue.size <= 1 && currentQueue.firstOrNull()?.id == trackId) {
            stop()
            return
        }
        val removedIdx = queueManager.removeTrackById(trackId) ?: return
        if (removedIdx in 0 until exoPlayer.mediaItemCount) {
            exoPlayer.removeMediaItem(removedIdx)
        }
        val nextIdx = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
        queueManager.setCurrentIndex(nextIdx)
        _playbackState.update { state ->
            state.copy(
                currentTrack = queueManager.getCurrentTrack(),
                queue = queueManager.getQueue(),
                queueIndex = nextIdx
            )
        }
        persistCurrentPlaybackState(force = true)
    }

    fun stop() {
        restoreJob?.cancel()
        resolveJob?.cancel()
        stopProgressTracking()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        queueManager.clearQueue()
        _playbackState.update { current ->
            PlaybackState(
                playbackSpeed = current.playbackSpeed,
                isShuffle = current.isShuffle,
                repeatMode = current.repeatMode
            )
        }
        coroutineScope.launch(Dispatchers.IO) {
            runCatching {
                val state = _playbackState.value
                playbackStateDao.saveState(
                    PlaybackStateEntity(
                        id = 1,
                        lastTrackId = null,
                        lastPositionMs = 0L,
                        lastSpeed = state.playbackSpeed,
                        repeatMode = state.repeatMode.name,
                        isShuffle = state.isShuffle,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun release() {
        resolveJob?.cancel()
        stopProgressTracking()
        coroutineScope.cancel()
        exoPlayer.release()
    }

    private fun startProgressTracking() {
        stopProgressTracking()
        progressTrackingJob = coroutineScope.launch {
            while (isActive) {
                delay(3000L)
                if (exoPlayer.isPlaying) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    persistCurrentPlaybackState(force = false, explicitPosMs = pos)
                }
            }
        }
    }

    private suspend fun restoreLastSavedPlayback() {
        if (_playbackState.value.currentTrack != null || exoPlayer.mediaItemCount > 0 || queueManager.getQueue().isNotEmpty()) return
        try {
            val saved = kotlinx.coroutines.withContext(Dispatchers.IO) {
                playbackStateDao.getSavedState()
            } ?: return
            val trackId = saved.lastTrackId ?: return
            val track = kotlinx.coroutines.withContext(Dispatchers.IO) {
                audioRepository.getTrackById(trackId)
            } ?: return

            if (_playbackState.value.currentTrack != null || exoPlayer.mediaItemCount > 0 || queueManager.getQueue().isNotEmpty()) return

            val mappedRepeat = runCatching { RepeatMode.valueOf(saved.repeatMode) }
                .getOrDefault(RepeatMode.OFF)
            val speed = saved.lastSpeed.coerceIn(0.25f, 2.0f)

            queueManager.setQueue(listOf(track), 0)
            queueManager.setShuffleEnabled(saved.isShuffle)
            queueManager.setRepeatMode(mappedRepeat)

            exoPlayer.shuffleModeEnabled = saved.isShuffle
            exoPlayer.repeatMode = when (mappedRepeat) {
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            }
            exoPlayer.playbackParameters = PlaybackParameters(speed)

            if (!isYouTubeTrack(track)) {
                exoPlayer.setMediaItems(
                    listOf(TrackMediaMapper.toMediaItem(track)),
                    0,
                    saved.lastPositionMs.coerceAtLeast(0L)
                )
                exoPlayer.prepare()
            }

            _playbackState.update { current ->
                current.copy(
                    currentTrack = track,
                    isPlaying = false,
                    isBuffering = false,
                    currentPositionMs = saved.lastPositionMs.coerceAtLeast(0L),
                    durationMs = track.durationMs,
                    playbackSpeed = speed,
                    isShuffle = saved.isShuffle,
                    repeatMode = mappedRepeat,
                    queue = listOf(track),
                    queueIndex = 0
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun persistCurrentPlaybackState(force: Boolean, explicitPosMs: Long? = null) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastPersistedAtMs) < 3000L) return
        val state = _playbackState.value
        val track = state.currentTrack ?: return
        lastPersistedAtMs = now

        val pos = explicitPosMs ?: if (exoPlayer.mediaItemCount > 0) {
            exoPlayer.currentPosition.coerceAtLeast(0L)
        } else {
            state.currentPositionMs.coerceAtLeast(0L)
        }
        val entity = PlaybackStateEntity(
            id = 1,
            lastTrackId = track.id,
            lastPositionMs = pos,
            lastSpeed = state.playbackSpeed.coerceIn(0.25f, 2.0f),
            repeatMode = state.repeatMode.name,
            isShuffle = state.isShuffle,
            updatedAt = now
        )
        val shouldEnsureTrackRow = lastEnsuredTrackId != track.id
        coroutineScope.launch(Dispatchers.IO) {
            runCatching {
                if (shouldEnsureTrackRow) {
                    audioRepository.upsertTrack(track)
                    lastEnsuredTrackId = track.id
                }
                playbackStateDao.saveState(entity)
            }
        }
    }

    private fun stopProgressTracking() {
        progressTrackingJob?.cancel()
        progressTrackingJob = null
    }

    private fun isYouTubeTrack(track: Track): Boolean {
        if (TrackMediaMapper.hasValidOfflineFile(track)) return false
        return track.sourceType == AudioSourceType.YOUTUBE || YouTubeUrlParser.isYouTubeUrl(track.mediaUri)
    }

    private fun isTikTokTrack(track: Track): Boolean {
        if (TrackMediaMapper.hasValidOfflineFile(track)) return false
        return track.sourceType == AudioSourceType.TIKTOK || TikTokUrlParser.isTikTokUrl(track.mediaUri)
    }

    private fun isRecoverableStreamError(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) {
            return true
        }
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException &&
                (cause.responseCode == 403 || cause.responseCode == 410)
            ) {
                return true
            }
            cause = cause.cause
        }
        return false
    }

    private fun formatPlaybackError(error: PlaybackException): String {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Không có kết nối mạng hoặc kết nối không ổn định"
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Luồng phát bị từ chối hoặc đã hết hạn, vui lòng thử phát lại"
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Không tìm thấy tệp âm thanh trên thiết bị"
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "Định dạng âm thanh không được hỗ trợ trên thiết bị"
            else -> error.localizedMessage ?: "Không thể phát bài hát này"
        }
    }
}
