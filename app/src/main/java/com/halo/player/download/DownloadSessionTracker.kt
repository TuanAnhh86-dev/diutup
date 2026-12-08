package com.halo.player.download

import com.halo.player.domain.model.Track
import kotlinx.coroutines.CompletableDeferred
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SessionCompletedItem(
    val trackId: String,
    val title: String,
    val artist: String
)

data class SessionFailedItem(
    val trackId: String,
    val title: String,
    val errorMessage: String
)

data class DownloadSessionSnapshot(
    val sessionId: Long,
    val totalInSession: Int,
    val queuedCount: Int,
    val activeCount: Int,
    val activeTitle: String?,
    val overallPercent: Int,
    val completedCount: Int,
    val failedCount: Int,
    val completedItems: List<SessionCompletedItem>,
    val failedItems: List<SessionFailedItem>
)

data class FinishedDownloadSession(
    val sessionId: Long,
    val completedItems: List<SessionCompletedItem>,
    val failedItems: List<SessionFailedItem>
)

/**
 * Coordinates the lifecycle of tracks queued together in a single download session so
 * concurrent or sequential taps before finishing share progress and produce a single
 * consolidated "same-session completed" summary notification when all work ends.
 */
@Singleton
class DownloadSessionTracker @Inject constructor() {

    val processSessionToken: String = UUID.randomUUID().toString()
    private val startupCleanupDeferred = CompletableDeferred<Unit>()
    private val lock = Any()

    fun markStartupCleanupDone() {
        if (!startupCleanupDeferred.isCompleted) {
            startupCleanupDeferred.complete(Unit)
        }
    }

    suspend fun awaitStartupCleanup() {
        if (!startupCleanupDeferred.isCompleted) {
            startupCleanupDeferred.await()
        }
    }

    private var sessionId: Long = 0L
    private val orderedSessionIds = LinkedHashSet<String>()
    private val tracksById = LinkedHashMap<String, Track>()
    private val queuedIds = ArrayDeque<String>()
    private val queuedIdSet = HashSet<String>()
    private val activeIds = LinkedHashSet<String>()
    private val progressById = HashMap<String, Int>()
    private var progressSum = 0
    private val completedById = LinkedHashMap<String, SessionCompletedItem>()
    private val failedById = LinkedHashMap<String, SessionFailedItem>()

    fun enqueue(tracks: List<Track>): Boolean = synchronized(lock) {
        if (tracks.isEmpty()) return false

        val hasLiveWork = queuedIds.isNotEmpty() || activeIds.isNotEmpty()
        if (!hasLiveWork) {
            resetSessionStateLocked()
            sessionId += 1L
        }

        var addedAny = false
        for (track in tracks) {
            tracksById[track.id] = track
            if (track.id !in queuedIdSet && track.id !in activeIds) {
                if (orderedSessionIds.add(track.id)) {
                    progressById[track.id] = 0
                } else {
                    progressSum -= progressById[track.id] ?: 0
                    progressById[track.id] = 0
                }
                completedById.remove(track.id)
                failedById.remove(track.id)
                queuedIds.addLast(track.id)
                queuedIdSet.add(track.id)
                addedAny = true
            }
        }
        addedAny || queuedIds.isNotEmpty() || activeIds.isNotEmpty()
    }

    fun pollNextQueuedTrack(): Track? = synchronized(lock) {
        while (queuedIds.isNotEmpty()) {
            val nextId = queuedIds.removeFirst()
            queuedIdSet.remove(nextId)
            val track = tracksById[nextId]
            if (track != null) {
                activeIds.add(nextId)
                progressById.putIfAbsent(nextId, 0)
                return track
            }
        }
        null
    }

    fun getAllPendingTrackIds(): List<String> = synchronized(lock) {
        (activeIds.toList() + queuedIds.toList()).distinct()
    }

    fun hasPendingWork(): Boolean = synchronized(lock) {
        queuedIds.isNotEmpty() || activeIds.isNotEmpty()
    }

