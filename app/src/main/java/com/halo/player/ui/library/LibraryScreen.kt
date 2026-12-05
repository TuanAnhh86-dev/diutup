package com.halo.player.ui.library

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.integration.local.LocalMediaStoreScanner
import com.halo.player.ui.components.PlayItPullToRefreshContainer
import com.halo.player.ui.components.TrackItem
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
    onAddToPlaylist: (Track) -> Unit = {}
) {
    val context = LocalContext.current
    val localTracks by libraryViewModel.localDeviceTracks.collectAsState()
    val downloadedTracks by libraryViewModel.downloadedTracks.collectAsState()
    val favoriteTracks by libraryViewModel.favoriteTracks.collectAsState()
    val playlists by libraryViewModel.playlists.collectAsState()
    val history by libraryViewModel.history.collectAsState()
    val isScanning by libraryViewModel.isScanning.collectAsState()
    val isRefreshing by libraryViewModel.isRefreshing.collectAsState()
    val playbackState by playbackViewModel.playbackState.collectAsState()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabTitles = listOf("Playlists", "Đã tải", "Yêu thích", "Nhạc trên máy", "Lịch sử")

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val requestAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            libraryViewModel.scanLocalMusic()
        } else {
            Toast.makeText(context, "Cần quyền truy cập tệp âm thanh để quét nhạc trên máy", Toast.LENGTH_SHORT).show()
        }
    }

    fun scanLocalMusicWithPermission() {
        val permission = LocalMediaStoreScanner.requiredAudioReadPermission()
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            libraryViewModel.scanLocalMusic()
        } else {
            requestAudioPermissionLauncher.launch(permission)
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

        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = DarkBackground,
            contentColor = TextPrimary,
            edgePadding = 16.dp,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                    color = OfflineGreen
                )
            },
            divider = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(DividerColor)
                )
            }
        ) {
            tabTitles.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = title,
                            color = if (selectedTabIndex == index) OfflineGreen else TextSecondary,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                )
            }
        }

        PlayItPullToRefreshContainer(
            isRefreshing = isRefreshing,
            onRefresh = {
                val hasAudioPerm = ContextCompat.checkSelfPermission(
                    context,
                    LocalMediaStoreScanner.requiredAudioReadPermission()
                ) == PackageManager.PERMISSION_GRANTED
                libraryViewModel.refreshLibrary(scanLocal = hasAudioPerm)
            },
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            when (selectedTabIndex) {
                0 -> {
                    // Playlists
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)
                    ) {
                        item {
                            Button(
                                onClick = { showCreatePlaylistDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.Black)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Tạo danh sách phát mới", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (playlists.isEmpty()) {
                            item {
                                Text(
                                    text = "Chưa có danh sách phát nào. Tạo một playlist để gom bài hát nghe ngoại tuyến.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 20.dp)
                                )
                            }
                        } else {
                            items(playlists, key = { it.id }) { playlist ->
                                PlaylistItem(
                                    playlist = playlist,
                                    onClick = { onOpenPlaylist(playlist.id) },
                                    onDelete = { libraryViewModel.deletePlaylist(playlist.id) }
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
                                TrackItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        playbackViewModel.playQueue(downloadedTracks, index)
                                        onNavigateToPlayer()
                                    },
                                    onDownloadClick = {
                                        libraryViewModel.deleteDownloadedTrack(track.id)
                                        Toast.makeText(context, "Đã xóa bản tải ngoại tuyến", Toast.LENGTH_SHORT).show()
                                    },
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) }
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
                                                libraryViewModel.cancelDownload(track.id)
                                                Toast.makeText(context, "Đã hủy tải xuống", Toast.LENGTH_SHORT).show()
                                            }
                                            DownloadStatus.DOWNLOADED -> {
                                                libraryViewModel.deleteDownloadedTrack(track.id)
                                                Toast.makeText(context, "Đã xóa bản tải ngoại tuyến", Toast.LENGTH_SHORT).show()
                                            }
                                            else -> libraryViewModel.downloadTrack(track)
                                        }
                                    },
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) }
                                )
                            }
                        }
                    }
                }
                3 -> {
                    // Local Device Music
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${localTracks.size} tệp trên thiết bị",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                                OutlinedButton(
                                    onClick = { scanLocalMusicWithPermission() },
                                    enabled = !isScanning,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (isScanning) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isScanning) "Đang quét..." else "Quét lại")
                                }
                            }
                        }

                        if (localTracks.isEmpty()) {
                            item {
                                Text(
                                    text = "Chưa tìm thấy tệp âm thanh trên máy. Nhấn \"Quét lại\" để tìm nhạc trong bộ nhớ.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            itemsIndexed(localTracks, key = { _, t -> t.id }) { index, track ->
                                TrackItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        playbackViewModel.playQueue(localTracks, index)
                                        onNavigateToPlayer()
                                    },
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) }
                                )
                            }
                        }
                    }
                }
                4 -> {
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
                            items(history) { track ->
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
                                                libraryViewModel.cancelDownload(track.id)
                                                Toast.makeText(context, "Đã hủy tải xuống", Toast.LENGTH_SHORT).show()
                                            }
                                            DownloadStatus.DOWNLOADED -> {
                                                libraryViewModel.deleteDownloadedTrack(track.id)
                                                Toast.makeText(context, "Đã xóa bản tải ngoại tuyến", Toast.LENGTH_SHORT).show()
                                            }
                                            else -> libraryViewModel.downloadTrack(track)
                                        }
                                    },
                                    onToggleFavorite = { libraryViewModel.toggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) }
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
}

@Composable
fun PlaylistItem(
    playlist: Playlist,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DarkSurfaceVariant),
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
                    color = TextPrimary
                )
                Text(
                    text = if (playlist.trackCount > 0) "${playlist.trackCount} bài hát" else "Chưa có bài hát",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Xóa",
                    tint = TextSecondary
                )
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
