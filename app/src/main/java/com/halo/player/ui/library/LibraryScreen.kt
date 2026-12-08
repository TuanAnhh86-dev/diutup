package com.halo.player.ui.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.ui.components.PlayItPullToRefreshContainer
import com.halo.player.ui.components.PlayItSoundFeedback
import com.halo.player.ui.components.TrackItem
import com.halo.player.ui.components.TrackOptionsDropdownMenu
import kotlinx.coroutines.delay
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.DividerColor
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    onNavigateToPlayer: () -> Unit,
    onOpenPlaylist: (Long) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {},
    openDownloadedTabTrigger: Int = 0
) {
    val downloadedTracks by libraryViewModel.downloadedTracks.collectAsState()
    val favoriteTracks by libraryViewModel.favoriteTracks.collectAsState()
    val playlists by libraryViewModel.playlists.collectAsState()
    val history by libraryViewModel.history.collectAsState()
    val isRefreshing by libraryViewModel.isRefreshing.collectAsState()
    val queueSyncMessage by libraryViewModel.queueSyncMessage.collectAsState()
    val playbackState by playbackViewModel.playbackUiState.collectAsState()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabTitles = listOf("Playlists", "Đã tải", "Yêu thích", "Lịch sử")

    LaunchedEffect(openDownloadedTabTrigger) {
        if (openDownloadedTabTrigger > 0) {
            selectedTabIndex = 1
        }
    }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val playlistsLazyListState = rememberLazyListState()
    var draggedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var draggingOffsetX by remember { mutableFloatStateOf(0f) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    var hoveredTargetPlaylistId by remember { mutableStateOf<Long?>(null) }
    var pendingMergePair by remember { mutableStateOf<Pair<Playlist, Playlist>?>(null) }

    fun updateHoveredMergeTarget() {
        val activeId = draggedPlaylistId ?: run {
            hoveredTargetPlaylistId = null
            return
        }
        val visibleItems = playlistsLazyListState.layoutInfo.visibleItemsInfo
        val draggedInfo = visibleItems.firstOrNull { it.key == activeId } ?: return
        val dragCenterY = draggedInfo.offset + draggedInfo.size / 2f + draggingOffsetY

        val target = visibleItems.firstOrNull { info ->
            val candidateId = info.key as? Long ?: return@firstOrNull false
            candidateId != activeId &&
                dragCenterY >= info.offset + info.size * 0.12f &&
                dragCenterY <= info.offset + info.size * 0.88f
        }?.key as? Long

        if (target != hoveredTargetPlaylistId) {
            hoveredTargetPlaylistId = target
            if (target != null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun startPlaylistDrag(playlistId: Long) {
        if (playlists.size <= 1) return
        draggedPlaylistId = playlistId
        draggingOffsetX = 0f
        draggingOffsetY = 0f
        hoveredTargetPlaylistId = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun onPlaylistDragDelta(deltaX: Float, deltaY: Float) {
        if (draggedPlaylistId == null) return
        draggingOffsetX += deltaX * 0.35f
        draggingOffsetY += deltaY
        updateHoveredMergeTarget()
    }

    fun finishPlaylistDrag() {
        val activeId = draggedPlaylistId ?: return
        val targetId = hoveredTargetPlaylistId
        draggedPlaylistId = null
        draggingOffsetX = 0f
        draggingOffsetY = 0f
        hoveredTargetPlaylistId = null

        if (targetId != null && targetId != activeId) {
            val source = playlists.firstOrNull { it.id == activeId }
            val target = playlists.firstOrNull { it.id == targetId }
            if (source != null && target != null) {
                pendingMergePair = source to target
                PlayItSoundFeedback.playSoftTick(context)
            }
        }
    }

    LaunchedEffect(draggedPlaylistId) {
        val activeId = draggedPlaylistId ?: return@LaunchedEffect
        while (draggedPlaylistId == activeId) {
            val info = playlistsLazyListState.layoutInfo
            val draggedInfo = info.visibleItemsInfo.firstOrNull { it.key == activeId }
            if (draggedInfo != null) {
                val top = draggedInfo.offset + draggingOffsetY
                val bottom = top + draggedInfo.size
                val viewportTop = info.viewportStartOffset.toFloat()
                val viewportBottom = info.viewportEndOffset.toFloat()
                val edgeThreshold = 130f
                val scrollStep = when {
                    top < viewportTop + edgeThreshold -> -16f
                    bottom > viewportBottom - edgeThreshold -> 16f
                    else -> 0f
                }
                if (scrollStep != 0f) {
                    val consumed = playlistsLazyListState.scrollBy(scrollStep)
                    if (consumed != 0f) {
                        draggingOffsetY += consumed
                        updateHoveredMergeTarget()
                    }
                }
            }
            delay(16L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Text(
            text = "Thư viện",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
            modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 10.dp)
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            TabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                containerColor = DarkBackground,
                contentColor = TextPrimary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier
                            .tabIndicatorOffset(tabPositions[selectedTabIndex])
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                        height = 2.5.dp,
                        color = OfflineGreen
                    )
                },
                divider = {}
            ) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (selectedTabIndex == index) OfflineGreen else TextSecondary,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = DividerColor, thickness = 1.dp)
        }

        PlayItPullToRefreshContainer(
            isRefreshing = isRefreshing,
            onRefresh = {
                libraryViewModel.refreshLibrary()
            },
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            when (selectedTabIndex) {
                0 -> {
                    // Playlists
                    LazyColumn(
                        state = playlistsLazyListState,
                        userScrollEnabled = draggedPlaylistId == null,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)
                    ) {
                        queueSyncMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                            item(key = "queue_sync_banner") {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudSync,
                                            contentDescription = null,
                                            tint = OfflineGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = msg,
                                            color = TextPrimary,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { libraryViewModel.dismissQueueSyncMessage() },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Đóng",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "playlist_actions") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = if (playlists.size > 1) 8.dp else 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showCreatePlaylistDialog = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.Black)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Tạo playlist",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { libraryViewModel.refreshLibrary() },
                                    enabled = !isRefreshing,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = OfflineGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Đồng bộ Drive", color = TextPrimary)
                                }
                            }
                        }

                        if (playlists.size > 1) {
                            item(key = "merge_hint") {
                                Text(
                                    text = "Giữ hoặc kéo ≡ thả vào playlist khác để gộp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(bottom = 10.dp, start = 2.dp)
                                )
                            }
                        }

                        if (playlists.isEmpty()) {
                            item(key = "playlists_empty") {
                                Text(
                                    text = "Chưa có danh sách phát nào. Tạo một playlist để gom bài hát nghe ngoại tuyến.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 20.dp)
                                )
                            }
                        } else {
                            items(playlists, key = { it.id }) { playlist ->
                                val isDraggingThis = draggedPlaylistId == playlist.id
                                val isDropTarget = hoveredTargetPlaylistId == playlist.id && draggedPlaylistId != null
                                val canDragToMerge = playlists.size > 1

                                PlaylistItem(
                                    playlist = playlist,
                                    canDragToMerge = canDragToMerge,
                                    isDragging = isDraggingThis,
                                    isDropTarget = isDropTarget,
                                    draggingOffsetX = if (isDraggingThis) draggingOffsetX else 0f,
                                    draggingOffsetY = if (isDraggingThis) draggingOffsetY else 0f,
                                    onStartDrag = { startPlaylistDrag(playlist.id) },
                                    onDragDelta = { dx, dy -> onPlaylistDragDelta(dx, dy) },
                                    onFinishDrag = { finishPlaylistDrag() },
                                    onClick = {
                                        if (draggedPlaylistId == null) {
                                            onOpenPlaylist(playlist.id)
                                        }
                                    },
                                    onDelete = { libraryViewModel.deletePlaylist(playlist.id) },
                                    modifier = Modifier
                                        .zIndex(if (isDraggingThis) 10f else 0f)
                                        .animateItem()
                                )
                            }
                        }
                    }
                }
                1 -> {
                    // Downloaded Offline Tracks
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (downloadedTracks.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${downloadedTracks.size} bài đã lưu ngoại tuyến",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary
                                    )
                                    Button(
                                        onClick = {
                                            playbackViewModel.playQueue(downloadedTracks, 0)
                                            onNavigateToPlayer()
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Phát tất cả", color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (downloadedTracks.isEmpty()) {
                            item {
                                Text(
                                    text = "Chưa có âm thanh YouTube nào được tải về.\nNhấn nút Tải xuống trên bài hát bất kỳ để nghe không cần mạng.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            itemsIndexed(downloadedTracks, key = { _, t -> t.id }) { index, track ->
                                var showDownloadedMenu by remember(track.id) { mutableStateOf(false) }
                                TrackItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        playbackViewModel.playQueue(downloadedTracks, index)
                                        onNavigateToPlayer()
                                    },
                                    onDownloadClick = {},
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onMoreClick = { showDownloadedMenu = true },
                                    moreMenuContent = {
                                        TrackOptionsDropdownMenu(
                                            expanded = showDownloadedMenu,
                                            track = track,
                                            onDismiss = { showDownloadedMenu = false },
                                            onAddToPlaylist = { onAddToPlaylist(track) },
                                            onDeleteDownload = {
                                                libraryViewModel.deleteDownloadedTrack(track.id)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                2 -> {
                    // Favorites
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (favoriteTracks.isEmpty()) {
                            item {
                                Text(
                                    text = "Chưa có bài hát yêu thích nào",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            itemsIndexed(favoriteTracks, key = { _, t -> t.id }) { index, track ->
                                var showFavoriteMenu by remember(track.id) { mutableStateOf(false) }
                                TrackItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        playbackViewModel.playQueue(favoriteTracks, index)
                                        onNavigateToPlayer()
                                    },
                                    onDownloadClick = {
                                        when (track.downloadStatus) {
                                            DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                                                libraryViewModel.pauseDownload(track.id)
                                            }
                                            DownloadStatus.PAUSED -> {
                                                libraryViewModel.resumeDownload(track)
                                            }
                                            DownloadStatus.DOWNLOADED -> Unit
                                            else -> libraryViewModel.downloadTrack(track)
                                        }
                                    },
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onMoreClick = { showFavoriteMenu = true },
                                    moreMenuContent = {
                                        TrackOptionsDropdownMenu(
                                            expanded = showFavoriteMenu,
                                            track = track,
                                            onDismiss = { showFavoriteMenu = false },
                                            onAddToPlaylist = { onAddToPlaylist(track) },
                                            onDownload = { libraryViewModel.resumeDownload(track) },
                                            onCancelPartialDownload = { libraryViewModel.cancelDownload(track.id) },
                                            onDeleteDownload = {
                                                libraryViewModel.deleteDownloadedTrack(track.id)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                3 -> {
                    // History
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (history.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { libraryViewModel.clearHistory() }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = TextSecondary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Xóa lịch sử", color = TextSecondary)
                                    }
                                }
                            }
                        }

                        if (history.isEmpty()) {
                            item {
                                Text(
                                    text = "Chưa có lịch sử nghe nhạc",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            items(history, key = { it.id }) { track ->
                                var showHistoryMenu by remember(track.id) { mutableStateOf(false) }
                                TrackItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        playbackViewModel.playTrack(track)
                                        onNavigateToPlayer()
                                    },
                                    onDownloadClick = {
                                        when (track.downloadStatus) {
                                            DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                                                libraryViewModel.pauseDownload(track.id)
                                            }
                                            DownloadStatus.PAUSED -> {
                                                libraryViewModel.resumeDownload(track)
                                            }
                                            DownloadStatus.DOWNLOADED -> Unit
                                            else -> libraryViewModel.downloadTrack(track)
                                        }
                                    },
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onMoreClick = { showHistoryMenu = true },
                                    moreMenuContent = {
                                        TrackOptionsDropdownMenu(
                                            expanded = showHistoryMenu,
                                            track = track,
                                            onDismiss = { showHistoryMenu = false },
                                            onAddToPlaylist = { onAddToPlaylist(track) },
                                            onDownload = { libraryViewModel.resumeDownload(track) },
                                            onCancelPartialDownload = { libraryViewModel.cancelDownload(track.id) },
                                            onDeleteDownload = {
                                                libraryViewModel.deleteDownloadedTrack(track.id)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = { name ->
                libraryViewModel.createPlaylist(name)
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }

    pendingMergePair?.let { (sourcePlaylist, targetPlaylist) ->
        var deleteSourceAfterMerge by remember(sourcePlaylist.id, targetPlaylist.id) {
            mutableStateOf(true)
        }
        AlertDialog(
            onDismissRequest = { pendingMergePair = null },
            title = { Text("Gộp danh sách phát", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Gộp ${sourcePlaylist.trackCount} bài hát từ \"${sourcePlaylist.name}\" vào \"${targetPlaylist.name}\"? Bài hát trùng sẽ tự động được bỏ qua.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { deleteSourceAfterMerge = !deleteSourceAfterMerge }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deleteSourceAfterMerge,
                            onCheckedChange = { deleteSourceAfterMerge = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = OfflineGreen,
                                checkmarkColor = Color.Black,
                                uncheckedColor = TextSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Xóa \"${sourcePlaylist.name}\" sau khi gộp",
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        libraryViewModel.mergePlaylists(
                            sourcePlaylist = sourcePlaylist,
                            targetPlaylist = targetPlaylist,
                            deleteSource = deleteSourceAfterMerge
                        )
                        pendingMergePair = null
                    }
                ) {
                    Text("Gộp ngay", color = OfflineGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMergePair = null }) {
                    Text("Hủy", color = TextSecondary)
                }
            },
            containerColor = DarkSurfaceVariant
        )
    }
}

@Composable
fun PlaylistItem(
    playlist: Playlist,
    canDragToMerge: Boolean = false,
    isDragging: Boolean = false,
    isDropTarget: Boolean = false,
    draggingOffsetX: Float = 0f,
    draggingOffsetY: Float = 0f,
    onStartDrag: () -> Unit = {},
    onDragDelta: (Float, Float) -> Unit = { _, _ -> },
    onFinishDrag: () -> Unit = {},
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnStartDrag by rememberUpdatedState(onStartDrag)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnFinishDrag by rememberUpdatedState(onFinishDrag)

    val scale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.03f
            isDropTarget -> 1.02f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "playlist_merge_scale"
    )
    val cardColor by animateColorAsState(
        targetValue = when {
            isDropTarget -> Color(0xFF163222)
            isDragging -> DarkSurfaceVariant
            else -> DarkSurface
        },
        label = "playlist_merge_bg"
    )
    val borderStroke = when {
        isDropTarget -> BorderStroke(2.dp, OfflineGreen)
        isDragging -> BorderStroke(1.5.dp, OfflineGreen.copy(alpha = 0.85f))
        else -> null
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .graphicsLayer {
                translationX = draggingOffsetX
                translationY = draggingOffsetY
                scaleX = scale
                scaleY = scale
                alpha = if (isDragging) 0.94f else 1f
            }
            .then(
                if (canDragToMerge) {
                    Modifier.pointerInput(playlist.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { currentOnStartDrag() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDragDelta(dragAmount.x, dragAmount.y)
                            },
                            onDragEnd = { currentOnFinishDrag() },
                            onDragCancel = { currentOnFinishDrag() }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .clickable(enabled = !isDragging, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 12.dp else 0.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canDragToMerge) {
                Box(
                    modifier = Modifier
                        .size(28.dp, 48.dp)
                        .pointerInput(playlist.id) {
                            detectDragGestures(
                                onDragStart = { currentOnStartDrag() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    currentOnDragDelta(dragAmount.x, dragAmount.y)
                                },
                                onDragEnd = { currentOnFinishDrag() },
                                onDragCancel = { currentOnFinishDrag() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Kéo để gộp",
                        tint = if (isDragging) OfflineGreen else TextSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isDropTarget) OfflineGreen.copy(alpha = 0.22f) else DarkSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = OfflineGreen
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isDropTarget) OfflineGreen else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (playlist.trackCount > 0) "${playlist.trackCount} bài hát" else "Chưa có bài hát",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            if (isDropTarget) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = OfflineGreen.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = "Thả để gộp",
                        color = OfflineGreen,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                IconButton(onClick = onDelete, enabled = !isDragging) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Xóa",
                        tint = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo danh sách mới", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Tên danh sách phát...", color = TextSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentPrimary,
                    unfocusedBorderColor = DividerColor,
                    focusedContainerColor = DarkSurfaceVariant,
                    unfocusedContainerColor = DarkSurfaceVariant,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name) },
                enabled = name.isNotBlank()
            ) {
                Text("Tạo", color = OfflineGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy", color = TextSecondary)
            }
        },
        containerColor = DarkSurfaceVariant
    )
}
