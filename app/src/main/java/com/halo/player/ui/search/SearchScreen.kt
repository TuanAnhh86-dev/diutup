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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import com.halo.player.domain.model.YouTubeItem
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.ui.components.TrackItem
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.DividerColor
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    searchViewModel: SearchViewModel,
    playbackViewModel: PlaybackViewModel,
    onNavigateToPlayer: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val searchQuery by searchViewModel.searchQuery.collectAsState()
    val searchResults by searchViewModel.searchResults.collectAsState()
    val youtubeItems by searchViewModel.youtubeItems.collectAsState()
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
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        // Search Input
        item {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Tìm kiếm & Dán liên kết",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchViewModel.updateQuery(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Tìm bài hát trên máy hoặc dán link YouTube...", color = TextSecondary) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchViewModel.updateQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Xóa", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPrimary,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = DarkSurface,
                        unfocusedContainerColor = DarkSurface
                    )
                )
            }
        }

        // Direct Audio Stream & YouTube Link Input Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AddLink, contentDescription = null, tint = AccentPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Thêm luồng âm thanh hoặc YouTube",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Dán link YouTube hoặc URL stream trực tiếp (MP3, AAC, FLAC, M4A). Hỗ trợ phát đa nguồn tiện lợi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = directUrlInput,
                        onValueChange = { directUrlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("https://youtu.be/... hoặc https://site.com/audio.mp3", color = TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentPrimary,
                            unfocusedBorderColor = DividerColor,
                            focusedContainerColor = DarkSurfaceVariant,
                            unfocusedContainerColor = DarkSurfaceVariant
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (directUrlInput.isNotBlank()) {
                                if (YouTubeUrlParser.isYouTubeUrl(directUrlInput)) {
                                    isResolving = true
                                    scope.launch {
                                        val track = YouTubeUrlParser.resolveYouTubeTrack(directUrlInput)
                                        isResolving = false
                                        if (track != null) {
                                            directUrlInput = ""
                                            playbackViewModel.playTrack(track)
                                            onNavigateToPlayer()
                                        } else {
                                            Toast.makeText(context, "Không thể tải metadata YouTube", Toast.LENGTH_SHORT).show()
                                        }
                                    }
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
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        if (isResolving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = TextPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Phát trong nền ngay")
                    }
                }
            }
        }

        // Curated YouTube Music Streams
        item {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = AccentPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Đề xuất YouTube Music",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bấm để phát với Play It",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(youtubeItems) { ytItem ->
                        YouTubeCard(
                            item = ytItem,
                            onPlay = {
                                val track = Track(
                                    id = ytItem.videoId,
                                    title = ytItem.title,
                                    artist = ytItem.channelTitle,
                                    album = "YouTube Music",
                                    durationMs = 0L,
                                    mediaUri = "https://www.youtube.com/watch?v=${ytItem.videoId}",
                                    artworkUri = ytItem.thumbnailUrl,
                                    sourceType = AudioSourceType.YOUTUBE,
                                    dateAdded = System.currentTimeMillis()
                                )
                                playbackViewModel.playTrack(track)
                                onNavigateToPlayer()
                            }
                        )
                    }
                }
            }
        }

        // Local Search Results
        if (searchQuery.isNotBlank()) {
            item {
                Text(
                    text = "Kết quả bài hát trên máy (${searchResults.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }

            if (searchResults.isEmpty()) {
                item {
                    Text(
                        text = "Không tìm thấy bài hát nào trên máy",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(searchResults) { track ->
                    TrackItem(
                        track = track,
                        isPlaying = false,
                        onClick = {
                            playbackViewModel.playTrack(track)
                            onNavigateToPlayer()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun YouTubeCard(
    item: YouTubeItem,
    onPlay: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(220.dp)
            .clickable(onClick = onPlay),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .background(DarkSurfaceVariant)
            ) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.channelTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = AccentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Phát trong nền",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentPrimary
                    )
                }
            }
        }
    }
}