    fun updateTrackMetadata(trackId: String, title: String, artist: String) {
        synchronized(lock) {
            val current = tracksById[trackId] ?: return@synchronized
            val resolvedTitle = title.ifBlank { current.title }
            val resolvedArtist = artist.ifBlank { current.artist }
            tracksById[trackId] = current.copy(title = resolvedTitle, artist = resolvedArtist)
            completedById[trackId]?.let { existing ->
                completedById[trackId] = existing.copy(title = resolvedTitle, artist = resolvedArtist)
            }
        }
    }

    fun updateProgress(trackId: String, percent: Int) = synchronized(lock) {
        if (activeIds.contains(trackId) || trackId in queuedIdSet) {
            val updated = percent.coerceIn(0, 99)
            val previous = progressById.put(trackId, updated) ?: 0
            progressSum += updated - previous
        }
    }

    fun requeueActiveTrack(trackId: String, front: Boolean = true) = synchronized(lock) {
        if (!activeIds.remove(trackId)) return
        val previous = progressById.put(trackId, 0) ?: 0
        progressSum -= previous
        if (queuedIdSet.add(trackId)) {
            if (front) {
                queuedIds.addFirst(trackId)
            } else {
                queuedIds.addLast(trackId)
            }
        }
    }

    fun claimTrackForWorker(trackId: String): Boolean = synchronized(lock) {
        if (activeIds.contains(trackId)) return true
        if (queuedIdSet.remove(trackId)) {
            queuedIds.remove(trackId)
            activeIds.add(trackId)
            progressById.putIfAbsent(trackId, 0)
            return true
        }
        false
    }

    fun isTrackPending(trackId: String): Boolean = synchronized(lock) {
        activeIds.contains(trackId) || trackId in queuedIdSet
    }

    fun isTrackTracked(trackId: String): Boolean = synchronized(lock) {
        activeIds.contains(trackId) || trackId in queuedIdSet || orderedSessionIds.contains(trackId)
    }

    fun pruneQueuedOutsideScope(allowedIds: Set<String>): List<String> = synchronized(lock) {
        if (queuedIds.isEmpty()) return emptyList()
        val staleIds = queuedIds.filter { it !in allowedIds }.distinct()
        for (id in staleIds) {
            queuedIds.remove(id)
            queuedIdSet.remove(id)
            if (!activeIds.contains(id)) {
                if (orderedSessionIds.remove(id)) {
                    progressSum -= progressById[id] ?: 0
                }
                tracksById.remove(id)
                progressById.remove(id)
                completedById.remove(id)
                failedById.remove(id)
            }
        }
        staleIds
    }

    fun markCompletedIfPending(
        trackId: String,
        finalTitle: String? = null,
        finalArtist: String? = null
    ): FinishedDownloadSession? = synchronized(lock) {
        if (!activeIds.contains(trackId) && trackId !in queuedIdSet) {
            return null
        }
        markCompleted(trackId, finalTitle, finalArtist)
    }

    fun markFailedIfPending(trackId: String, errorMessage: String): FinishedDownloadSession? =
        synchronized(lock) {
            if (!activeIds.contains(trackId) && trackId !in queuedIdSet) {
                return null
            }
            markFailed(trackId, errorMessage)
        }

    fun markCompleted(trackId: String, finalTitle: String? = null, finalArtist: String? = null): FinishedDownloadSession? =
        synchronized(lock) {
            activeIds.remove(trackId)
            queuedIds.remove(trackId)
            queuedIdSet.remove(trackId)
            val baseTrack = tracksById[trackId]
            val title = finalTitle?.takeIf { it.isNotBlank() } ?: baseTrack?.title ?: "Video"
            val artist = finalArtist?.takeIf { it.isNotBlank() } ?: baseTrack?.artist ?: ""
            if (baseTrack != null) {
                tracksById[trackId] = baseTrack.copy(title = title, artist = artist)
            }
            if (trackId in orderedSessionIds) {
                progressSum += 100 - (progressById[trackId] ?: 0)
            }
            progressById[trackId] = 100
            failedById.remove(trackId)
            completedById[trackId] = SessionCompletedItem(trackId = trackId, title = title, artist = artist)
            finalizeIfSessionDoneLocked()
        }

