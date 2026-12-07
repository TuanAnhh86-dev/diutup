package com.halo.player.ui.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.usecase.PlaylistUseCases
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.share.ShareImportCoordinator
import com.halo.player.share.ShareImportService
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.DividerColor
import com.halo.player.ui.theme.HaloPlayerTheme
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Translucent, single-instance receiver Activity for `ACTION_SEND` (Share Sheet)
 * from YouTube, TikTok, or browsers.
 *
 * When "Hỏi chọn playlist" is OFF (default), it immediately dispatches `ShareImportService`,
 * shows a lightweight Toast, and finishes cleanly without switching away from YouTube/TikTok.
 * When ON, it renders a lightweight overlay sheet directly over YouTube/TikTok.
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {

    @Inject
    lateinit var preferences: HaloPreferences

    @Inject
    lateinit var playlistUseCases: PlaylistUseCases

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedText = extractSharedText(intent)
        if (sharedText.isNullOrBlank() || !isSupportedShareText(sharedText)) {
            Toast.makeText(
                this,
                "Play It: Không tìm thấy liên kết YouTube hoặc TikTok hợp lệ",
                Toast.LENGTH_SHORT
            ).show()
            finishWithoutAnimation()
            return
        }

        lifecycleScope.launch {
            val askPlaylist = runCatching { preferences.shareAskPlaylistFlow.first() }.getOrDefault(false)
            if (!askPlaylist) {
                ShareImportService.enqueueShare(
                    context = applicationContext,
                    sharedText = sharedText
                )
                Toast.makeText(
                    applicationContext,
                    "Play It: Đang trích xuất, thêm playlist & đồng bộ Drive...",
                    Toast.LENGTH_SHORT
                ).show()
                finishWithoutAnimation()
                return@launch
            }

            val defaultPlaylistId = runCatching {
                preferences.shareTargetPlaylistIdFlow.first()
            }.getOrDefault(-1L)
            val defaultSyncDrive = runCatching {
                preferences.shareAutoSyncDriveFlow.first()
            }.getOrDefault(true)
            val defaultDownload = runCatching {
                preferences.shareAutoDownloadFlow.first()
            }.getOrDefault(false)

            showQuickPickerSheet(
                sharedText = sharedText,
                initialPlaylistId = defaultPlaylistId,
                initialSyncDrive = defaultSyncDrive,
                initialAutoDownload = defaultDownload
            )
        }
    }

    private fun showQuickPickerSheet(
        sharedText: String,
        initialPlaylistId: Long,
        initialSyncDrive: Boolean,
        initialAutoDownload: Boolean
    ) {
        val isTikTok = TikTokUrlParser.isTikTokUrl(sharedText)
        val displayUrl = TikTokUrlParser.extractTikTokUrl(sharedText) ?: sharedText

        setContent {
            HaloPlayerTheme {
                val playlists by playlistUseCases.getPlaylists().collectAsState(initial = emptyList())
                val scope = rememberCoroutineScope()

                var selectedPlaylistId by remember { mutableStateOf(initialPlaylistId) }
                var syncDrive by remember { mutableStateOf(initialSyncDrive) }
                var autoDownload by remember { mutableStateOf(initialAutoDownload) }
                var showNewPlaylistInput by remember { mutableStateOf(false) }
                var newPlaylistName by remember { mutableStateOf("") }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finishWithoutAnimation() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {},
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = DarkSurface,
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = OfflineGreen
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isTikTok) {
                                            "Lưu nhạc TikTok vào Playlist"
                                        } else {
                                            "Lưu nhạc YouTube vào Playlist"
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = displayUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedPlaylistId = -1L }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedPlaylistId <= 0L,
                                            onClick = { selectedPlaylistId = -1L },
                                            colors = RadioButtonDefaults.colors(selectedColor = OfflineGreen)
                                        )
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = OfflineGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Mặc định (${ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME})",
                                            color = TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }

                                items(playlists, key = { it.id }) { playlist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedPlaylistId = playlist.id }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selectedPlaylistId == playlist.id,
                                            onClick = { selectedPlaylistId = playlist.id },
                                            colors = RadioButtonDefaults.colors(selectedColor = OfflineGreen)
                                        )
                                        Text(
                                            text = "${playlist.name} (${playlist.trackCount})",
                                            color = TextPrimary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (showNewPlaylistInput) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newPlaylistName,
                                        onValueChange = { newPlaylistName = it },
                                        placeholder = { Text("Tên playlist mới...", color = TextSecondary) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = OfflineGreen,
                                            unfocusedBorderColor = DividerColor,
                                            focusedContainerColor = DarkSurfaceVariant,
                                            unfocusedContainerColor = DarkSurfaceVariant,
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary
                                        )
                                    )
                                    TextButton(
                                        enabled = newPlaylistName.isNotBlank(),
                                        onClick = {
                                            val clean = newPlaylistName.trim()
                                            scope.launch {
                                                val createdId = playlistUseCases.createPlaylist(clean)
                                                selectedPlaylistId = createdId
                                                newPlaylistName = ""
                                                showNewPlaylistInput = false
                                            }
                                        }
                                    ) {
                                        Text("Tạo", color = OfflineGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                TextButton(onClick = { showNewPlaylistInput = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = OfflineGreen)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tạo playlist mới", color = OfflineGreen)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = OfflineGreen, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Đồng bộ lên Google Drive", color = TextPrimary, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = syncDrive,
                                    onCheckedChange = { syncDrive = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = OfflineGreen)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = OfflineGreen, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Tải nghe ngoại tuyến ngay", color = TextPrimary, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = autoDownload,
                                    onCheckedChange = { autoDownload = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = OfflineGreen)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TextButton(
                                    onClick = { finishWithoutAnimation() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Hủy", color = TextSecondary)
                                }
                                Button(
                                    onClick = {
                                        ShareImportService.enqueueShare(
                                            context = applicationContext,
                                            sharedText = sharedText,
                                            targetPlaylistId = selectedPlaylistId.takeIf { it > 0L },
                                            autoSyncDrive = syncDrive,
                                            autoDownload = autoDownload
                                        )
                                        Toast.makeText(
                                            applicationContext,
                                            "Play It: Đang trích xuất & lưu...",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        finishWithoutAnimation()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = OfflineGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(2f)
                                ) {
                                    Text("Lưu & Đồng bộ", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractSharedText(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            Intent.ACTION_VIEW -> intent.data?.toString()?.trim()
            else -> null
        }
    }

    private fun isSupportedShareText(text: String): Boolean {
        return TikTokUrlParser.isTikTokUrl(text) ||
            YouTubeUrlParser.extractVideoId(text) != null ||
            YouTubeUrlParser.isPlaylistUrl(text)
    }

    private fun finishWithoutAnimation() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
