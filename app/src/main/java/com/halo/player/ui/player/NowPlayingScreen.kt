package com.halo.player.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.ui.components.DownloadActionIcon
import com.halo.player.ui.components.SleepTimerBottomSheet
import com.halo.player.ui.components.TrackOptionsMenuButton
import com.halo.player.ui.components.YouTubeLoginDialog
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.DividerColor
import com.halo.player.ui.theme.ErrorColor
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import com.halo.player.ui.theme.TrimLetterboxTransformation
import com.halo.player.ui.theme.rememberArtworkPaletteColor

@Composable
fun NowPlayingScreen(
    playbackViewModel: PlaybackViewModel,
    onCollapse: () -> Unit,
    onAddToPlaylist: ((Track) -> Unit)? = null
) {
    val context = LocalContext.current
    val playbackState by playbackViewModel.playbackUiState.collectAsState()
    val liveTrack by playbackViewModel.currentTrackLive.collectAsState()
    val sleepTimerState by playbackViewModel.sleepTimerState.collectAsState()
    val isYouTubeLoggedIn by playbackViewModel.isYouTubeLoggedIn.collectAsState()
    val googleAccountEmail by playbackViewModel.googleAccountEmail.collectAsState()
    val track = liveTrack ?: playbackState.currentTrack

    val dynamicColor = rememberArtworkPaletteColor(track?.artworkUri, AccentPrimary)

    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showYouTubeLoginDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        dynamicColor.copy(alpha = 0.72f),
                        DarkBackground,
                        Color(0xFF0A0A0D)
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Navigation & Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Thu nhỏ",
                    tint = TextPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "ĐANG PHÁT",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    letterSpacing = 2.sp
                )
                if (track?.hasOfflineCopy == true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = null,
                            tint = OfflineGreen,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "PHÁT NGOẠI TUYẾN",
                            style = MaterialTheme.typography.labelSmall,
                            color = OfflineGreen
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showSpeedDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = "Tốc độ phát",
                        tint = if (playbackState.playbackSpeed != 1.0f) OfflineGreen else TextPrimary
                    )
                }
                IconButton(onClick = { showSleepTimerDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = "Hẹn giờ tắt",
                        tint = if (sleepTimerState.isActive) OfflineGreen else TextPrimary
                    )
                }
                if (track != null && (track.hasOfflineCopy || onAddToPlaylist != null)) {
                    TrackOptionsMenuButton(
                        track = track,
                        onAddToPlaylist = onAddToPlaylist?.let { callback -> { callback(track) } },
                        onDeleteDownload = if (track.hasOfflineCopy) {
                            {
                                playbackViewModel.deleteDownloadedTrack(track.id)
                            }
                        } else {
                            null
                        },
                        onDownload = if (!track.hasOfflineCopy && track.sourceType != AudioSourceType.LOCAL) {
                            {
                                playbackViewModel.downloadTrack(track)
                            }
                        } else {
                            null
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Large Rounded Square Artwork
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, dynamicColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .background(DarkSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!track?.artworkUri.isNullOrBlank()) {
                AsyncImage(
                    model = remember(track?.artworkUri, context) {
                        ImageRequest.Builder(context)
                            .data(track?.artworkUri)
                            .transformations(TrimLetterboxTransformation())
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = track?.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = dynamicColor,
                    modifier = Modifier.size(84.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Track Title + Quick Spotify Actions Row (Favorite, Download, Add to Playlist)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track?.title ?: "Chưa chọn bài hát",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track?.sourceType == AudioSourceType.YOUTUBE && !track.hasOfflineCopy) {
                        Text(
                            text = "YOUTUBE • ",
                            style = MaterialTheme.typography.labelSmall,
                            color = OfflineGreen
                        )
                    } else if (track?.sourceType == AudioSourceType.TIKTOK && !track.hasOfflineCopy) {
                        Text(
                            text = "TIKTOK • ",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF25F4EE)
                        )
                    } else if (track?.sourceType == AudioSourceType.DIRECT_URL && !track.hasOfflineCopy) {
                        Text(
                            text = "STREAM • ",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = track?.artist ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (track != null && track.sourceType != AudioSourceType.LOCAL) {
                DownloadActionIcon(
                    downloadStatus = track.downloadStatus,
                    downloadProgress = track.downloadProgress,
                    onClick = {
                        when (track.downloadStatus) {
                            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                                playbackViewModel.cancelOrDownload(track)
                            }
                            DownloadStatus.DOWNLOADED -> Unit
                            else -> {
                                playbackViewModel.downloadTrack(track)
                            }
                        }
                    }
                )
            }

            if (track != null && onAddToPlaylist != null) {
                IconButton(onClick = { onAddToPlaylist(track) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Thêm vào danh sách phát",
                        tint = TextPrimary
                    )
                }
            }

            if (track != null) {
                IconButton(onClick = { playbackViewModel.toggleFavoriteCurrentTrack() }) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Yêu thích",
                        tint = if (track.isFavorite) OfflineGreen else TextPrimary
                    )
                }
            }
        }

        if (track?.downloadStatus == DownloadStatus.DOWNLOADING) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Đang tải xuống để nghe offline: ${track.downloadProgress}%",
                style = MaterialTheme.typography.labelMedium,
                color = OfflineGreen
            )
        } else if (track?.downloadStatus == DownloadStatus.PAUSED) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Đã tạm dừng tải (${track.downloadProgress}%) • Bấm nút tải để tiếp tục",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFFFB74D)
            )
        }

        playbackState.errorMessage?.takeIf { it.isNotBlank() }?.let { errMsg ->
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ErrorColor.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isYouTubeLoggedIn) {
                            TextButton(
                                onClick = { showYouTubeLoginDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Đăng nhập YouTube",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        TextButton(
                            onClick = { playbackViewModel.retryCurrentTrack() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Thử lại",
                                color = OfflineGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        NowPlayingProgressSection(playbackViewModel = playbackViewModel)

        Spacer(modifier = Modifier.height(16.dp))

        // Primary Playback Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isShuffleOn = playbackState.isShuffle
            IconButton(
                onClick = { playbackViewModel.toggleShuffle() },
                modifier = Modifier
                    .size(42.dp)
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
                    contentDescription = "Xáo trộn",
                    tint = if (isShuffleOn) Color.Black else Color(0xFF8A8E99),
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = { playbackViewModel.playPrevious() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Bài trước",
                    tint = TextPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = playbackState.isBuffering to playbackState.isPlaying,
                    transitionSpec = {
                        (scaleIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) + fadeIn()) togetherWith
                        (scaleOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) + fadeOut())
                    },
                    label = "play_pause_transition"
                ) { (isBuffering, isPlaying) ->
                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 3.dp
                        )
                    } else {
                        IconButton(
                            onClick = { playbackViewModel.togglePlayPause() },
                            modifier = Modifier.size(70.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                                tint = Color.Black,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = { playbackViewModel.playNext() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Bài kế tiếp",
                    tint = TextPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }

            IconButton(onClick = { playbackViewModel.toggleRepeatMode() }) {
                val icon = when (playbackState.repeatMode) {
                    RepeatMode.ONE -> Icons.Rounded.RepeatOne
                    else -> Icons.Rounded.Repeat
                }
                val tint = when (playbackState.repeatMode) {
                    RepeatMode.OFF -> TextSecondary
                    else -> OfflineGreen
                }
                Icon(imageVector = icon, contentDescription = "Lặp lại", tint = tint)
            }
        }

        if (sleepTimerState.isActive) {
            Spacer(modifier = Modifier.height(16.dp))
            val timerLabel = if (sleepTimerState.remainingSeconds > 0L) {
                val suffix = if (sleepTimerState.stopAfterCurrentTrack) " (+ hết bài)" else ""
                "Hẹn giờ tắt: ${sleepTimerState.formattedRemaining}$suffix"
            } else if (sleepTimerState.stopAfterCurrentTrack) {
                "Sẽ dừng sau khi hết bài hiện tại"
            } else {
                "Hẹn giờ tắt đang bật"
            }
            Text(
                text = timerLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = OfflineGreen
            )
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

    if (showSpeedDialog) {
        SpeedSelectionDialog(
            currentSpeed = playbackState.playbackSpeed,
            onSelectSpeed = { speed ->
                playbackViewModel.setPlaybackSpeed(speed)
                showSpeedDialog = false
            },
            onDismiss = { showSpeedDialog = false }
        )
    }

    if (showYouTubeLoginDialog) {
        YouTubeLoginDialog(
            prefillEmail = googleAccountEmail,
            onLoginSuccess = { cookie ->
                showYouTubeLoginDialog = false
                playbackViewModel.onYouTubeLoginSuccess(cookie)
            },
            onDismiss = { showYouTubeLoginDialog = false }
        )
    }
}

@Composable
private fun NowPlayingProgressSection(playbackViewModel: PlaybackViewModel) {
    val progressPair by remember(playbackViewModel) {
        playbackViewModel.playbackState
            .map { it.currentPositionMs to it.durationMs }
            .distinctUntilChanged()
    }.collectAsState(
        initial = playbackViewModel.playbackState.value.let { it.currentPositionMs to it.durationMs }
    )

    val currentPositionMs = progressPair.first
    val durationMs = progressPair.second
    var isUserDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragValue by remember { mutableFloatStateOf(0f) }

    val displayedPosition = if (isUserDraggingSlider) {
        (sliderDragValue * durationMs).toLong()
    } else {
        currentPositionMs
    }

    val sliderValue = if (durationMs > 0L) {
        (displayedPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Slider(
        value = sliderValue,
        onValueChange = { value ->
            isUserDraggingSlider = true
            sliderDragValue = value
        },
        onValueChangeFinished = {
            val targetMs = (sliderDragValue * durationMs).toLong()
            playbackViewModel.seekTo(targetMs)
            isUserDraggingSlider = false
        },
        modifier = Modifier.fillMaxWidth(),
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = DividerColor
        )
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = playbackViewModel.formatDuration(displayedPosition),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Text(
            text = playbackViewModel.formatDuration(durationMs),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
fun SpeedSelectionDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tốc độ phát", color = TextPrimary) },
        text = {
            Column {
                speeds.forEach { speed ->
                    val isSelected = currentSpeed == speed
                    TextButton(
                        onClick = { onSelectSpeed(speed) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${speed}x",
                            color = if (isSelected) AccentPrimary else TextPrimary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng", color = TextSecondary)
            }
        },
        containerColor = DarkSurfaceVariant
    )
}