    fun markFailed(trackId: String, errorMessage: String): FinishedDownloadSession? = synchronized(lock) {
        activeIds.remove(trackId)
        queuedIds.remove(trackId)
        queuedIdSet.remove(trackId)
        val baseTrack = tracksById[trackId]
        val title = baseTrack?.title ?: "Video"
        if (trackId in orderedSessionIds) {
            progressSum += 100 - (progressById[trackId] ?: 0)
        }
        progressById[trackId] = 100
        completedById.remove(trackId)
        failedById[trackId] = SessionFailedItem(trackId = trackId, title = title, errorMessage = errorMessage)
        finalizeIfSessionDoneLocked()
    }

    fun pauseTrack(trackId: String): Boolean = synchronized(lock) {
        val removedActive = activeIds.remove(trackId)
        val removedQueued = queuedIds.remove(trackId)
        queuedIdSet.remove(trackId)
        if (orderedSessionIds.remove(trackId)) {
            progressSum -= progressById[trackId] ?: 0
        }
        tracksById.remove(trackId)
        progressById.remove(trackId)
        completedById.remove(trackId)
        failedById.remove(trackId)
        if (!activeIds.isNotEmpty() && !queuedIds.isNotEmpty()) {
            // Do not emit session-completed notification when paused before completion
            if (completedById.isEmpty() && failedById.isEmpty()) {
                resetSessionStateLocked()
            }
        }
        removedActive || removedQueued
    }

    fun pauseAllSession(): List<String> = synchronized(lock) {
        val paused = (activeIds.toList() + queuedIds.toList()).distinct()
        resetSessionStateLocked()
        paused
    }

    fun cancelTrack(trackId: String): FinishedDownloadSession? = synchronized(lock) {
        activeIds.remove(trackId)
        queuedIds.remove(trackId)
        queuedIdSet.remove(trackId)
        if (orderedSessionIds.remove(trackId)) {
            progressSum -= progressById[trackId] ?: 0
        }
        tracksById.remove(trackId)
        progressById.remove(trackId)
        completedById.remove(trackId)
        failedById.remove(trackId)
        finalizeIfSessionDoneLocked()
    }

    fun clearAllSession(): List<String> = synchronized(lock) {
        val pending = (activeIds.toList() + queuedIds.toList()).distinct()
        resetSessionStateLocked()
        pending
    }

    fun snapshot(): DownloadSessionSnapshot = synchronized(lock) {
        val orderedCompleted = orderedSessionIds.mapNotNull { completedById[it] }
        val orderedFailed = orderedSessionIds.mapNotNull { failedById[it] }
        val total = orderedSessionIds.size
        val overallPercent = if (total > 0) (progressSum / total).coerceIn(0, 100) else 0
        val activeTitle = activeIds.firstOrNull()?.let { tracksById[it]?.title }
            ?: queuedIds.firstOrNull()?.let { tracksById[it]?.title }

        DownloadSessionSnapshot(
            sessionId = sessionId,
            totalInSession = total,
            queuedCount = queuedIds.size,
            activeCount = activeIds.size,
            activeTitle = activeTitle,
            overallPercent = overallPercent,
            completedCount = orderedCompleted.size,
            failedCount = orderedFailed.size,
            completedItems = orderedCompleted,
            failedItems = orderedFailed
        )
    }

    private fun finalizeIfSessionDoneLocked(): FinishedDownloadSession? {
        if (activeIds.isNotEmpty() || queuedIds.isNotEmpty()) {
            return null
        }
        val orderedCompleted = orderedSessionIds.mapNotNull { completedById[it] }
        val orderedFailed = orderedSessionIds.mapNotNull { failedById[it] }
        val finished = if (orderedCompleted.isNotEmpty() || orderedFailed.isNotEmpty()) {
            FinishedDownloadSession(
                sessionId = sessionId,
                completedItems = orderedCompleted,
                failedItems = orderedFailed
            )
        } else {
            null
        }
        resetSessionStateLocked()
        return finished
    }

    private fun resetSessionStateLocked() {
        orderedSessionIds.clear()
        tracksById.clear()
        queuedIds.clear()
        queuedIdSet.clear()
        activeIds.clear()
        progressById.clear()
        progressSum = 0
        completedById.clear()
        failedById.clear()
    }
}
