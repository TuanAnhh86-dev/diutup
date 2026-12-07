package com.halo.player

import com.halo.player.core.database.dao.PlaylistDao
import com.halo.player.domain.model.MergePlaylistsResult
import com.halo.player.ui.library.LibraryViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistMergeTest {

    @Test
    fun computeTracksToAppendForMerge_preservesOrderAndSkipsDuplicates() {
        val sourceIds = listOf("t2", "t3", "t4", "t3", "t5")
        val targetExisting = setOf("t1", "t2")

        val (toAppend, skipped) = PlaylistDao.computeTracksToAppendForMerge(sourceIds, targetExisting)

        assertEquals(listOf("t3", "t4", "t5"), toAppend)
        assertEquals(2, skipped)
    }

    @Test
    fun computeTracksToAppendForMerge_returnsEmptyWhenAllDuplicatesOrEmptySource() {
        val (allDupAppend, allDupSkipped) = PlaylistDao.computeTracksToAppendForMerge(
            sourceTrackIds = listOf("t1", "t2"),
            existingTargetIds = setOf("t1", "t2", "t3")
        )
        assertTrue(allDupAppend.isEmpty())
        assertEquals(2, allDupSkipped)

        val (emptyAppend, emptySkipped) = PlaylistDao.computeTracksToAppendForMerge(
            sourceTrackIds = emptyList(),
            existingTargetIds = setOf("t1")
        )
        assertTrue(emptyAppend.isEmpty())
        assertEquals(0, emptySkipped)
    }

    @Test
    fun formatMergeMessage_coversAllMergeOutcomes() {
        assertEquals(
            "Đã gộp 3 bài từ \"Mix 1\" vào \"Chill\" (bỏ qua 2 bài trùng).",
            LibraryViewModel.formatMergeMessage(
                sourceName = "Mix 1",
                targetName = "Chill",
                result = MergePlaylistsResult(addedCount = 3, skippedDuplicates = 2, deletedSource = true)
            )
        )
        assertEquals(
            "Đã gộp 4 bài từ \"Mix 1\" vào \"Chill\".",
            LibraryViewModel.formatMergeMessage(
                sourceName = "Mix 1",
                targetName = "Chill",
                result = MergePlaylistsResult(addedCount = 4, skippedDuplicates = 0, deletedSource = false)
            )
        )
        assertEquals(
            "\"Chill\" đã có sẵn toàn bộ 2 bài của \"Mix 1\".",
            LibraryViewModel.formatMergeMessage(
                sourceName = "Mix 1",
                targetName = "Chill",
                result = MergePlaylistsResult(addedCount = 0, skippedDuplicates = 2, deletedSource = true)
            )
        )
        assertEquals(
            "Đã gộp và xóa danh sách trống \"Mix 1\".",
            LibraryViewModel.formatMergeMessage(
                sourceName = "Mix 1",
                targetName = "Chill",
                result = MergePlaylistsResult(addedCount = 0, skippedDuplicates = 0, deletedSource = true)
            )
        )
    }
}
