package com.halo.player.ui.home

import com.halo.player.ui.components.PlayItPullToRefreshContainer

import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import coil.compose.AsyncImage
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.integration.local.LocalMediaStoreScanner
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.ui.components.DownloadActionIcon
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
fun HomeScreen(
    homeViewModel: HomeViewModel,
    playbackViewModel: PlaybackViewModel,
    onNavigateToPlayer: () -> Unit = {},
    onNavigateToLibrary: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val windowInfo = LocalWindowInfo.current
    val scrollState = rememberScrollState()

    val playbackState by playbackViewModel.playbackState.collectAsState()
    val localTracks by homeViewModel.tracks.collectAsState()
    val downloadedTracks by homeViewModel.downloadedTracks.collectAsState()
    val recentHistory by homeViewModel.recentHistory.collectAsState()
    val trackStatesById by homeViewModel.trackStatesById.collectAsState()
    val isScanning by homeViewModel.isScanning.collectAsState()
    val isRefreshing by homeViewModel.isRefreshing.collectAsState()
    val youtubeResults by homeViewModel.youtubeSearchResults.collectAsState()
    val isSearchingYouTube by homeViewModel.isSearchingYouTube.collectAsState()
    val statusMessage by homeViewModel.statusMessage.collectAsState()

    var youtubeInput by remember { mutableStateOf("") }
    val detectedClipboardUrl by homeViewModel.detectedClipboardUrl.collectAsState()

    fun scanClipboardForYouTube() {
        val snapshot = readClipboardSnapshot(context)
        homeViewModel.evaluateClipboard(snapshot.text, snapshot.timestampMs)
    }

    DisposableEffect(lifecycleOwner, context) {
        val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
            scanClipboardForYouTube()
        }
        runCatching { clipboardManager?.addPrimaryClipChangedListener(clipListener) }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scanClipboardForYouTube()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { clipboardManager?.removePrimaryClipChangedListener(clipListener) }
        }
    }

    LaunchedEffect(windowInfo.isWindowFocused) {
        if (windowInfo.isWindowFocused) {
            delay(100L)
            scanClipboardForYouTube()
        }
    }

    var isPostNotificationGranted by remember { mutableStateOf(true) }
    fun refreshNotificationPermission() {
        isPostNotificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    LaunchedEffect(Unit) {
        refreshNotificationPermission()
        scanClipboardForYouTube()
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            homeViewModel.clearStatusMessage()
        }
    }

    val requestNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshNotificationPermission()
    }

    val requestAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            homeViewModel.scanLocalMusic()
        } else {
            Toast.makeText(context, "Cần quyền truy cập tệp âm thanh để quét nhạc trên máy", Toast.LENGTH_SHORT).show()
        }
    }

    fun scanLocalMusicWithPermission() {
        val permission = LocalMediaStoreScanner.requiredAudioReadPermission()
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            homeViewModel.scanLocalMusic()
        } else {
            requestAudioPermissionLauncher.launch(permission)
        }
    }

    fun submitYouTubeQuery(rawInput: String = youtubeInput) {
        if (rawInput.isBlank()) return
        homeViewModel.searchOrResolveYouTube(
            input = rawInput,
            onTrackReady = { track ->
                playbackViewModel.playTrack(track)
                youtubeInput = ""
                onNavigateToPlayer()
            },
            onPlaylistReady = { playlistId, tracks ->
                youtubeInput = ""
                playbackViewModel.playQueue(tracks, 0)
                onOpenPlaylist(playlistId)
            }
        )
    }

    PlayItPullToRefreshContainer(
        isRefreshing = isRefreshing,
        onRefresh = {
            val snapshot = readClipboardSnapshot(context)
            val hasAudioPerm = ContextCompat.checkSelfPermission(
                context,
                LocalMediaStoreScanner.requiredAudioReadPermission()
            ) == PackageManager.PERMISSION_GRANTED
            homeViewModel.refreshHome(
                clipboardText = snapshot.text,
                clipboardTimestampMs = snapshot.timestampMs,
                activeQuery = youtubeInput,
                hasAudioPermission = hasAudioPerm
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
        // --- 1. HEADER ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PLAY IT",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp
                    ),
                    color = TextPrimary
                )
                Text(
                    text = "Âm thanh YouTube & Ngoại tuyến • Media3",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onNavigateToSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Cài đặt", tint = TextPrimary)
                }
                IconButton(onClick = onNavigateToAbout) {
                    Icon(Icons.Rounded.Info, contentDescription = "Giới thiệu", tint = TextSecondary)
                }
            }
        }

        // --- 1.5 CLIPBOARD YOUTUBE AUTO-DETECT BANNER ---
        val clipboardUrl = detectedClipboardUrl
        if (!clipboardUrl.isNullOrBlank()) {
            val isPlaylistClip = YouTubeUrlParser.isPlaylistUrl(clipboardUrl)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = OfflineGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPlaylistClip) {
                                "Phát hiện Playlist YouTube trong clipboard"
                            } else {
                                "Phát hiện liên kết YouTube trong clipboard"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = OfflineGreen,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                homeViewModel.dismissClipboardBanner()
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Ẩn",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = clipboardUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                homeViewModel.dismissClipboardBanner()
                                submitYouTubeQuery(clipboardUrl)
                            },
                            enabled = !isSearchingYouTube,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Phát ngay", color = Color.Black, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                homeViewModel.dismissClipboardBanner()
                                homeViewModel.downloadYouTubeUrl(clipboardUrl) { playlistId ->
                                    onOpenPlaylist(playlistId)
                                }
                            },
                            enabled = !isSearchingYouTube,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = OfflineGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tải âm thanh", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // --- 2. TÌM KIẾM & DÁN LINK YOUTUBE ---
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Nghe & tải nhạc YouTube",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = "Tìm bài hát hoặc dán link YouTube (hoặc bấm Chia sẻ từ app YouTube -> Play It) để phát nền & lưu nghe ngoại tuyến.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )

                val isUrl = remember(youtubeInput) { YouTubeUrlParser.isYouTubeUrl(youtubeInput) }

                OutlinedTextField(
                    value = youtubeInput,
                    onValueChange = { youtubeInput = it },
                    placeholder = {
                        Text(
                            text = "Tên bài hát hoặc dán link YouTube...",
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                    singleLine = true,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitYouTubeQuery() }),
                    trailingIcon = {
                        if (youtubeInput.isNotEmpty()) {
                            IconButton(onClick = { youtubeInput = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Xóa", tint = TextSecondary)
                            }
                        } else {
                            IconButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                if (clipboard.hasPrimaryClip() &&
                                    clipboard.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
                                ) {
                                    val clip = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                    if (clip.isNotBlank()) {
                                        youtubeInput = clip
                                    }
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Dán link", tint = OfflineGreen)
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OfflineGreen,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = DarkSurfaceVariant,
                        unfocusedContainerColor = DarkSurfaceVariant,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Button(
                    onClick = { submitYouTubeQuery() },
                    enabled = youtubeInput.isNotBlank() && !isSearchingYouTube,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen)
                ) {
                    if (isSearchingYouTube) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isUrl) "Đang trích xuất..." else "Đang tìm trên YouTube...",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            imageVector = if (isUrl) Icons.Rounded.PlayArrow else Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isUrl) "Phát âm thanh ngay" else "Tìm kiếm trên YouTube",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (youtubeResults.isNotEmpty()) {
                    HorizontalDivider(color = DarkSurfaceVariant, thickness = 1.dp)
                    Text(
                        text = "Kết quả YouTube (${youtubeResults.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = OfflineGreen
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        youtubeResults.take(8).forEach { item ->
                            val savedState = trackStatesById[item.videoId]
                            val actionTrack = savedState ?: item.toTrack()

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DarkSurfaceVariant.copy(alpha = 0.65f))
                                    .clickable {
                                        homeViewModel.playSearchResult(item) { track ->
                                            playbackViewModel.playTrack(track)
                                            onNavigateToPlayer()
                                        }
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(DarkBackground),
                                    contentScale = ContentScale.Crop
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(item.channelTitle)
                                            if (item.description.isNotBlank()) {
                                                append(" • ")
                                                append(item.description)
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DownloadActionIcon(
                                    downloadStatus = savedState?.downloadStatus ?: DownloadStatus.NONE,
                                    downloadProgress = savedState?.downloadProgress ?: 0,
                                    onClick = {
                                        when (savedState?.downloadStatus) {
                                            DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                                                homeViewModel.cancelDownload(item.videoId)
                                                Toast.makeText(context, "Đã hủy tải xuống", Toast.LENGTH_SHORT).show()
                                            }
                                            DownloadStatus.DOWNLOADED -> {
                                                homeViewModel.deleteDownloadedTrack(item.videoId)
                                                Toast.makeText(context, "Đã xóa file tải về", Toast.LENGTH_SHORT).show()
                                            }
                                            else -> homeViewModel.downloadYouTubeItem(item)
                                        }
                                    }
                                )
                                IconButton(
                                    onClick = { onAddToPlaylist(actionTrack) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                        contentDescription = "Thêm playlist",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 3. NHẠC NGOẠI TUYẾN ĐÃ TẢI ---
        if (downloadedTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.DownloadDone,
                            contentDescription = null,
                            tint = OfflineGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Nhạc ngoại tuyến đã tải",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }
                    TextButton(onClick = {
                        playbackViewModel.playQueue(downloadedTracks, 0)
                        onNavigateToPlayer()
                    }) {
                        Text("Phát tất cả", color = OfflineGreen, fontWeight = FontWeight.Bold)
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(downloadedTracks.take(12), key = { _, t -> t.id }) { index, track ->
                        Card(
                            modifier = Modifier
                                .width(146.dp)
                                .clickable {
                                    playbackViewModel.playQueue(downloadedTracks, index)
                                    onNavigateToPlayer()
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = DarkSurface)
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .background(DarkSurfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!track.artworkUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = track.artworkUri,
                                            contentDescription = track.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = OfflineGreen,
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 4. NGHE GẦN ĐÂY ---
        if (recentHistory.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Nghe gần đây",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    TextButton(onClick = onNavigateToLibrary) {
                        Text("Xem thư viện", color = TextSecondary)
                    }
                }

                recentHistory.take(6).forEach { track ->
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
                                    homeViewModel.cancelDownload(track.id)
                                    Toast.makeText(context, "Đã hủy tải xuống", Toast.LENGTH_SHORT).show()
                                }
                                DownloadStatus.DOWNLOADED -> {
                                    homeViewModel.deleteDownloadedTrack(track.id)
                                    Toast.makeText(context, "Đã xóa file tải về", Toast.LENGTH_SHORT).show()
                                }
                                else -> homeViewModel.downloadTrack(track)
                            }
                        },
                        onToggleFavorite = { homeViewModel.toggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) }
                    )
                }
            }
        }

        // --- 5. CẢNH BÁO QUYỀN THÔNG BÁO (ANDROID 13+) ---
        if (!isPostNotificationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.Notifications,
                        contentDescription = null,
                        tint = AccentPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bật quyền hiển thị thông báo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Hiển thị trình phát nhạc Media3 trên thanh trạng thái và màn hình khóa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Button(
                        onClick = { requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen)
                    ) {
                        Text("Cấp", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // --- 6. QUÉT NHẠC TRÊN THIẾT BỊ ---
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nhạc trên thiết bị (${localTracks.size} bài)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Quét tệp âm thanh lưu trữ trên máy",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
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
    }
    }
}

private data class ClipboardSnapshot(
    val text: String?,
    val timestampMs: Long
)

private fun readClipboardSnapshot(context: Context): ClipboardSnapshot {
    return try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ClipboardSnapshot(null, 0L)
        if (!clipboard.hasPrimaryClip()) {
            return ClipboardSnapshot(null, 0L)
        }
        val clip = clipboard.primaryClip ?: return ClipboardSnapshot(null, 0L)
        if (clip.itemCount == 0) {
            return ClipboardSnapshot(null, 0L)
        }
        val description = clip.description
        val hasTextMime = description == null || (0 until description.mimeTypeCount).any { idx ->
            description.getMimeType(idx).startsWith("text/", ignoreCase = true)
        }
        if (!hasTextMime) {
            return ClipboardSnapshot(null, 0L)
        }
        val item = clip.getItemAt(0)
        val rawText = item.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: item.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val timestampMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            description?.timestamp ?: 0L
        } else {
            0L
        }
        ClipboardSnapshot(rawText, timestampMs)
    } catch (_: Exception) {
        ClipboardSnapshot(null, 0L)
    }
}
