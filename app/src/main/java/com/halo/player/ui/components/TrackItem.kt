package com.halo.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.ErrorColor
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import com.halo.player.ui.theme.TrimLetterboxTransformation

@Composable
fun DownloadActionIcon(
    downloadStatus: DownloadStatus,
    downloadProgress: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(onClick = onClick, modifier = modifier) {
        when (downloadStatus) {
            DownloadStatus.DOWNLOADED -> {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Đã tải ngoại tuyến",
                    tint = OfflineGreen
                )
            }
            DownloadStatus.QUEUED -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = OfflineGreen.copy(alpha = 0.7f),
                    strokeWidth = 2.dp
                )
            }
            DownloadStatus.DOWNLOADING -> {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { (downloadProgress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(22.dp),
                        color = OfflineGreen,
                        trackColor = DarkSurfaceVariant,
                        strokeWidth = 2.4.dp
                    )
                    Text(
                        text = "❚❚",
                        style = MaterialTheme.typography.labelSmall,
                        color = OfflineGreen
                    )
                }
            }
            DownloadStatus.PAUSED -> {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { (downloadProgress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(22.dp),
                        color = Color(0xFFFFB74D),
                        trackColor = DarkSurfaceVariant,
                        strokeWidth = 2.4.dp
                    )
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Tải tiếp ($downloadProgress%)",
                        tint = Color(0xFFFFB74D),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            DownloadStatus.FAILED -> {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Thử tải lại",
                    tint = ErrorColor
                )
            }
            DownloadStatus.NONE -> {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Tải ngoại tuyến",
                    tint = TextSecondary
                )
            }
        }
    }
}

@Composable
fun TrackItem(
    track: Track,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onDownloadClick: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    moreMenuContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    dragHandleContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dragHandleContent != null) {
            dragHandleContent()
            Spacer(modifier = Modifier.width(6.dp))
        }

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DarkSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!track.artworkUri.isNullOrBlank()) {
                val context = LocalContext.current
                val artworkModel = remember(track.artworkUri, context) {
                    ImageRequest.Builder(context)
                        .data(track.artworkUri)
                        .transformations(TrimLetterboxTransformation())
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = artworkModel,
                    contentDescription = track.title,
                    modifier = Modifier.size(48.dp),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = if (isPlaying) AccentPrimary else TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isPlaying) OfflineGreen else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.hasOfflineCopy) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = null,
                        tint = OfflineGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                } else if (track.downloadStatus == DownloadStatus.PAUSED) {
                    Text(
                        text = "Tạm dừng ${track.downloadProgress}% • ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFFFFB74D)
                    )
                } else if (track.sourceType == AudioSourceType.TIKTOK) {
                    Text(
                        text = "TIKTOK • ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF25F4EE)
                    )
                } else if (track.sourceType == AudioSourceType.DIRECT_URL) {
                    Text(
                        text = "WEB • ",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentPrimary
                    )
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (onDownloadClick != null && track.sourceType != AudioSourceType.LOCAL) {
            DownloadActionIcon(
                downloadStatus = track.downloadStatus,
                downloadProgress = track.downloadProgress,
                onClick = onDownloadClick,
                modifier = Modifier.size(40.dp)
            )
        }

        if (onToggleFavorite != null) {
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Yêu thích",
                    tint = if (track.isFavorite) OfflineGreen else TextSecondary
                )
            }
        }

        if (onAddToPlaylist != null) {
            IconButton(
                onClick = onAddToPlaylist,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Thêm vào playlist",
                    tint = TextSecondary
                )
            }
        }

        if (onRemove != null) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Xóa",
                    tint = TextSecondary
                )
            }
        }

        if (onMoreClick != null) {
            Box {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Tùy chọn",
                        tint = TextSecondary
                    )
                }
                moreMenuContent?.invoke()
            }
        }
    }
}

@Composable
fun TrackOptionsMenuButton(
    track: Track,
    onAddToPlaylist: (() -> Unit)? = null,
    onDeleteDownload: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onCancelPartialDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Tùy chọn",
                tint = TextSecondary
            )
        }
        TrackOptionsDropdownMenu(
            expanded = expanded,
            track = track,
            onDismiss = { expanded = false },
            onAddToPlaylist = onAddToPlaylist,
            onDeleteDownload = onDeleteDownload,
            onDownload = onDownload,
            onCancelPartialDownload = onCancelPartialDownload
        )
    }
}

@Composable
fun TrackOptionsDropdownMenu(
    expanded: Boolean,
    track: Track,
    onDismiss: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onDeleteDownload: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onCancelPartialDownload: (() -> Unit)? = null
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceVariant
    ) {
        if (onAddToPlaylist != null) {
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = TextPrimary
                    )
                },
                text = { Text("Thêm vào danh sách phát", color = TextPrimary) },
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                }
            )
        }
        if (track.hasOfflineCopy && onDeleteDownload != null) {
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = ErrorColor
                    )
                },
                text = { Text("Xóa tệp đã tải", color = ErrorColor) },
                onClick = {
                    onDismiss()
                    onDeleteDownload()
                }
            )
        } else if ((track.downloadStatus == DownloadStatus.PAUSED ||
                track.downloadStatus == DownloadStatus.DOWNLOADING ||
                track.downloadStatus == DownloadStatus.QUEUED) &&
            onCancelPartialDownload != null
        ) {
            if (track.downloadStatus == DownloadStatus.PAUSED && onDownload != null) {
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
                        onDismiss()
                        onDownload()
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
                    onDismiss()
                    onCancelPartialDownload()
                }
            )
        } else if (!track.hasOfflineCopy && track.sourceType != AudioSourceType.LOCAL && onDownload != null) {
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
                    onDismiss()
                    onDownload()
                }
            )
        }
    }
}
