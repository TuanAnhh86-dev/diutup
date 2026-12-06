package com.halo.player.download

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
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

/**
 * Orchestrates silent background offline audio downloads while the app remains in memory,
 * backed by non-expedited WorkManager workers without displaying ongoing download progress
 * notifications in the system notification shade. Posts a single consolidated completion
 * notification once every track in the active session finishes.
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
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val transientRetriesById = ConcurrentHashMap<String, Int>()
    private val lastKnownProgressById = ConcurrentHashMap<String, Int>()
    private val startupCleanupDeferred = CompletableDeferred<Unit>()
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observersStarted = AtomicBoolean(false)
    private val wifiOnlyState = MutableStateFlow(false)
    private val queueWakeup = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var queueLoopJob: Job? = null

    private val locksLock = Any()

    @Volatile
    private var locksInitialized = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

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

            if (existing?.downloadStatus == DownloadStatus.DOWNLOADING) {
                continue
            }
            cancelledTrackIds.remove(track.id)
            eligible.add(track)
        }

        if (eligible.isEmpty()) return

        audioRepository.upsertTracksPreservingUserState(eligible)
        for (track in eligible) {
            audioRepository.updateDownloadStatus(track.id, DownloadStatus.QUEUED, 0)
        }

        if (sessionTracker.enqueue(eligible)) {
            downloadNotificationHelper.ensureChannels()
            ensureObserversStarted()
            enqueueSilentWorkerBackup(eligible)
            ensureQueueLoopRunning()
            queueWakeup.trySend(Unit)
        }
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
                if (!sessionTracker.hasPendingWork() && activeJobs.isEmpty()) {
                    break
                }

                val wifiOnly = wifiOnlyState.value
                if (!networkMonitor.isEligibleNow(wifiOnly)) {
                    releaseLocks()
                    while ((sessionTracker.hasPendingWork() || activeJobs.isNotEmpty()) &&
                        !networkMonitor.isEligibleNow(wifiOnlyState.value)
                    ) {
                        queueWakeup.receive()
                    }
                    continue
                }

                while (activeJobs.size < MAX_CONCURRENT_DOWNLOADS &&
                    networkMonitor.isEligibleNow(wifiOnlyState.value)
                ) {
                    val nextTrack = sessionTracker.pollNextQueuedTrack() ?: break
                    if (isTrackCancelled(nextTrack.id)) {
                        sessionTracker.cancelTrack(nextTrack.id)
                        continue
                    }

                    acquireLocks()
                    val job = managerScope.launch(Dispatchers.IO) {
                        executeTrackJob(nextTrack)
                    }
                    activeJobs[nextTrack.id] = job
                }

                if (!sessionTracker.hasPendingWork() && activeJobs.isEmpty()) {
                    break
                }

                queueWakeup.receive()
            }
        } finally {
            releaseLocks()
            queueLoopJob = null
            if (sessionTracker.hasPendingWork() || activeJobs.isNotEmpty()) {
                ensureQueueLoopRunning()
            } else {
                networkMonitor.stopMonitoring()
            }
        }
    }

    private suspend fun executeTrackJob(track: Track) {
        var finishedSession: FinishedDownloadSession? = null
        try {
            val quality = preferences.audioDownloadQualityFlow.first()
            val savedProgress = lastKnownProgressById[track.id] ?: 0
            val outcome = audioDownloadExecutor.executeDownload(
                track = track,
                audioQuality = quality,
                initialProgress = savedProgress,
                shouldAbort = {
                    isTrackCancelled(track.id) ||
                        (wifiOnlyState.value && !networkMonitor.state.value.hasWifi)
                },
                onMetadataResolved = { title, artist ->
                    sessionTracker.updateTrackMetadata(track.id, title, artist)
                },
                onProgress = { percent ->
                    lastKnownProgressById[track.id] = percent
                    sessionTracker.updateProgress(track.id, percent)
                }
            )

            when (outcome) {
                is DownloadExecutionOutcome.Success -> {
                    transientRetriesById.remove(track.id)
                    lastKnownProgressById.remove(track.id)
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
                    workManager.cancelUniqueWork(uniqueWorkName(track.id))
                    finishedSession = sessionTracker.markCompletedIfPending(
                        trackId = track.id,
                        finalTitle = outcome.title,
                        finalArtist = outcome.artist
                    )
                }
                is DownloadExecutionOutcome.TransientNetworkFailure -> {
                    val resumeProgress = outcome.lastProgress.coerceIn(0, 99)
                    lastKnownProgressById[track.id] = resumeProgress
                    val netEligible = networkMonitor.isEligibleNow(wifiOnlyState.value)
                    if (!netEligible) {
                        transientRetriesById.remove(track.id)
                        sessionTracker.requeueActiveTrack(track.id, front = true)
                        audioRepository.updateDownloadStatus(track.id, DownloadStatus.QUEUED, resumeProgress)
                    } else {
                        val attempt = (transientRetriesById[track.id] ?: 0) + 1
                        if (attempt <= MAX_TRANSIENT_RETRIES) {
                            transientRetriesById[track.id] = attempt
                            sessionTracker.requeueActiveTrack(track.id, front = true)
                            audioRepository.updateDownloadStatus(track.id, DownloadStatus.QUEUED, resumeProgress)
                            delay(2_000L * attempt)
                        } else {
                            transientRetriesById.remove(track.id)
                            lastKnownProgressById.remove(track.id)
                            workManager.cancelUniqueWork(uniqueWorkName(track.id))
                            val errMsg = "Không tải được \"${track.title}\": ${outcome.reason ?: "Lỗi kết nối mạng"}"
                            audioRepository.updateDownloadStatus(track.id, DownloadStatus.FAILED, 0)
                            finishedSession = sessionTracker.markFailedIfPending(track.id, errMsg)
                        }
                    }
                }
                is DownloadExecutionOutcome.PermanentFailure -> {
                    transientRetriesById.remove(track.id)
                    lastKnownProgressById.remove(track.id)
                    workManager.cancelUniqueWork(uniqueWorkName(track.id))
                    audioRepository.updateDownloadStatus(track.id, DownloadStatus.FAILED, 0)
                    finishedSession = sessionTracker.markFailedIfPending(track.id, outcome.message)
                }
            }
        } catch (e: CancellationException) {
            val pausedForNetwork = !isTrackCancelled(track.id) &&
                !networkMonitor.isEligibleNow(wifiOnlyState.value)
            val resumeProgress = lastKnownProgressById[track.id] ?: 0
            if (pausedForNetwork) {
                sessionTracker.requeueActiveTrack(track.id, front = true)
                audioRepository.updateDownloadStatus(track.id, DownloadStatus.QUEUED, resumeProgress)
            } else if (!isTrackCancelled(track.id)) {
                lastKnownProgressById.remove(track.id)
                audioRepository.updateDownloadStatus(track.id, DownloadStatus.NONE, 0)
            }
        } finally {
            activeJobs.remove(track.id)
            if (finishedSession != null && finishedSession.completedItems.isNotEmpty()) {
                downloadNotificationHelper.showSessionCompletedNotification(finishedSession)
            }
            queueWakeup.trySend(Unit)
        }
    }

    fun isTrackCancelled(trackId: String): Boolean = cancelledTrackIds.contains(trackId)

    suspend fun cancelDownload(trackId: String) {
        cancelledTrackIds.add(trackId)
        activeJobs.remove(trackId)?.cancel()
        transientRetriesById.remove(trackId)
        lastKnownProgressById.remove(trackId)
        workManager.cancelUniqueWork(uniqueWorkName(trackId))

        val finished = sessionTracker.cancelTrack(trackId)
        withContext(Dispatchers.IO) {
            deleteMatchingOfflineFiles(trackId)
        }
        audioRepository.clearDownload(trackId)

        if (finished != null && finished.completedItems.isNotEmpty()) {
            downloadNotificationHelper.showSessionCompletedNotification(finished)
        }
        queueWakeup.trySend(Unit)
    }

    suspend fun deleteDownloadedTrack(trackId: String) {
        cancelledTrackIds.add(trackId)
        activeJobs.remove(trackId)?.cancel()
        transientRetriesById.remove(trackId)
        lastKnownProgressById.remove(trackId)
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
        queueWakeup.trySend(Unit)
    }

    suspend fun clearAllDownloads() {
        val pendingIds = sessionTracker.clearAllSession()
        cancelledTrackIds.addAll(pendingIds)
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        transientRetriesById.clear()
        lastKnownProgressById.clear()
        workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD)
        releaseLocks()

        withContext(Dispatchers.IO) {
            val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
            if (offlineDir.exists()) {
                offlineDir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
        audioRepository.clearAllDownloads()
        queueWakeup.trySend(Unit)
    }

    fun cancelPendingSystemWorkersImmediate() {
        runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD) }
    }

    suspend fun resetStaleDownloadsOnAppStart() {
        try {
            if (!sessionTracker.hasPendingWork() && activeJobs.isEmpty()) {
                runCatching { workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD).result.get() }
                withContext(Dispatchers.IO) {
                    deletePartialTempFiles()
                }
                audioRepository.resetInterruptedDownloads()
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

        val protectedBases = (sessionTracker.getAllPendingTrackIds() + activeJobs.keys)
            .mapTo(HashSet()) { AudioDownloadExecutor.safeFileBaseName(it) }

        return offlineDir.listFiles()
            ?.filter { file ->
                if (!file.isFile) return@filter false
                val matchesProtected = protectedBases.any { base -> file.name.startsWith("$base.") }
                if (matchesProtected) return@filter false
                if (file.name.endsWith(".part")) return@filter true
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

    private fun deletePartialTempFiles() {
        val offlineDir = File(context.filesDir, AudioDownloadExecutor.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return
        offlineDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".part") }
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
