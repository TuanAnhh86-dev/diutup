package com.halo.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.halo.player.domain.model.PlaybackState
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TrimLetterboxTransformation
import com.halo.player.ui.theme.rememberArtworkPaletteColor
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableMiniPlayer(
    playbackState: PlaybackState,
    dismissNonce: Int,
    onDismiss: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playbackStateFlow: StateFlow<PlaybackState>? = null
) {
    val track = playbackState.currentTrack ?: return
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    key(track.id, dismissNonce) {
        val dismissState = rememberSwipeToDismissBoxState(
            initialValue = SwipeToDismissBoxValue.Settled,
            confirmValueChange = { targetValue ->
                if (targetValue == SwipeToDismissBoxValue.StartToEnd ||
                    targetValue == SwipeToDismissBoxValue.EndToStart
                ) {
                    currentOnDismiss()
                    true
                } else {
                    false
                }
            }
        )

        SwipeToDismissBox(
            state = dismissState,
            modifier = modifier.fillMaxWidth(),
            enableDismissFromStartToEnd = true,
            enableDismissFromEndToStart = true,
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
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSwiping) Color(0xFFB8323E) else Color.Transparent)
                        .padding(horizontal = 20.dp),
                    contentAlignment = align
                ) {
                    if (isSwiping) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (direction == SwipeToDismissBoxValue.StartToEnd) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Tắt trình phát",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Tắt phát nhạc",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            } else {
                                Text(
                                    text = "Tắt phát nhạc",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tắt trình phát",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            },
            content = {
                MiniPlayer(
                    playbackState = playbackState,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onClick = onClick,
                    playbackStateFlow = playbackStateFlow
                )
            }
        )
    }
}

@Composable
fun MiniPlayer(
    playbackState: PlaybackState,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playbackStateFlow: StateFlow<PlaybackState>? = null
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack ?: return
    val rawPaletteColor = rememberArtworkPaletteColor(track.artworkUri, AccentPrimary)
    val paletteColor by animateColorAsState(
        targetValue = rawPaletteColor,
        animationSpec = tween(durationMillis = 420),
        label = "mini_player_palette"
    )

    val glassBaseDark = Color(0xFF13151B)
    val gradientStart = lerp(glassBaseDark, paletteColor, 0.44f).copy(alpha = 0.94f)
    val gradientMid = lerp(Color(0xFF191C24), paletteColor, 0.24f).copy(alpha = 0.92f)
    val gradientEnd = lerp(Color(0xFF101217), paletteColor, 0.16f).copy(alpha = 0.95f)
    val borderTop = lerp(paletteColor, Color.White, 0.42f).copy(alpha = 0.28f)
    val borderBottom = Color.White.copy(alpha = 0.06f)

    val cardShape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .shadow(elevation = 10.dp, shape = cardShape, clip = false)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(gradientStart, gradientMid, gradientEnd)
                )
            )
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(colors = listOf(borderTop, borderBottom)),
                shape = cardShape
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = Color.White.copy(alpha = 0.14f)),
                    onClick = onClick
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DarkSurfaceVariant)
                        .border(
                            0.5.dp,
                            Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!track.artworkUri.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(track.artworkUri, context) {
                                ImageRequest.Builder(context)
                                    .data(track.artworkUri)
                                    .transformations(TrimLetterboxTransformation())
                                    .crossfade(true)
                                    .build()
                            },
                            contentDescription = track.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = paletteColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.1.sp
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (track.hasOfflineCopy) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = OfflineGreen,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = TextPrimary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // 3-button transport cluster: [Previous] [Play/Pause] [Next]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    MiniTransportIconButton(
                        onClick = onPrevious,
                        contentDescription = "Bài trước"
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Bài trước",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.94f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = Color.Black.copy(alpha = 0.18f), bounded = true),
                                onClick = onPlayPause
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = playbackState.isBuffering to playbackState.isPlaying,
                            transitionSpec = {
                                (scaleIn(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) + fadeIn()) togetherWith (scaleOut(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) + fadeOut())
                            },
                            label = "mini_play_pause"
                        ) { (isBuffering, isPlaying) ->
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color(0xFF101217),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                                    tint = Color(0xFF101217),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    MiniTransportIconButton(
                        onClick = onNext,
                        contentDescription = "Tiếp theo"
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Tiếp theo",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            MiniPlayerProgressBar(
                playbackState = playbackState,
                playbackStateFlow = playbackStateFlow,
                paletteColor = paletteColor
            )
        }
    }
}

@Composable
private fun MiniTransportIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.White.copy(alpha = 0.24f), bounded = true),
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun MiniPlayerProgressBar(
    playbackState: PlaybackState,
    playbackStateFlow: StateFlow<PlaybackState>?,
    paletteColor: Color
) {
    val progressState = if (playbackStateFlow != null) {
        playbackStateFlow.collectAsState().value
    } else {
        playbackState
    }
    val smoothProgress by animateFloatAsState(
        targetValue = progressState.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 250),
        label = "mini_progress_smooth"
    )
    val trackColor = Color.White.copy(alpha = 0.10f)
    val activeColor = lerp(paletteColor, Color.White, 0.55f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(2.dp)
    ) {
        val strokeWidth = size.height
        val y = size.height / 2f
        val halfStroke = strokeWidth / 2f
        val startX = halfStroke
        val endX = (size.width - halfStroke).coerceAtLeast(startX)

        drawLine(
            color = trackColor,
            start = Offset(startX, y),
            end = Offset(endX, y),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        if (smoothProgress > 0.002f) {
            val fillEndX = (startX + (endX - startX) * smoothProgress).coerceIn(startX, endX)
            drawLine(
                color = activeColor,
                start = Offset(startX, y),
                end = Offset(fillEndX, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
