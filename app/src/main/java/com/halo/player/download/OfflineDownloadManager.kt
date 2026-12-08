package com.halo.player.download

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.DownloadProgressUpdate
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadForegroundState(
    val isRunning: Boolean = false,
    val activeTitle: String? = null,
    val overallPercent: Int = 0,
    val activeCount: Int = 0,
    val queuedCount: Int = 0,
    val activeDownloadedBytes: Long = 0L,
    val activeTotalBytes: Long = 0L
)

/**
 * Orchestrates persistent background offline audio downloads backed by
 * `OfflineDownloadForegroundService` (`dataSync`) while in memory, plus WorkManager fallback
 * and safe Pause/Resume (`PAUSED` + `.part` + `.dlmeta` preservation across swipe-away task kill).
 */
@Singleton
class OfflineDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRepository: AudioRepository,
    private val sessionTracker: DownloadSessionTracker,
    private val downloadNotificationHelper: DownloadNotificationHelper,
    private val audioDownloadExecutor: AudioDownloadExecutor,
    private val networkMonitor: DownloadNetworkMonitor,
    private val preferences: HaloPreferences
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    private val cancelledTrackIds = ConcurrentHashMap.newKeySet<String>()
    private val pausedTrackIds = ConcurrentHashMap.newKeySet<String>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val transientRetriesById = ConcurrentHashMap<String, Int>()
    private val lastKnownProgressById = ConcurrentHashMap<String, Int>()
    private val activeBytesById = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val startupCleanupDeferred = CompletableDeferred<Unit>()
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observersStarted = AtomicBoolean(false)
    private val wifiOnlyState = MutableStateFlow(false)
    private val queueWakeup = Channel<Unit>(Channel.CONFLATED)

    private val _foregroundState = MutableStateFlow(DownloadForegroundState())
    val foregroundState: StateFlow<DownloadForegroundState> = _foregroundState.asStateFlow()

    @Volatile
    private var globalPauseRequested = false

    @Volatile
    private var queueLoopJob: Job? = null

    private val locksLock = Any()

    @Volatile
    private var locksInitialized = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    fun hasActiveOrQueuedDownloads(): Boolean =
        sessionTracker.hasPendingWork() || activeJobs.isNotEmpty()

    suspend fun downloadTrack(track: Track) {
        downloadSingleTrack(track)
    }

    suspend fun downloadSingleTrack(track: Track) {
        if (track.sourceType == AudioSourceType.LOCAL ||
            track.mediaUri.startsWith("content://") ||
            track.mediaUri.startsWith("file://")
        ) {
            return
        }
        downloadTracks(listOf(track))
    }

    suspend fun resumeDownload(track: Track) {
        downloadSingleTrack(track)
    }

    suspend fun downloadPlaylistTracks(playlistId: Long, tracks: List<Track>) {
        if (playlistId <= 0L || tracks.isEmpty()) return
        val distinctPlaylistTracks = tracks
            .distinctBy { it.id }
            .filter { track ->
                track.sourceType != AudioSourceType.LOCAL &&
                    !track.mediaUri.startsWith("content://") &&
                    !track.mediaUri.startsWith("file://") &&
                    !track.hasOfflineCopy &&
                    track.downloadStatus != DownloadStatus.DOWNLOADED
            }
        if (distinctPlaylistTracks.isEmpty()) return

        val enqueueJob = managerScope.launch {
            if (startupCleanupDeferred.isCompleted.not()) {
                startupCleanupDeferred.await()
            }
            val allowedIds = distinctPlaylistTracks.map { it.id }.toSet()
            runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD).result.get() }
            sessionTracker.pruneQueuedOutsideScope(allowedIds)
            audioRepository.resetQueuedOutsideIds(allowedIds)

            val stillPendingAllowed = sessionTracker.getAllPendingTrackIds()
                .filter { it in allowedIds }
            if (stillPendingAllowed.isNotEmpty()) {
                val tracksToRebind = audioRepository.getTracksByIds(stillPendingAllowed)
                if (tracksToRebind.isNotEmpty()) {
                    enqueueSilentWorkerBackup(tracksToRebind)
                }
            }
            enqueueTracksInternal(distinctPlaylistTracks)
        }
        enqueueJob.join()
    }

    suspend fun downloadTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val enqueueJob = managerScope.launch {
            enqueueTracksInternal(tracks)
        }
        enqueueJob.join()
    }

    private suspend fun enqueueTracksInternal(tracks: List<Track>) {
        if (startupCleanupDeferred.isCompleted.not()) {
            startupCleanupDeferred.await()
        }

        globalPauseRequested = false
        downloadNotificationHelper.dismissPausedNotification()

        val distinctTracks = tracks.distinctBy { it.id }
        val existingIds = audioRepository.getTracksByIds(distinctTracks.map { it.id })
            .associateBy { it.id }

        val pendingSessionIds = sessionTracker.getAllPendingTrackIds().toSet()
        val eligible = mutableListOf<Track>()
        for (track in distinctTracks) {
            if (track.sourceType == AudioSourceType.LOCAL ||
                track.mediaUri.startsWith("content://") ||
                track.mediaUri.startsWith("file://")
            ) {
                continue
            }
            if (track.id in pendingSessionIds) {
                continue
            }
            val existing = existingIds[track.id]
            val existingPath = existing?.localFilePath ?: track.localFilePath
            val alreadyOnDisk = (existing?.downloadStatus == DownloadStatus.DOWNLOADED ||
                track.downloadStatus == DownloadStatus.DOWNLOADED) &&
                !existingPath.isNullOrBlank() &&
                File(existingPath).let { it.exists() && it.length() > 0L }
            if (alreadyOnDisk) continue

            if (existing?.downloadStatus == DownloadStatus.DOWNLOADING && activeJobs.containsKey(track.id)) {
                continue
            }
            cancelledTrackIds.remove(track.id)
            pausedTrackIds.remove(track.id)

            // Preserve existing partial progress so UI & session start seamlessly at saved %
            val partial = audioDownloadExecutor.readPartialState(track.id)
            val resumeProgress = when {
                partial.hasPartFile && partial.progress > 0 -> partial.progress
                existing?.downloadStatus == DownloadStatus.PAUSED -> existing.downloadProgress.coerceIn(0, 99)
                else -> 0
            }
            val resumeBytes = if (partial.hasPartFile) partial.downloadedBytes else 0L
            val resumeTotal = maxOf(partial.totalBytes, existing?.totalBytes ?: 0L)
            lastKnownProgressById[track.id] = resumeProgress
            if (resumeBytes > 0L || resumeTotal > 0L) {
                activeBytesById[track.id] = resumeBytes to resumeTotal
            }
            eligible.add(
                track.copy(
                    downloadProgress = resumeProgress,
                    downloadedBytes = resumeBytes,
                    totalBytes = resumeTotal
                )
            )
        }

        if (eligible.isEmpty()) return

        audioRepository.upsertTracksPreservingUserState(eligible)
        audioRepository.updateDownloadProgressBytesBatch(
            eligible.map { track ->
                DownloadProgressUpdate(
                    trackId = track.id,
                    status = DownloadStatus.QUEUED,
                    progress = track.downloadProgress,
                    downloadedBytes = track.downloadedBytes,
                    totalBytes = track.totalBytes
                )
            }
        )

        if (sessionTracker.enqueue(eligible)) {
            for (track in eligible) {
                if (track.downloadProgress > 0) {
                    sessionTracker.updateProgress(track.id, track.downloadProgress)
                }
            }
            downloadNotificationHelper.ensureChannels()
            ensureObserversStarted()
            enqueueSilentWorkerBackup(eligible)
            ensureQueueLoopRunning()
            startForegroundDownloadService()
            emitForegroundState(running = true)
            queueWakeup.trySend(Unit)
        }
    }

    private fun startForegroundDownloadService() {
        runCatching {
            val intent = Intent(context, OfflineDownloadForegroundService::class.java).apply {
                action = OfflineDownloadForegroundService.ACTION_START_OR_UPDATE
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopForegroundDownloadService() {
        runCatching {
            val intent = Intent(context, OfflineDownloadForegroundService::class.java).apply {
                action = OfflineDownloadForegroundService.ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }

    private fun emitForegroundState(running: Boolean) {
        val snap = sessionTracker.snapshot()
        val hasWork = running && (snap.activeCount > 0 || snap.queuedCount > 0 || activeJobs.isNotEmpty())
        val activePair = activeJobs.keys.firstOrNull()?.let { activeBytesById[it] }
            ?: activeBytesById.values.firstOrNull()
        _foregroundState.value = DownloadForegroundState(
            isRunning = hasWork,
            activeTitle = snap.activeTitle,
            overallPercent = snap.overallPercent,
            activeCount = snap.activeCount,
            queuedCount = snap.queuedCount,
            activeDownloadedBytes = activePair?.first ?: 0L,
            activeTotalBytes = activePair?.second ?: 0L
        )
    }

    private fun ensureObserversStarted() {
        networkMonitor.startMonitoring()
        if (observersStarted.compareAndSet(false, true)) {
            managerScope.launch {
                preferences.wifiOnlyDownloadFlow.collectLatest { enabled ->
                    wifiOnlyState.value = enabled
                    queueWakeup.trySend(Unit)
                }
            }
            managerScope.launch {
                networkMonitor.state.collectLatest {
                    queueWakeup.trySend(Unit)
                }
            }
        }
    }

    private fun enqueueSilentWorkerBackup(tracks: List<Track>) {
        val wifiOnly = wifiOnlyState.value
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        for (track in tracks) {
            val request = OneTimeWorkRequestBuilder<AudioDownloadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .addTag(TAG_OFFLINE_DOWNLOAD)
                .setInputData(
                    workDataOf(
                        AudioDownloadWorker.KEY_TRACK_ID to track.id,
                        AudioDownloadWorker.KEY_MEDIA_URI to track.mediaUri,
                        AudioDownloadWorker.KEY_TITLE to track.title,
                        AudioDownloadWorker.KEY_ARTIST to track.artist,
                        AudioDownloadWorker.KEY_ARTWORK_URI to track.artworkUri,
                        AudioDownloadWorker.KEY_DURATION_MS to track.durationMs,
                        AudioDownloadWorker.KEY_SOURCE_TYPE to track.sourceType.name,
                        AudioDownloadWorker.KEY_PROCESS_TOKEN to sessionTracker.processSessionToken
                    )
                )
                .build()
            workManager.enqueueUniqueWork(
                uniqueWorkName(track.id),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    private fun ensureQueueLoopRunning() {
        if (queueLoopJob?.isActive == true) return
        queueLoopJob = managerScope.launch(Dispatchers.IO) {
            runDownloadQueueLoop()
        }
    }

    private suspend fun runDownloadQueueLoop() {
        try {
            while (true) {
                if (globalPauseRequested || (!sessionTracker.hasPendingWork() && activeJobs.isEmpty())) {
                    break
                }

                val wifiOnly = wifiOnlyState.value
                if (!networkMonitor.isEligibleNow(wifiOnly)) {
                    releaseLocks()
                    emitForegroundState(running = true)
                    while ((sessionTracker.hasPendingWork() || activeJobs.isNotEmpty()) &&
                        !globalPauseRequested &&
                        !networkMonitor.isEligibleNow(wifiOnlyState.value)
                    ) {
                        queueWakeup.receive()
                    }
                    continue
                }

                while (!globalPauseRequested &&
                    activeJobs.size < MAX_CONCURRENT_DOWNLOADS &&
                    networkMonitor.isEligibleNow(wifiOnlyState.value)
                ) {
                    val nextTrack = sessionTracker.pollNextQueuedTrack() ?: break
                    if (isTrackCancelled(nextTrack.id)) {
                        sessionTracker.cancelTrack(nextTrack.id)
                        continue
                    }
                    if (isTrackPaused(nextTrack.id)) {
                        sessionTracker.pauseTrack(nextTrack.id)
                        continue
                    }

                    acquireLocks()
                    val job = managerScope.launch(Dispatchers.IO) {
                        executeTrackJob(nextTrack)
                    }
                    activeJobs[nextTrack.id] = job
                    emitForegroundState(running = true)
                }

                if (!sessionTracker.hasPendingWork() && activeJobs.isEmpty()) {
                    break
                }

                queueWakeup.receive()
            }
        } finally {
            releaseLocks()
            queueLoopJob = null
            if (!globalPauseRequested && (sessionTracker.hasPendingWork() || activeJobs.isNotEmpty())) {
                ensureQueueLoopRunning()
            } else {
                networkMonitor.stopMonitoring()
                emitForegroundState(running = false)
                stopForegroundDownloadService()
            }
        }
    }

    private suspend fun executeTrackJob(track: Track) {
        var finishedSession: FinishedDownloadSession? = null
        try {
            val quality = preferences.audioDownloadQualityFlow.first()
            val savedProgress = lastKnownProgressById[track.id] ?: track.downloadProgress
            val outcome = audioDownloadExecutor.executeDownload(
                track = track,
                audioQuality = quality,
                initialProgress = savedProgress,
                shouldAbort = { isTrackCancelled(track.id) },
                shouldPause = {
                    globalPauseRequested ||
                        isTrackPaused(track.id) ||
                        (wifiOnlyState.value && !networkMonitor.state.value.hasWifi)
                },
                onMetadataResolved = { title, artist ->
                    sessionTracker.updateTrackMetadata(track.id, title, artist)
                    emitForegroundState(running = true)
                },
                onProgress = { percent ->
                    lastKnownProgressById[track.id] = percent
                    sessionTracker.updateProgress(track.id, percent)
                },
                onByteProgress = { down, total, _ ->
                    activeBytesById[track.id] = down to total
                    emitForegroundState(running = true)
                }
            )

            when (outcome) {
                is DownloadExecutionOutcome.Success -> {
                    transientRetriesById.remove(track.id)
                    lastKnownProgressById.remove(track.id)
                    activeBytesById.remove(track.id)
                    pausedTrackIds.remove(track.id)
                    workManager.cancelUniqueWork(uniqueWorkName(track.id))
                    finishedSession = sessionTracker.markCompletedIfPending(
                        trackId = track.id,
                        finalTitle = outcome.title,
                        finalArtist = outcome.artist
                    )
                }
                is DownloadExecutionOutcome.AlreadyDownloaded -> {
                    transientRetriesById.remove(track.id)
                    lastKnownProgressById.remove(track.id)
                    activeBytesById.remove(track.id)
                    pausedTrackIds.remove(track.id)
                    workManager.cancelUniqueWork(uniqueWorkName(track.id))
                    finishedSession = sessionTracker.markCompletedIfPending(
                        trackId = track.id,
                        finalTitle = outcome.title,
                        finalArtist = outcome.artist
                    )
                }
                is DownloadExecutionOutcome.Paused -> {
                    workManager.cancelUniqueWork(uniqueWorkName(track.id))
                    val pausedForWifi = !globalPauseRequested &&
                        !isTrackPaused(track.id) &&
                        !networkMonitor.isEligibleNow(wifiOnlyState.value)
                    if (pausedForWifi) {
                        sessionTracker.requeueActiveTrack(track.id, front = true)
                        audioRepository.updateDownloadProgressBytes(
                            track.id,
                            DownloadStatus.QUEUED,
                            outcome.lastProgress,
                            outcome.downloadedBytes,
                            outcome.totalBytes
                        )
                    } else {
                        sessionTracker.pauseTrack(track.id)
                        audioRepository.markPaused(
                            track.id,
                            outcome.lastProgress,
                            outcome.downloadedBytes,
                            outcome.totalBytes
                        )
                    }
                }
                is DownloadExecutionOutcome.TransientNetworkFailure -> {
                    val resumeProgress = outcome.lastProgress.coerceIn(0, 99)
                    lastKnownProgressById[track.id] = resumeProgress
                    activeBytesById[track.id] = outcome.downloadedBytes to outcome.totalBytes
                    val netEligible = networkMonitor.isEligibleNow(wifiOnlyState.value)
                    if (!netEligible) {
                        transientRetriesById.remove(track.id)
                        sessionTracker.requeueActiveTrack(track.id, front = true)
                        audioRepository.updateDownloadProgressBytes(
                            track.id,
                            DownloadStatus.QUEUED,
                            resumeProgress,
                            outcome.downloadedBytes,
                            outcome.totalBytes
                        )
                    } else {
                        val attempt = (transientRetriesById[track.id] ?: 0) + 1
                        if (attempt <= MAX_TRANSIENT_RETRIES) {
                            transientRetriesById[track.id] = attempt
                            sessionTracker.requeueActiveTrack(track.id, front = true)
                            audioRepository.updateDownloadProgressBytes(
                                track.id,
                                DownloadStatus.QUEUED,
                                resumeProgress,
                                outcome.downloadedBytes,
                                outcome.totalBytes
                            )
                            delay(2_000L * attempt)
                        } else {
                            transientRetriesById.remove(track.id)
                            lastKnownProgressById.remove(track.id)
                            activeBytesById.remove(track.id)
                            workManager.cancelUniqueWork(uniqueWorkName(track.id))
                            val errMsg = "Không tải được \"${track.title}\": ${outcome.reason ?: "Lỗi kết nối mạng"}"
                            // Preserve .part if bytes were downloaded so user can still tap Retry/Resume
                            audioRepository.updateDownloadProgressBytes(
                                track.id,
                                DownloadStatus.FAILED,
                                resumeProgress,
                                outcome.downloadedBytes,
                                outcome.totalBytes
                            )
                            finishedSession = sessionTracker.markFailedIfPending(track.id, errMsg)
                        }
                    }
                }
                is DownloadExecutionOutcome.PermanentFailure -> {
                    transientRetriesById.remove(track.id)
                    lastKnownProgressById.remove(track.id)
                    activeBytesById.remove(track.id)
                    workManager.cancelUniqueWork(uniqueWorkName(track.id))
                    audioRepository.updateDownloadStatus(track.id, DownloadStatus.FAILED, 0)
                    finishedSession = sessionTracker.markFailedIfPending(track.id, outcome.message)
                }
            }
        } catch (e: CancellationException) {
            val pausedForNetwork = !isTrackCancelled(track.id) &&
                !isTrackPaused(track.id) &&
                !globalPauseRequested &&
                !networkMonitor.isEligibleNow(wifiOnlyState.value)
            val partial = runCatching { audioDownloadExecutor.readPartialState(track.id) }.getOrNull()
            val bytes = partial?.downloadedBytes ?: 0L
            val total = partial?.totalBytes ?: 0L
            val resumeProgress = partial?.progress ?: lastKnownProgressById[track.id] ?: 0
            if (pausedForNetwork) {
                sessionTracker.requeueActiveTrack(track.id, front = true)
                audioRepository.updateDownloadProgressBytes(track.id, DownloadStatus.QUEUED, resumeProgress, bytes, total)
            } else if ((isTrackPaused(track.id) || globalPauseRequested) && !isTrackCancelled(track.id)) {
                sessionTracker.pauseTrack(track.id)
                audioRepository.markPaused(track.id, resumeProgress, bytes, total)
            }
        } finally {
            activeJobs.remove(track.id)
            if (finishedSession != null && finishedSession.completedItems.isNotEmpty()) {
                downloadNotificationHelper.showSessionCompletedNotification(finishedSession)
            }
            emitForegroundState(running = sessionTracker.hasPendingWork() || activeJobs.isNotEmpty())
            queueWakeup.trySend(Unit)
        }
    }

    fun isTrackCancelled(trackId: String): Boolean = cancelledTrackIds.contains(trackId)

    fun isTrackPaused(trackId: String): Boolean = pausedTrackIds.contains(trackId)

    /**
     * Pauses a single track without deleting its `.part` or `.dlmeta` progress files.
     */
    suspend fun pauseDownload(trackId: String) {
        pausedTrackIds.add(trackId)
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        val job = activeJobs[trackId]
        sessionTracker.pauseTrack(trackId)
        if (job != null) {
            // Let AudioDownloadExecutor catch DownloadPausedException cleanly & flush .part, or cancel with grace
            withContext(Dispatchers.IO) {
                val startWait = System.currentTimeMillis()
                while (job.isActive && (System.currentTimeMillis() - startWait) < 400L) {
                    delay(40L)
                }
                if (job.isActive) job.cancel()
            }
        }
        val partial = audioDownloadExecutor.readPartialState(trackId)
        audioRepository.markPaused(
            trackId = trackId,
            progress = partial.progress,
            downloadedBytes = partial.downloadedBytes,
            totalBytes = partial.totalBytes
        )
        emitForegroundState(running = hasActiveOrQueuedDownloads())
        queueWakeup.trySend(Unit)
    }

    /**
     * Pauses all queued & active downloads on `onTaskRemoved()` or notification Pause button.
     * Never deletes `.part` files so user can Resume cleanly on next app open.
     */
    suspend fun pauseAllActiveDownloads(): Int = withContext(Dispatchers.IO) {
        val pendingIds = sessionTracker.pauseAllSession()
        val trackedIds = (pendingIds + activeJobs.keys).distinct()
        if (trackedIds.isEmpty()) {
            audioRepository.pauseActiveDownloads()
            emitForegroundState(running = false)
            return@withContext 0
        }

        globalPauseRequested = true
        pausedTrackIds.addAll(trackedIds)
        runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD) }

        // Wait briefly for streaming buffers to flush to .part, then enforce PAUSED in DB
        val jobsSnapshot = activeJobs.values.toList()
        val waitStart = System.currentTimeMillis()
        while (jobsSnapshot.any { it.isActive } && (System.currentTimeMillis() - waitStart) < 550L) {
            delay(35L)
        }
        activeJobs.values.forEach { if (it.isActive) it.cancel() }
        activeJobs.clear()

        for (id in trackedIds) {
            val partial = audioDownloadExecutor.readPartialState(id)
            audioRepository.markPaused(
                trackId = id,
                progress = partial.progress,
                downloadedBytes = partial.downloadedBytes,
                totalBytes = partial.totalBytes
            )
        }
        audioRepository.pauseActiveDownloads()
        releaseLocks()
        emitForegroundState(running = false)
        trackedIds.size
    }

    suspend fun clearActiveQueueKeepingCompleted() {
        val pendingIds = sessionTracker.clearAllSession()
        cancelledTrackIds.addAll(pendingIds)
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        transientRetriesById.clear()
        lastKnownProgressById.clear()
        activeBytesById.clear()
        runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD) }
        releaseLocks()
        withContext(Dispatchers.IO) {
            for (id in pendingIds) {
                deletePartialAndMetaFiles(id)
                audioRepository.clearDownload(id)
            }
        }
        emitForegroundState(running = false)
        queueWakeup.trySend(Unit)
    }

    suspend fun cancelDownload(trackId: String) {
        cancelledTrackIds.add(trackId)
        pausedTrackIds.remove(trackId)
        activeJobs.remove(trackId)?.cancel()
        transientRetriesById.remove(trackId)
        lastKnownProgressById.remove(trackId)
        activeBytesById.remove(trackId)
        workManager.cancelUniqueWork(uniqueWorkName(trackId))

        val finished = sessionTracker.cancelTrack(trackId)
        withContext(Dispatchers.IO) {
            deleteMatchingOfflineFiles(trackId)
        }
        audioRepository.clearDownload(trackId)

        if (finished != null && finished.completedItems.isNotEmpty()) {
            downloadNotificationHelper.showSessionCompletedNotification(finished)
        }
        emitForegroundState(running = hasActiveOrQueuedDownloads())
        queueWakeup.trySend(Unit)
    }

    suspend fun deleteDownloadedTrack(trackId: String) {
        cancelledTrackIds.add(trackId)
        pausedTrackIds.remove(trackId)
        activeJobs.remove(trackId)?.cancel()
        transientRetriesById.remove(trackId)
        lastKnownProgressById.remove(trackId)
        activeBytesById.remove(trackId)
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        sessionTracker.cancelTrack(trackId)

        val track = audioRepository.getTrackById(trackId)
        withContext(Dispatchers.IO) {
            track?.localFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { File(path).delete() }
            }
            deleteMatchingOfflineFiles(trackId)
        }
        audioRepository.clearDownload(trackId)
        emitForegroundState(running = hasActiveOrQueuedDownloads())
        queueWakeup.trySend(Unit)
    }

    suspend fun clearAllDownloads() {
        val pendingIds = sessionTracker.clearAllSession()
        cancelledTrackIds.addAll(pendingIds)
        pausedTrackIds.clear()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        transientRetriesById.clear()
        lastKnownProgressById.clear()
        activeBytesById.clear()
        workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD)
        releaseLocks()
        stopForegroundDownloadService()

        withContext(Dispatchers.IO) {
            val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
            if (offlineDir.exists()) {
                offlineDir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
        audioRepository.clearAllDownloads()
        emitForegroundState(running = false)
        queueWakeup.trySend(Unit)
    }

    fun cancelPendingSystemWorkersImmediate() {
        runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD) }
    }

    suspend fun resetStaleDownloadsOnAppStart() {
        try {
            if (!sessionTracker.hasPendingWork() && activeJobs.isEmpty()) {
                runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD).result.get() }
                // Preserve .part files + metadata and mark interrupted tracks as PAUSED for Resume!
                audioDownloadExecutor.reconcileInterruptedDownloadsOnStartup()
            }
            reconcileDownloadedFilesOnDisk()
        } finally {
            startupCleanupDeferred.complete(Unit)
            sessionTracker.markStartupCleanupDone()
        }
    }

    suspend fun reconcileDownloadedFilesOnDisk(): Int = withContext(Dispatchers.IO) {
        val artifacts = audioRepository.getTracksWithDownloadArtifacts()
        var clearedCount = 0
        for (track in artifacts) {
            val hasRealFile = isRealOfflineFile(track.localFilePath)
            val isGhostDownload = track.downloadStatus == DownloadStatus.DOWNLOADED && !hasRealFile
            val hasOrphanPath = (track.downloadStatus == DownloadStatus.FAILED ||
                track.downloadStatus == DownloadStatus.NONE) &&
                !track.localFilePath.isNullOrBlank() &&
                !hasRealFile
            if (isGhostDownload || hasOrphanPath) {
                audioRepository.clearDownload(track.id)
                clearedCount++
            }
        }
        clearedCount
    }

    suspend fun inspectJunkData(excludeTrackId: String = ""): JunkCleanupSummary = withContext(Dispatchers.IO) {
        val artifacts = audioRepository.getTracksWithDownloadArtifacts()
        val ghostDownloads = artifacts.count { track ->
            track.downloadStatus == DownloadStatus.DOWNLOADED && !isRealOfflineFile(track.localFilePath)
        }
        val hiddenTracks = audioRepository.countOrphanedJunkTracks(excludeTrackId)
        val strayFiles = findStrayOfflineFiles(artifacts)
        JunkCleanupSummary(
            hiddenTrackCount = hiddenTracks,
            ghostDownloadCount = ghostDownloads,
            strayFileCount = strayFiles.size,
            strayBytes = strayFiles.sumOf { it.length() }
        )
    }

    suspend fun cleanupJunkData(excludeTrackId: String = ""): JunkCleanupSummary = withContext(Dispatchers.IO) {
        val ghostDownloads = reconcileDownloadedFilesOnDisk()
        val hiddenTracks = audioRepository.deleteOrphanedJunkTracks(excludeTrackId)
        val remainingArtifacts = audioRepository.getTracksWithDownloadArtifacts()
        val strayFiles = findStrayOfflineFiles(remainingArtifacts)
        var deletedStrayCount = 0
        var deletedStrayBytes = 0L
        for (file in strayFiles) {
            val bytes = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deletedStrayCount++
                deletedStrayBytes += bytes
            }
        }
        JunkCleanupSummary(
            hiddenTrackCount = hiddenTracks,
            ghostDownloadCount = ghostDownloads,
            strayFileCount = deletedStrayCount,
            strayBytes = deletedStrayBytes
        )
    }

    private fun isRealOfflineFile(localFilePath: String?): Boolean {
        val path = localFilePath?.takeIf { it.isNotBlank() } ?: return false
        val file = File(path)
        return file.exists() && file.isFile && file.length() > 0L
    }

    private fun findStrayOfflineFiles(artifacts: List<Track>): List<File> {
        val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return emptyList()

        val validDownloadedPaths = artifacts
            .asSequence()
            .filter { it.downloadStatus == DownloadStatus.DOWNLOADED && isRealOfflineFile(it.localFilePath) }
            .mapNotNull { runCatching { File(it.localFilePath!!).canonicalPath }.getOrNull() }
            .toHashSet()

        val pausedIds = artifacts
            .asSequence()
            .filter { it.downloadStatus == DownloadStatus.PAUSED }
            .map { it.id }

        val protectedBases = (sessionTracker.getAllPendingTrackIds() + activeJobs.keys + pausedIds)
            .mapTo(HashSet()) { AudioDownloadExecutor.safeFileBaseName(it) }

        return offlineDir.listFiles()
            ?.filter { file ->
                if (!file.isFile) return@filter false
                val matchesProtected = protectedBases.any { base -> file.name.startsWith("$base.") }
                if (matchesProtected) return@filter false
                if (file.name.endsWith(".part") || file.name.endsWith(".dlmeta")) return@filter true
                val canonical = runCatching { file.canonicalPath }.getOrNull()
                canonical == null || canonical !in validDownloadedPaths
            }
            ?: emptyList()
    }

    suspend fun getOfflineStorageBytes(): Long = withContext(Dispatchers.IO) {
        val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return@withContext 0L
        offlineDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private fun deleteMatchingOfflineFiles(trackId: String) {
        val safeBase = AudioDownloadExecutor.safeFileBaseName(trackId)
        val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return
        offlineDir.listFiles()
            ?.filter { it.name.startsWith("$safeBase.") }
            ?.forEach { runCatching { it.delete() } }
    }

    private fun deletePartialAndMetaFiles(trackId: String) {
        val safeBase = AudioDownloadExecutor.safeFileBaseName(trackId)
        val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return
        offlineDir.listFiles()
            ?.filter { it.name.startsWith("$safeBase.") && (it.name.endsWith(".part") || it.name.endsWith(".dlmeta")) }
            ?.forEach { runCatching { it.delete() } }
    }

    private fun initLocks() {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PlayIt:DownloadWakeLock")
                ?.apply { setReferenceCounted(false) }

            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val wifiMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm?.createWifiLock(wifiMode, "PlayIt:DownloadWifiLock")
                ?.apply { setReferenceCounted(false) }
        }
    }

    private fun ensureLocksInitialized() {
        if (locksInitialized) return
        synchronized(locksLock) {
            if (locksInitialized) return
            initLocks()
            locksInitialized = true
        }
    }

    private fun acquireLocks() {
        ensureLocksInitialized()
        runCatching {
            wakeLock?.let { if (!it.isHeld) it.acquire(60 * 60 * 1000L) }
            wifiLock?.let { if (!it.isHeld) it.acquire() }
        }
    }

    private fun releaseLocks() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
            wifiLock?.let { if (it.isHeld) it.release() }
        }
    }

    private fun uniqueWorkName(trackId: String): String = "download_$trackId"

    companion object {
        private const val TAG_OFFLINE_DOWNLOAD = "offline_audio_download"
        private const val MAX_CONCURRENT_DOWNLOADS = 2
        private const val MAX_TRANSIENT_RETRIES = 3
    }
}

data class JunkCleanupSummary(
    val hiddenTrackCount: Int = 0,
    val ghostDownloadCount: Int = 0,
    val strayFileCount: Int = 0,
    val strayBytes: Long = 0L
) {
    val totalJunkItems: Int
        get() = hiddenTrackCount + ghostDownloadCount + strayFileCount
    val hasAnyJunk: Boolean
        get() = totalJunkItems > 0
}
