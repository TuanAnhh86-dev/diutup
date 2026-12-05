package com.halo.player.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.halo.player.core.backup.cloud.GoogleAccountInfo
import com.halo.player.domain.model.AudioQuality
import com.halo.player.overlay.PlayItFloatingBubbleService
import com.halo.player.ui.player.SpeedSelectionDialog
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.DividerColor
import com.halo.player.ui.theme.ErrorColor
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    onNavigateToAbout: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isDarkMode by settingsViewModel.isDarkMode.collectAsState()
    val seekInterval by settingsViewModel.seekInterval.collectAsState()
    val defaultPlaybackSpeed by settingsViewModel.defaultPlaybackSpeed.collectAsState()
    val pauseOnHeadphoneDisconnect by settingsViewModel.pauseOnHeadphoneDisconnect.collectAsState()
    val sleepTimerFading by settingsViewModel.sleepTimerFading.collectAsState()

    val floatingBubbleEnabled by settingsViewModel.floatingBubbleEnabled.collectAsState()
    val isBubbleActuallyRunning by PlayItFloatingBubbleService.isRunning.collectAsState()
    val audioQuality by settingsViewModel.audioDownloadQuality.collectAsState()
    val wifiOnlyDownload by settingsViewModel.wifiOnlyDownload.collectAsState()
    val downloadedCount by settingsViewModel.downloadedCount.collectAsState()
    val offlineStorageBytes by settingsViewModel.offlineStorageBytes.collectAsState()
    val googleAccount by settingsViewModel.googleAccount.collectAsState()
    val lastCloudSyncAt by settingsViewModel.lastCloudSyncAt.collectAsState()
    val isLocalBackupBusy by settingsViewModel.isLocalBackupBusy.collectAsState()
    val isCloudSyncBusy by settingsViewModel.isCloudSyncBusy.collectAsState()
    val backupMessage by settingsViewModel.backupMessage.collectAsState()
    val restoreResult by settingsViewModel.restoreResult.collectAsState()
    val pendingResolutionIntent by settingsViewModel.pendingResolutionIntent.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            settingsViewModel.exportBackupToUri(context.contentResolver, uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            settingsViewModel.importBackupFromUri(context.contentResolver, uri)
        }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        settingsViewModel.onAuthorizationIntentResult(activityResult.resultCode, activityResult.data)
    }

    LaunchedEffect(pendingResolutionIntent) {
        pendingResolutionIntent?.let { pendingIntent ->
            settingsViewModel.consumeResolutionIntent()
            val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            driveResolutionLauncher.launch(request)
        }
    }

    LaunchedEffect(backupMessage) {
        backupMessage?.let { message ->
            settingsViewModel.clearBackupMessage()
            snackbarHostState.showSnackbar(message)
        }
    }

    var pendingOverlayEnable by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                settingsViewModel.refreshOfflineStorage()
                if (pendingOverlayEnable) {
                    pendingOverlayEnable = false
                    if (Settings.canDrawOverlays(context)) {
                        settingsViewModel.setFloatingBubbleEnabled(true)
                        PlayItFloatingBubbleService.start(context)
                        Toast.makeText(context, "Đã bật cửa sổ điều khiển nổi", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp)
        ) {
        item {
            Text(
                text = "Cài đặt",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Tiện ích & Cửa sổ nổi
        item {
            SettingsSectionTitle("Tiện ích & Cửa sổ nổi")
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.BubbleChart,
                    title = "Cửa sổ điều khiển nổi (Floating Bubble)",
                    subtitle = "Hiển thị nút nổi điều khiển phát nhạc nhanh trên mọi ứng dụng",
                    checked = floatingBubbleEnabled || isBubbleActuallyRunning,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            if (Settings.canDrawOverlays(context)) {
                                settingsViewModel.setFloatingBubbleEnabled(true)
                                PlayItFloatingBubbleService.start(context)
                            } else {
                                pendingOverlayEnable = true
                                Toast.makeText(
                                    context,
                                    "Vui lòng cấp quyền hiển thị trên ứng dụng khác",
                                    Toast.LENGTH_LONG
                                ).show()
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { context.startActivity(intent) }
                            }
                        } else {
                            pendingOverlayEnable = false
                            settingsViewModel.setFloatingBubbleEnabled(false)
                            PlayItFloatingBubbleService.stop(context)
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Tải nhạc & Bộ nhớ ngoại tuyến
        item {
            SettingsSectionTitle("Tải âm thanh & Ngoại tuyến")
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsClickableRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Chất lượng tải âm thanh",
                    subtitle = audioQuality.label,
                    onClick = { showQualityDialog = true }
                )
                HorizontalDivider(color = DividerColor)
                SettingsSwitchRow(
                    icon = Icons.Rounded.Wifi,
                    title = "Chỉ tải nhạc khi có Wi-Fi",
                    subtitle = "Tiết kiệm dung lượng 4G/5G khi tải bài hát hoặc playlist",
                    checked = wifiOnlyDownload,
                    onCheckedChange = { settingsViewModel.setWifiOnlyDownload(it) }
                )
                HorizontalDivider(color = DividerColor)
                val mbText = String.format(Locale.US, "%.2f MB", offlineStorageBytes / (1024.0 * 1024.0))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = OfflineGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dung lượng nhạc ngoại tuyến",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "$mbText • $downloadedCount bài hát đã lưu",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    if (offlineStorageBytes > 0L || downloadedCount > 0) {
                        TextButton(onClick = { showClearDownloadsDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = ErrorColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Xóa hết", color = ErrorColor)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Sao lưu & Đồng bộ dữ liệu (Cloud + Local JSON)
        item {
            SettingsSectionTitle("Sao lưu & Đồng bộ dữ liệu")
            BackupAndSyncCard(
                googleAccount = googleAccount,
                lastCloudSyncAt = lastCloudSyncAt,
                isCloudSyncBusy = isCloudSyncBusy,
                isLocalBackupBusy = isLocalBackupBusy,
                onSignInGoogle = { settingsViewModel.signInWithGoogle(context) },
                onBackupToDrive = { settingsViewModel.backupToGoogleDrive(context) },
                onRestoreFromDrive = { settingsViewModel.restoreFromGoogleDrive(context) },
                onSignOutGoogle = { settingsViewModel.signOutGoogle() },
                onExportJson = {
                    val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    exportBackupLauncher.launch("playit_backup_$dateStamp.json")
                },
                onImportJson = {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                }
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Giao diện
        item {
            SettingsSectionTitle("Giao diện")
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.DarkMode,
                    title = "Chế độ nền tối (Dark mode)",
                    subtitle = "Tối ưu hiển thị, tiết kiệm pin tối đa",
                    checked = isDarkMode,
                    onCheckedChange = { settingsViewModel.setDarkMode(it) }
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Phát nhạc & Điều khiển
        item {
            SettingsSectionTitle("Phát nhạc & Điều khiển")
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsClickableRow(
                    icon = Icons.Rounded.Speed,
                    title = "Tốc độ phát mặc định",
                    subtitle = "${defaultPlaybackSpeed}x",
                    onClick = { showSpeedDialog = true }
                )
                HorizontalDivider(color = DividerColor)
                SettingsClickableRow(
                    icon = Icons.Rounded.FastForward,
                    title = "Khoảng thời gian tua",
                    subtitle = "$seekInterval giây",
                    onClick = {
                        val nextInterval = when (seekInterval) {
                            5 -> 10
                            10 -> 15
                            15 -> 30
                            else -> 5
                        }
                        settingsViewModel.setSeekInterval(nextInterval)
                    }
                )
                HorizontalDivider(color = DividerColor)
                SettingsSwitchRow(
                    icon = Icons.Rounded.Headphones,
                    title = "Tự dừng khi ngắt tai nghe",
                    subtitle = "Tạm dừng tức thì khi rút tai nghe hoặc ngắt kết nối Bluetooth",
                    checked = pauseOnHeadphoneDisconnect,
                    onCheckedChange = { settingsViewModel.setPauseOnHeadphoneDisconnect(it) }
                )
                HorizontalDivider(color = DividerColor)
                SettingsSwitchRow(
                    icon = Icons.Rounded.Bedtime,
                    title = "Giảm dần âm lượng khi hẹn giờ tắt",
                    subtitle = "Nhạt dần âm lượng trong 60 giây cuối trước khi dừng phát",
                    checked = sleepTimerFading,
                    onCheckedChange = { settingsViewModel.setSleepTimerFading(it) }
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Thông tin ứng dụng
        item {
            SettingsSectionTitle("Thông tin")
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsClickableRow(
                    icon = Icons.Rounded.Info,
                    title = "Về Play It",
                    subtitle = "Phiên bản 1.0.0 • Triết lý thiết kế & Chính sách",
                    onClick = onNavigateToAbout
                )
            }
        }
    }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = DarkSurfaceVariant,
                contentColor = TextPrimary,
                actionColor = OfflineGreen,
                shape = RoundedCornerShape(12.dp)
            )
        }
    }

    restoreResult?.let { result ->
        AlertDialog(
            onDismissRequest = { settingsViewModel.dismissRestoreResult() },
            title = { Text("Khôi phục dữ liệu hoàn tất", color = TextPrimary) },
            text = {
                val baseMsg = "Đã khôi phục ${result.restoredPlaylistsCount} playlist và ${result.restoredTracksCount} bài hát."
                val offlineMsg = if (result.pendingOfflineTrackIds.isNotEmpty()) {
                    "\n\nCó ${result.pendingOfflineTrackIds.size} bài hát YouTube chưa có sẵn file trên máy. Bạn có muốn tải lại để nghe ngoại tuyến ngay không?"
                } else {
                    "\n\nCài đặt và toàn bộ danh sách của bạn đã được cập nhật."
                }
                Text(
                    text = baseMsg + offlineMsg,
                    color = TextSecondary
                )
            },
            confirmButton = {
                if (result.pendingOfflineTrackIds.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            settingsViewModel.redownloadRestoredTracks(result.pendingOfflineTrackIds)
                        }
                    ) {
                        Text(
                            text = "Tải lại nhạc ngoại tuyến ngay",
                            color = OfflineGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    TextButton(onClick = { settingsViewModel.dismissRestoreResult() }) {
                        Text("Xong", color = OfflineGreen, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (result.pendingOfflineTrackIds.isNotEmpty()) {
                    TextButton(onClick = { settingsViewModel.dismissRestoreResult() }) {
                        Text("Để sau", color = TextSecondary)
                    }
                }
            },
            containerColor = DarkSurfaceVariant
        )
    }

    if (showSpeedDialog) {
        SpeedSelectionDialog(
            currentSpeed = defaultPlaybackSpeed,
            onSelectSpeed = { speed ->
                settingsViewModel.setDefaultPlaybackSpeed(speed)
                showSpeedDialog = false
            },
            onDismiss = { showSpeedDialog = false }
        )
    }

    if (showQualityDialog) {
        AudioQualitySelectionDialog(
            currentQuality = audioQuality,
            onSelect = { quality ->
                settingsViewModel.setAudioDownloadQuality(quality)
                showQualityDialog = false
            },
            onDismiss = { showQualityDialog = false }
        )
    }

    if (showClearDownloadsDialog) {
        AlertDialog(
            onDismissRequest = { showClearDownloadsDialog = false },
            title = { Text("Xóa toàn bộ file đã tải?", color = TextPrimary) },
            text = {
                Text(
                    text = "Tất cả file âm thanh ngoại tuyến sẽ bị xóa khỏi bộ nhớ máy. Các bài hát trong Playlist hay Yêu thích vẫn được giữ nguyên.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDownloadsDialog = false
                        settingsViewModel.clearAllOfflineDownloads {
                            Toast.makeText(context, "Đã xóa toàn bộ file ngoại tuyến", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Xóa hết", color = ErrorColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDownloadsDialog = false }) {
                    Text("Hủy", color = TextSecondary)
                }
            },
            containerColor = DarkSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioQualitySelectionDialog(
    currentQuality: AudioQuality,
    onSelect: (AudioQuality) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chất lượng tải âm thanh", color = TextPrimary) },
        text = {
            Column {
                AudioQuality.entries.forEach { quality ->
                    val selected = quality == currentQuality
                    val description = when (quality) {
                        AudioQuality.ULTRA_LIGHT -> "~1.2–1.8 MB/bài • Khuyên dùng cho tải siêu nhanh & tiết kiệm bộ nhớ"
                        AudioQuality.MEDIUM_128K -> "Cân bằng dung lượng & độ chi tiết âm thanh"
                        AudioQuality.HIGH_BEST -> "Chất lượng tối đa từ YouTube Audio"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(quality) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(quality) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = OfflineGreen,
                                unselectedColor = TextSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = quality.label,
                                    color = if (selected) OfflineGreen else TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (quality == AudioQuality.ULTRA_LIGHT) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = OfflineGreen.copy(alpha = 0.20f)
                                    ) {
                                        Text(
                                            text = "NHANH NHẤT",
                                            color = OfflineGreen,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = description,
                                color = TextSecondary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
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

@Composable
private fun BackupAndSyncCard(
    googleAccount: GoogleAccountInfo?,
    lastCloudSyncAt: Long,
    isCloudSyncBusy: Boolean,
    isLocalBackupBusy: Boolean,
    onSignInGoogle: () -> Unit,
    onBackupToDrive: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val actionsEnabled = !isCloudSyncBusy && !isLocalBackupBusy

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (googleAccount == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudSync,
                        contentDescription = null,
                        tint = OfflineGreen,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Đồng bộ Google Drive (AppData)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Miễn phí, lưu an toàn trên Google Drive riêng của bạn — cài lại app không mất Playlist",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 16.sp
                        )
                    }
                }

                Button(
                    onClick = onSignInGoogle,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OfflineGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isCloudSyncBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang kết nối Google...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đăng nhập Google để đồng bộ Drive", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(DarkSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!googleAccount.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = googleAccount.photoUrl,
                                contentDescription = googleAccount.displayName ?: googleAccount.email,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = OfflineGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = googleAccount.displayName?.takeIf { it.isNotBlank() } ?: "Tài khoản Google",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = googleAccount.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val syncText = if (lastCloudSyncAt > 0L) {
                            val formatted = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                .format(Date(lastCloudSyncAt))
                            "Lần đồng bộ cuối: $formatted"
                        } else {
                            "Lần đồng bộ cuối: Chưa đồng bộ"
                        }
                        Text(
                            text = syncText,
                            style = MaterialTheme.typography.labelSmall,
                            color = OfflineGreen
                        )
                    }

                    TextButton(
                        onClick = onSignOutGoogle,
                        enabled = actionsEnabled
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Đăng xuất",
                            tint = ErrorColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Đăng xuất", color = ErrorColor, style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (isCloudSyncBusy) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = OfflineGreen
                        )
                        Text(
                            text = "Đang đồng bộ với Google Drive...",
                            style = MaterialTheme.typography.bodySmall,
                            color = OfflineGreen
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onBackupToDrive,
                        enabled = actionsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OfflineGreen,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sao lưu lên Drive",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onRestoreFromDrive,
                        enabled = actionsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = OfflineGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Khôi phục từ Drive",
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = DividerColor)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = OfflineGreen,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sao lưu tệp cục bộ (.json)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Chỉ sao lưu Playlist, Yêu thích & Cài đặt (không gồm file âm thanh)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (isLocalBackupBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = OfflineGreen
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = null,
                        tint = OfflineGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Xuất file Backup (.json)",
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onImportJson,
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = OfflineGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Nhập từ file (.json)",
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = OfflineGreen,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
    )
}

@Composable
fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OfflineGreen,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = OfflineGreen,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = DividerColor
            )
        )
    }
}

@Composable
fun SettingsClickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OfflineGreen,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}
