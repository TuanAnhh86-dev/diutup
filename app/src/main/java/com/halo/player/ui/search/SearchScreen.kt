package com.halo.player.ui.search

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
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
fun SearchScreen(
    searchViewModel: SearchViewModel,
    playbackViewModel: PlaybackViewModel,
    onNavigateToPlayer: () -> Unit,
    onOpenPlaylist: (Long) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {}
) {
    val context = LocalContext.current

    val searchQuery by searchViewModel.searchQuery.collectAsState()
    val searchResults by searchViewModel.searchResults.collectAsState()
    val youtubeItems by searchViewModel.youtubeItems.collectAsState()
    val isSearchingYouTube by searchViewModel.isSearchingYouTube.collectAsState()
    val trackStatesById by searchViewModel.trackStatesById.collectAsState()
    val urlMessage by searchViewModel.urlAddMessage.collectAsState()

    var directUrlInput by remember { mutableStateOf("") }
    var isResolving by remember { mutableStateOf(false) }

    urlMessage?.let { msg ->
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        searchViewModel.clearUrlMessage()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Search Input Header
        item {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Tìm kiếm",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchViewModel.updateQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                    placeholder = {
                        Text(
                            text = "Tìm bài hát YouTube hoặc trên máy...",
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    leadingIcon = {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchViewModel.updateQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Xóa", tint = TextSecondary)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        searchViewModel.searchYouTube(searchQuery)
                    }),
                    singleLine = true,
                    maxLines = 1,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OfflineGreen,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = DarkSurface,
                        unfocusedContainerColor = DarkSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                if (isSearchingYouTube) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = OfflineGreen,
                        trackColor = DarkSurfaceVariant
                    )
                }
            }
        }

        // Direct Audio Stream & YouTube Link Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AddLink, contentDescription = null, tint = OfflineGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Phát từ link YouTube / URL Audio",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = directUrlInput,
                        onValueChange = { directUrlInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                        placeholder = {
                            Text(
                                text = "https://youtu.be/... hoặc link playlist/mp3",
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        },
                        singleLine = true,
                        maxLines = 1,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = OfflineGreen,
                            unfocusedBorderColor = DividerColor,
                            focusedContainerColor = DarkSurfaceVariant,
                            unfocusedContainerColor = DarkSurfaceVariant,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (directUrlInput.isNotBlank()) {
                                if (YouTubeUrlParser.isYouTubeUrl(directUrlInput)) {
                                    isResolving = true
                                    searchViewModel.resolveYouTubeInput(
                                        urlOrId = directUrlInput,
                                        onTrackResolved = { track ->
                                            isResolving = false
                                            if (track != null) {
                                                directUrlInput = ""
                                                playbackViewModel.playTrack(track)
                                                onNavigateToPlayer()
                                            } else {
                                                Toast.makeText(context, "Không thể trích xuất luồng YouTube", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onPlaylistImported = { playlistId, title, count ->
                                            isResolving = false
                                            directUrlInput = ""
                                            Toast.makeText(
                                                context,
                                                "Đã nhập Playlist \"$title\" ($count bài)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            onOpenPlaylist(playlistId)
                                        }
                                    )
                                } else {
                                    searchViewModel.addDirectAudioUrl(directUrlInput) { newTrack ->
                                        directUrlInput = ""
                                        playbackViewModel.playTrack(newTrack)
                                        onNavigateToPlayer()
                                    }
                                }
                            }
                        },
                        enabled = directUrlInput.isNotBlank() && !isResolving,
                        colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        if (isResolving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.Black,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Phát ngay", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Offline / Local Search Results
        if (searchQuery.isNotBlank() && searchResults.isNotEmpty()) {
            item {
                Text(
                    text = "Đã lưu trên máy & Offline (${searchResults.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }

            items(searchResults, key = { "saved_${it.id}" }) { track ->
                TrackItem(
                    track = track,
                    isPlaying = false,
                    onClick = {
                        playbackViewModel.playTrack(track)
                        onNavigateToPlayer()
                    },
                    onDownloadClick = {
                        if (track.downloadStatus == DownloadStatus.DOWNLOADED ||
                            track.downloadStatus == DownloadStatus.QUEUED ||
                            track.downloadStatus == DownloadStatus.DOWNLOADING
                        ) {
                            searchViewModel.cancelOrDeleteDownload(track.id)
                        } else {
                            searchViewModel.downloadTrack(track)
                        }
                    },
                    onToggleFavorite = { searchViewModel.toggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }

        // YouTube Search Results (chỉ hiển thị khi người dùng thực sự tìm kiếm, bỏ đề xuất mẫu)
        if (searchQuery.isNotBlank() && youtubeItems.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = OfflineGreen)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Kết quả YouTube (${youtubeItems.size})",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
            }

            items(youtubeItems, key = { "yt_${it.videoId}" }) { ytItem ->
            val savedState = trackStatesById[ytItem.videoId]
            val trackForAction = savedState ?: ytItem.toTrack()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        playbackViewModel.playTrack(trackForAction)
                        onNavigateToPlayer()
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(DarkSurfaceVariant)
                ) {
                    AsyncImage(
                        model = ytItem.thumbnailUrl,
                        contentDescription = ytItem.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ytItem.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(ytItem.channelTitle)
                            if (ytItem.description.isNotBlank()) {
                                append(" • ${ytItem.description}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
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
                            DownloadStatus.DOWNLOADED, DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING ->
                                searchViewModel.cancelOrDeleteDownload(ytItem.videoId)
                            else -> searchViewModel.downloadYouTubeItem(ytItem)
                        }
                    }
                )

                IconButton(onClick = { onAddToPlaylist(trackForAction) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Thêm vào playlist",
                        tint = TextSecondary
                    )
                }

                    IconButton(
                        onClick = {
                            playbackViewModel.playTrack(trackForAction)
                            onNavigateToPlayer()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Phát",
                            tint = OfflineGreen
                        )
                    }
                }
            }
        }
    }
}
