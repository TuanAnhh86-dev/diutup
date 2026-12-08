package com.halo.player.ui.playlist

import com.halo.player.ui.components.PlayItPullToRefreshContainer
import com.halo.player.ui.components.PlayItSoundFeedback

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.ui.components.SleepTimerBottomSheet
import com.halo.player.ui.components.TrackItem
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.ErrorColor
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import com.halo.player.ui.theme.TrimLetterboxTransformation
import com.halo.player.ui.theme.formatDurationReadable
import com.halo.player.ui.theme.rememberArtworkPaletteColor
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    viewModel: PlaylistDetailViewModel,
    playbackViewModel: PlaybackViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPlayer: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val playlist by viewModel.playlist.collectAsState()
    val tracks by viewModel.tracks.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val playbackState by playbackViewModel.playbackUiState.collectAsState()
    val sleepTimerState by playbackViewModel.sleepTimerState.collectAsState()

    val displayTracks = remember { mutableStateListOf<Track>() }
    var draggedTrackId by remember { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    var initialOrderBeforeDrag by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingReorderedIds by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(tracks, draggedTrackId) {
        if (draggedTrackId != null) return@LaunchedEffect
        val pending = pendingReorderedIds
        val incomingIds = tracks.map { it.id }
        if (pending != null) {
            if (incomingIds == pending || tracks.size != pending.size) {
                pendingReorderedIds = null
                displayTracks.clear()
                displayTracks.addAll(tracks)
            } else {
                // Keep optimistic order while updating download/favorite metadata until DB confirms order
                val byId = tracks.associateBy { it.id }
                val refreshedOptimistic = pending.mapNotNull { byId[it] }
                if (refreshedOptimistic.size == pending.size) {
                    displayTracks.clear()
                    displayTracks.addAll(refreshedOptimistic)
                }
            }
        } else {
            displayTracks.clear()
            displayTracks.addAll(tracks)
        }
    }

    val lazyListState = rememberLazyListState()

    fun checkAndPerformSwap() {
        val activeId = draggedTrackId ?: return
        val visibleItems = lazyListState.layoutInfo.visibleItemsInfo
        val draggedInfo = visibleItems.firstOrNull { it.key == activeId } ?: return
        val currentIdx = displayTracks.indexOfFirst { it.id == activeId }
        if (currentIdx < 0) return

        val draggedStart = draggedInfo.offset + draggingOffsetY
        val draggedEnd = draggedStart + draggedInfo.size

        if (currentIdx > 0) {
            val aboveId = displayTracks[currentIdx - 1].id
            val aboveInfo = visibleItems.firstOrNull { it.key == aboveId }
            if (aboveInfo != null && draggedStart < aboveInfo.offset + aboveInfo.size * 0.5f) {
                val moved = displayTracks.removeAt(currentIdx)
                displayTracks.add(currentIdx - 1, moved)
                draggingOffsetY += (draggedInfo.offset - aboveInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                return
            }
        }

        if (currentIdx < displayTracks.lastIndex) {
            val belowId = displayTracks[currentIdx + 1].id
            val belowInfo = visibleItems.firstOrNull { it.key == belowId }
            if (belowInfo != null && draggedEnd > belowInfo.offset + belowInfo.size * 0.5f) {
                val moved = displayTracks.removeAt(currentIdx)
                displayTracks.add(currentIdx + 1, moved)
                draggingOffsetY -= (belowInfo.offset - draggedInfo.offset)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun startDrag(trackId: String) {
        draggedTrackId = trackId
        draggingOffsetY = 0f
        initialOrderBeforeDrag = displayTracks.map { it.id }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun onDragDelta(deltaY: Float) {
        if (draggedTrackId == null) return
        draggingOffsetY += deltaY
        checkAndPerformSwap()
    }

    fun finishDrag() {
        val activeId = draggedTrackId ?: return
        val orderedIds = displayTracks.map { it.id }
        if (orderedIds != initialOrderBeforeDrag && orderedIds.isNotEmpty()) {
            pendingReorderedIds = orderedIds
            viewModel.reorderTracks(orderedIds)
            playbackViewModel.syncPlaylistTrackMoved(activeId, orderedIds)
            PlayItSoundFeedback.playSoftTick(context)
        }
        draggedTrackId = null
        draggingOffsetY = 0f
        initialOrderBeforeDrag = emptyList()
    }

    LaunchedEffect(draggedTrackId) {
        val activeId = draggedTrackId ?: return@LaunchedEffect
        while (draggedTrackId == activeId) {
            val info = lazyListState.layoutInfo
            val draggedInfo = info.visibleItemsInfo.firstOrNull { it.key == activeId }
            if (draggedInfo != null) {
                val top = draggedInfo.offset + draggingOffsetY
                val bottom = top + draggedInfo.size
                val viewportTop = info.viewportStartOffset.toFloat()
                val viewportBottom = info.viewportEndOffset.toFloat()
                val edgeThreshold = 140f
                val scrollStep = when {
                    top < viewportTop + edgeThreshold -> -18f
                    bottom > viewportBottom - edgeThreshold -> 18f
                    else -> 0f
                }
                if (scrollStep != 0f) {
                    val consumed = lazyListState.scrollBy(scrollStep)
                    if (consumed != 0f) {
                        draggingOffsetY += consumed
                        checkAndPerformSwap()
                    }
                }
            }
            delay(16L)
        }
    }

    val displayTracksSnapshot by remember {
        derivedStateOf { displayTracks.toList() }
    }
    val heroArtwork by remember(displayTracksSnapshot) {
        derivedStateOf {
            displayTracksSnapshot.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
        }
    }
    val heroPalette = rememberArtworkPaletteColor(heroArtwork, AccentPrimary)

    val downloadableTracks by remember(displayTracksSnapshot) {
        derivedStateOf { displayTracksSnapshot.filter { it.sourceType != AudioSourceType.LOCAL } }
    }
    val pendingDownloadIds by remember(downloadableTracks) {
        derivedStateOf {
            downloadableTracks
                .filter {
                    !it.hasOfflineCopy &&
                        it.downloadStatus != DownloadStatus.DOWNLOADED &&
                        it.downloadStatus != DownloadStatus.QUEUED &&
                        it.downloadStatus != DownloadStatus.DOWNLOADING
                }
                .map { it.id }
                .toSet()
        }
    }
    val allDownloaded by remember(downloadableTracks) {
        derivedStateOf { downloadableTracks.isNotEmpty() && downloadableTracks.all { it.hasOfflineCopy } }
    }
    val anyDownloading by remember(downloadableTracks) {
        derivedStateOf {
            downloadableTracks.any {
                it.downloadStatus == DownloadStatus.QUEUED || it.downloadStatus == DownloadStatus.DOWNLOADING
            }
        }
    }
    val anyPaused by remember(downloadableTracks) {
        derivedStateOf { downloadableTracks.any { it.downloadStatus == DownloadStatus.PAUSED } }
    }
    val totalDurationMs by remember(displayTracksSnapshot) {
        derivedStateOf { displayTracksSnapshot.sumOf { it.durationMs.coerceAtLeast(0L) } }
    }

    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    PlayItPullToRefreshContainer(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshPlaylist() },
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        heroPalette.copy(alpha = 0.45f),
                        DarkBackground,
                        DarkBackground
                    )
                )
            )
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
        item(key = "playlist_top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = TextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (sleepTimerState.isActive) {
                        OutlinedButton(
                            onClick = { showSleepTimerDialog = true },
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Hẹn giờ tắt nhạc",
                                tint = OfflineGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val label = if (sleepTimerState.remainingSeconds > 0L) {
                                sleepTimerState.formattedRemaining
                            } else {
                                "Hết bài"
                            }
                            Text(
                                text = label,
                                color = OfflineGreen,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    } else {
                        IconButton(onClick = { showSleepTimerDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Hẹn giờ tắt nhạc",
                                tint = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        item(key = "playlist_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PlaylistCoverArtwork(artworkUri = heroArtwork)

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = playlist?.name ?: "Danh sách phát",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                val offlineCount = displayTracks.count { it.hasOfflineCopy || it.sourceType == AudioSourceType.LOCAL }
                val metaText = buildString {
                    append("${displayTracks.size} bài hát")
                    if (totalDurationMs > 0L) {
                        append(" • ${formatDurationReadable(totalDurationMs)}")
                    }
                    if (offlineCount > 0) {
                        append(" • $offlineCount ngoại tuyến")
                    }
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (downloadableTracks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                when {
                                    allDownloaded -> Unit
                                    anyDownloading -> {
                                        viewModel.pauseAllDownloads()
                                    }
                                    else -> {
                                        viewModel.downloadAll(pendingDownloadIds)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            when {
                                allDownloaded -> {
                                    Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = OfflineGreen, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Đã tải offline", color = OfflineGreen)
                                }
                                anyDownloading -> {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OfflineGreen)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tạm dừng tải", color = TextPrimary)
                                }
                                anyPaused -> {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFFFFB74D), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tải tiếp", color = Color(0xFFFFB74D))
                                }
                                else -> {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tải tất cả", color = TextPrimary)
                                }
                            }
                        }
                    }

                    val isShuffleOn = playbackState.isShuffle
                    IconButton(
                        onClick = {
                            if (displayTracks.isNotEmpty()) {
                                val shuffled = displayTracks.shuffled()
                                playbackViewModel.playQueue(shuffled, 0)
                                if (!isShuffleOn) {
                                    playbackViewModel.toggleShuffle()
                                }
                                onNavigateToPlayer()
                            }
                        },
                        enabled = displayTracks.isNotEmpty(),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (isShuffleOn) Color.White else Color.Black)
                            .border(
                                width = 1.dp,
                                color = if (isShuffleOn) Color.White else Color(0x33FFFFFF),
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Trộn bài",
                            tint = if (isShuffleOn) Color.Black else Color(0xFF7A7E8C)
                        )
                    }

                    Button(
                        onClick = {
                            if (displayTracks.isNotEmpty()) {
                                playbackViewModel.playQueue(displayTracks.toList(), 0)
                                onNavigateToPlayer()
                            }
                        },
                        enabled = displayTracks.isNotEmpty(),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Phát tất cả", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (displayTracks.size > 1) {
                    Text(
                        text = "Kéo ≡ để đổi thứ tự phát • Vuốt ngang để xóa khỏi playlist",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (displayTracks.isEmpty()) {
            item(key = "playlist_empty") {
                Text(
                    text = "Danh sách phát này chưa có bài hát nào. Hãy dùng nút \"+\" trên bài hát để thêm vào đây!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                )
            }
        } else {
            itemsIndexed(displayTracks, key = { _, track -> track.id }) { index, track ->
                val isDraggingThis = draggedTrackId == track.id
                val dragScale by animateFloatAsState(
                    targetValue = if (isDraggingThis) 1.03f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "playlist_drag_scale"
                )
                val rowBgColor by animateColorAsState(
                    targetValue = if (isDraggingThis) DarkSurfaceVariant else Color.Transparent,
                    label = "playlist_drag_bg"
                )
                val itemModifier = if (isDraggingThis) {
                    Modifier
                        .zIndex(2f)
                        .graphicsLayer {
                            translationY = draggingOffsetY
                            scaleX = dragScale
                            scaleY = dragScale
                        }
                } else {
                    Modifier.animateItem(
                        fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    )
                }

                val currentTrackId by rememberUpdatedState(track.id)
                val dismissState = rememberSwipeToDismissBoxState(
                    initialValue = SwipeToDismissBoxValue.Settled,
                    confirmValueChange = { targetValue ->
                        draggedTrackId == null && (
                            targetValue == SwipeToDismissBoxValue.StartToEnd ||
                                targetValue == SwipeToDismissBoxValue.EndToStart
                            )
                    }
                )

                LaunchedEffect(dismissState.currentValue) {
                    if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd ||
                        dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
                    ) {
                        displayTracks.removeAll { it.id == currentTrackId }
                        viewModel.removeTrackFromPlaylist(currentTrackId)
                        playbackViewModel.removeTrackFromActiveQueue(currentTrackId)
                        PlayItSoundFeedback.playSoftTick(context)
                    }
                }

                SwipeToDismissBox(
                    state = dismissState,
                    modifier = itemModifier.fillMaxWidth(),
                    enableDismissFromStartToEnd = draggedTrackId == null,
                    enableDismissFromEndToStart = draggedTrackId == null,
                    backgroundContent = {
                        val direction = dismissState.dismissDirection
                        val isSwiping = direction != SwipeToDismissBoxValue.Settled
                        val align = when (direction) {
                            SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                            SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                            SwipeToDismissBoxValue.Settled -> Alignment.CenterEnd
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSwiping) Color(0xFFB8323E) else Color.Transparent)
                                .padding(horizontal = 20.dp),
                            contentAlignment = align
                        ) {
                            if (isSwiping) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Xóa khỏi playlist",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Xóa khỏi playlist",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    },
                    content = {
                        Surface(
                            color = rowBgColor,
                            shadowElevation = if (isDraggingThis) 10.dp else 0.dp,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TrackItem(
                                track = track,
                                isPlaying = playbackState.currentTrack?.id == track.id,
                                onClick = {
                                    if (draggedTrackId == null) {
                                        playbackViewModel.playQueue(displayTracks.toList(), index)
                                        onNavigateToPlayer()
                                    }
                                },
                                onDownloadClick = {
                                    when (track.downloadStatus) {
                                        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                                            viewModel.pauseDownload(track.id)
                                        }
                                        DownloadStatus.PAUSED -> {
                                            viewModel.resumeDownload(track)
                                        }
                                        DownloadStatus.DOWNLOADED -> Unit
                                        else -> viewModel.downloadTrack(track)
                                    }
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(track) },
                                onMoreClick = { menuTrack = track },
                                moreMenuContent = {
                                    DropdownMenu(
                                        expanded = menuTrack?.id == track.id,
                                        onDismissRequest = { menuTrack = null },
                                        containerColor = DarkSurfaceVariant
                                    ) {
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = TextPrimary
                                                )
                                            },
                                            text = { Text("Xóa khỏi playlist", color = TextPrimary) },
                                            onClick = {
                                                menuTrack = null
                                                displayTracks.removeAll { it.id == track.id }
                                                viewModel.removeTrackFromPlaylist(track.id)
                                                playbackViewModel.removeTrackFromActiveQueue(track.id)
                                            }
                                        )
                                        if (track.hasOfflineCopy) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = TextPrimary
                                                    )
                                                },
                                                text = { Text("Xóa tệp đã tải", color = ErrorColor) },
                                                onClick = {
                                                    menuTrack = null
                                                    viewModel.deleteDownloadedTrack(track.id)
                                                }
                                            )
                                        } else if (track.downloadStatus == DownloadStatus.PAUSED ||
                                            track.downloadStatus == DownloadStatus.DOWNLOADING ||
                                            track.downloadStatus == DownloadStatus.QUEUED
                                        ) {
                                            if (track.downloadStatus == DownloadStatus.PAUSED) {
                                                DropdownMenuItem(
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PlayArrow,
                                                            contentDescription = null,
                                                            tint = Color(0xFFFFB74D)
                                                        )
                                                    },
                                                    text = { Text("Tải tiếp (${track.downloadProgress}%)", color = TextPrimary) },
                                                    onClick = {
                                                        menuTrack = null
                                                        viewModel.resumeDownload(track)
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = ErrorColor
                                                    )
                                                },
                                                text = { Text("Hủy tải & xóa tệp tạm", color = ErrorColor) },
                                                onClick = {
                                                    menuTrack = null
                                                    viewModel.cancelDownload(track.id)
                                                }
                                            )
                                        } else if (track.sourceType != AudioSourceType.LOCAL) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Download,
                                                        contentDescription = null,
                                                        tint = OfflineGreen
                                                    )
                                                },
                                                text = { Text("Tải nghe ngoại tuyến", color = TextPrimary) },
                                                onClick = {
                                                    menuTrack = null
                                                    viewModel.downloadTrack(track)
                                                }
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.pointerInput(track.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startDrag(track.id) },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            onDragDelta(dragAmount.y)
                                        },
                                        onDragEnd = { finishDrag() },
                                        onDragCancel = { finishDrag() }
                                    )
                                },
                                dragHandleContent = {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp, 44.dp)
                                            .pointerInput(track.id) {
                                                detectDragGestures(
                                                    onDragStart = { startDrag(track.id) },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        onDragDelta(dragAmount.y)
                                                    },
                                                    onDragEnd = { finishDrag() },
                                                    onDragCancel = { finishDrag() }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = "Kéo để đổi thứ tự phát",
                                            tint = if (isDraggingThis) OfflineGreen else TextSecondary.copy(alpha = 0.75f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                )
            }
        }
        }
    }

    if (showSleepTimerDialog) {
        SleepTimerBottomSheet(
            currentState = sleepTimerState,
            onSetTimer = { minutes, stopAfterTrack ->
                playbackViewModel.startSleepTimer(minutes, stopAfterTrack)
                showSleepTimerDialog = false
            },
            onCancelTimer = {
                playbackViewModel.cancelSleepTimer()
                showSleepTimerDialog = false
            },
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

@Composable
private fun PlaylistCoverArtwork(artworkUri: String?) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(180.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DarkSurface),
        contentAlignment = Alignment.Center
    ) {
        if (artworkUri.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = AccentPrimary,
                modifier = Modifier.size(72.dp)
            )
        } else {
            AsyncImage(
                model = remember(artworkUri, context) {
                    ImageRequest.Builder(context)
                        .data(artworkUri)
                        .transformations(TrimLetterboxTransformation())
                        .crossfade(true)
                        .build()
                },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}
