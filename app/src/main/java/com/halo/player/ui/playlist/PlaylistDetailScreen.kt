package com.halo.player.ui.playlist

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil.compose.AsyncImage
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.ui.components.TrackItem
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import com.halo.player.ui.theme.formatDurationReadable
import com.halo.player.ui.theme.rememberArtworkPaletteColor

@Composable
fun PlaylistDetailScreen(
    viewModel: PlaylistDetailViewModel,
    playbackViewModel: PlaybackViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPlayer: () -> Unit
) {
    val context = LocalContext.current
    val playlist by viewModel.playlist.collectAsState()
    val tracks by viewModel.tracks.collectAsState()
    val playbackState by playbackViewModel.playbackState.collectAsState()

    val heroArtwork = remember(tracks) {
        tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    }
    val heroPalette = rememberArtworkPaletteColor(heroArtwork, AccentPrimary)

    val downloadableTracks = tracks.filter { it.sourceType != AudioSourceType.LOCAL }
    val allDownloaded = downloadableTracks.isNotEmpty() && downloadableTracks.all { it.hasOfflineCopy }
    val anyDownloading = downloadableTracks.any {
        it.downloadStatus == DownloadStatus.QUEUED || it.downloadStatus == DownloadStatus.DOWNLOADING
    }
    val totalDurationMs = tracks.sumOf { it.durationMs.coerceAtLeast(0L) }

    var menuTrack by remember { mutableStateOf<Track?>(null) }

    LazyColumn(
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
            ),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = TextPrimary
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PlaylistCollageArtwork(tracks = tracks)

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = playlist?.name ?: "Danh sách phát",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                val offlineCount = tracks.count { it.hasOfflineCopy || it.sourceType == AudioSourceType.LOCAL }
                val metaText = buildString {
                    append("${tracks.size} bài hát")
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
                                viewModel.downloadAll()
                                Toast.makeText(context, "Đang tải toàn bộ danh sách để nghe ngoại tuyến", Toast.LENGTH_SHORT).show()
                            },
                            enabled = !allDownloaded && !anyDownloading,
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
                                    Text("Đang tải...", color = TextPrimary)
                                }
                                else -> {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tải tất cả", color = TextPrimary)
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            if (tracks.isNotEmpty()) {
                                val shuffled = tracks.shuffled()
                                playbackViewModel.playQueue(shuffled, 0)
                                onNavigateToPlayer()
                            }
                        },
                        enabled = tracks.isNotEmpty(),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(DarkSurfaceVariant)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Trộn bài", tint = TextPrimary)
                    }

                    Button(
                        onClick = {
                            if (tracks.isNotEmpty()) {
                                playbackViewModel.playQueue(tracks, 0)
                                onNavigateToPlayer()
                            }
                        },
                        enabled = tracks.isNotEmpty(),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Phát tất cả", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "Danh sách phát này chưa có bài hát nào. Hãy dùng nút \"+\" trên bài hát để thêm vào đây!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                TrackItem(
                    track = track,
                    isPlaying = playbackState.currentTrack?.id == track.id,
                    onClick = {
                        playbackViewModel.playQueue(tracks, index)
                        onNavigateToPlayer()
                    },
                    onDownloadClick = {
                        when (track.downloadStatus) {
                            DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING ->
                                viewModel.cancelDownload(track.id)
                            DownloadStatus.DOWNLOADED -> {
                                viewModel.deleteDownloadedTrack(track.id)
                                Toast.makeText(context, "Đã xóa file tải về", Toast.LENGTH_SHORT).show()
                            }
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
                                    viewModel.removeTrackFromPlaylist(track.id)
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
                                    text = { Text("Xóa file đã tải", color = TextPrimary) },
                                    onClick = {
                                        menuTrack = null
                                        viewModel.deleteDownloadedTrack(track.id)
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
                    }
                )
            }
        }
    }
}

@Composable
private fun PlaylistCollageArtwork(tracks: List<Track>) {
    val artworks = remember(tracks) {
        tracks.mapNotNull { it.artworkUri?.takeIf { uri -> uri.isNotBlank() } }
            .distinct()
            .take(4)
    }

    Box(
        modifier = Modifier
            .size(180.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DarkSurface),
        contentAlignment = Alignment.Center
    ) {
        when {
            artworks.isEmpty() -> {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = AccentPrimary,
                    modifier = Modifier.size(72.dp)
                )
            }
            artworks.size < 4 -> {
                AsyncImage(
                    model = artworks.first(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f)) {
                        AsyncImage(
                            model = artworks[0],
                            contentDescription = null,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            contentScale = ContentScale.Crop
                        )
                        AsyncImage(
                            model = artworks[1],
                            contentDescription = null,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Row(modifier = Modifier.weight(1f)) {
                        AsyncImage(
                            model = artworks[2],
                            contentDescription = null,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            contentScale = ContentScale.Crop
                        )
                        AsyncImage(
                            model = artworks[3],
                            contentDescription = null,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
    }
}
