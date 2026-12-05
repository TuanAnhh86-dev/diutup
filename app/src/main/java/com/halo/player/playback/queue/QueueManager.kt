package com.halo.player.playback.queue

import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QueueManager @Inject constructor() {

    private val originalQueue = mutableListOf<Track>()
    private val shuffledIndices = mutableListOf<Int>()
    private var currentIndex: Int = -1

    var isShuffle: Boolean = false
        private set

    var repeatMode: RepeatMode = RepeatMode.OFF
        private set

    fun setQueue(tracks: List<Track>, startIndex: Int = 0) {
        originalQueue.clear()
        originalQueue.addAll(tracks)
        currentIndex = startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
        rebuildShuffledIndices()
    }

    fun getQueue(): List<Track> = originalQueue.toList()

    fun getCurrentTrack(): Track? {
        if (originalQueue.isEmpty() || currentIndex !in originalQueue.indices) return null
        return originalQueue[currentIndex]
    }

    fun getCurrentIndex(): Int = currentIndex

    fun setCurrentIndex(index: Int) {
        if (index in originalQueue.indices) {
            currentIndex = index
        }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        isShuffle = enabled
        if (enabled) {
            rebuildShuffledIndices()
        }
    }

    fun setRepeatMode(mode: RepeatMode) {
        repeatMode = mode
    }

    fun clearQueue() {
        originalQueue.clear()
        shuffledIndices.clear()
        currentIndex = -1
    }

    fun appendTracksIfAbsent(tracks: List<Track>): List<Track> {
        val existingIds = originalQueue.mapTo(HashSet()) { it.id }
        val added = tracks.filter { existingIds.add(it.id) }
        if (added.isNotEmpty()) {
            originalQueue.addAll(added)
            rebuildShuffledIndices()
        }
        return added
    }

    fun toggleShuffle(): Boolean {
        isShuffle = !isShuffle
        if (isShuffle) {
            rebuildShuffledIndices()
        }
        return isShuffle
    }

    fun toggleRepeatMode(): RepeatMode {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        return repeatMode
    }

    fun getNextTrackIndex(): Int? {
        if (originalQueue.isEmpty()) return null

        if (repeatMode == RepeatMode.ONE) {
            return currentIndex
        }

        if (isShuffle) {
            val currentShufflePos = shuffledIndices.indexOf(currentIndex)
            if (currentShufflePos != -1 && currentShufflePos + 1 < shuffledIndices.size) {
                return shuffledIndices[currentShufflePos + 1]
            } else if (repeatMode == RepeatMode.ALL) {
                return shuffledIndices.firstOrNull()
            }
            return null
        } else {
            val nextIndex = currentIndex + 1
            if (nextIndex < originalQueue.size) {
                return nextIndex
            } else if (repeatMode == RepeatMode.ALL) {
                return 0
            }
            return null
        }
    }

    fun getPreviousTrackIndex(): Int? {
        if (originalQueue.isEmpty()) return null

        if (repeatMode == RepeatMode.ONE) {
            return currentIndex
        }

        if (isShuffle) {
            val currentShufflePos = shuffledIndices.indexOf(currentIndex)
            if (currentShufflePos > 0) {
                return shuffledIndices[currentShufflePos - 1]
            } else if (repeatMode == RepeatMode.ALL) {
                return shuffledIndices.lastOrNull()
            }
            return null
        } else {
            val prevIndex = currentIndex - 1
            if (prevIndex >= 0) {
                return prevIndex
            } else if (repeatMode == RepeatMode.ALL) {
                return originalQueue.size - 1
            }
            return null
        }
    }

    private fun rebuildShuffledIndices() {
        shuffledIndices.clear()
        shuffledIndices.addAll(originalQueue.indices)
        if (isShuffle && originalQueue.isNotEmpty()) {
            Collections.shuffle(shuffledIndices)
            // Đảm bảo bài đang phát nằm ở đầu danh sách shuffle
            if (currentIndex in originalQueue.indices) {
                shuffledIndices.remove(currentIndex)
                shuffledIndices.add(0, currentIndex)
            }
        }
    }
}
