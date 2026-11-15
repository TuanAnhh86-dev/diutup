package com.halo.player.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.halo.player.ui.player.SpeedSelectionDialog
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DividerColor
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    onNavigateToPermissions: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {}
) {
    val isDarkMode by settingsViewModel.isDarkMode.collectAsState()
    val seekInterval by settingsViewModel.seekInterval.collectAsState()
    val defaultPlaybackSpeed by settingsViewModel.defaultPlaybackSpeed.collectAsState()
    val pauseOnHeadphoneDisconnect by settingsViewModel.pauseOnHeadphoneDisconnect.collectAsState()
    val sleepTimerFading by settingsViewModel.sleepTimerFading.collectAsState()
    val overlayPrefs by settingsViewModel.overlayPreferences.collectAsState()

    var showSpeedDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)
    ) {
        item {
            Text(
                text = "Cài đặt",
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        // Section: Media Companion & Bong bóng nổi
        item {
            SettingsSectionTitle("Media Companion & Bong bóng nổi")
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Kích thước bong bóng
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BubbleChart, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Kích thước bong bóng: ${(overlayPrefs.bubbleSizeScale * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Slider(
                        value = overlayPrefs.bubbleSizeScale,
                        onValueChange = { settingsViewModel.setBubbleSize(it) },
                        valueRange = 0.7f..1.5f,
                        steps = 7,
                        colors = SliderDefaults.colors(
                            thumbColor = AccentPrimary,
                            activeTrackColor = AccentPrimary
                        ),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                HorizontalDivider(color = DividerColor)

                // Độ mờ
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Opacity, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Độ trong suốt: ${(overlayPrefs.bubbleAlpha * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Slider(
                        value = overlayPrefs.bubbleAlpha,
                        onValueChange = { settingsViewModel.setBubbleAlpha(it) },
                        valueRange = 0.4f..1.0f,
                        steps = 5,
                        colors = SliderDefaults.colors(
                            thumbColor = AccentPrimary,
                            activeTrackColor = AccentPrimary
                        ),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                HorizontalDivider(color = DividerColor)

                // Hút viền
                SettingsSwitchRow(
                    icon = Icons.Rounded.OpenWith,
                    title = "Tự động hút vào mép màn hình",
                    subtitle = "Khi thả tay, bong bóng sẽ tự động bám sát mép trái hoặc phải",
                    checked = overlayPrefs.edgeSnapping,
                    onCheckedChange = { settingsViewModel.setEdgeSnapping(it) }
                )

                HorizontalDivider(color = DividerColor)

                // Ưu tiên YouTube
                SettingsSwitchRow(
                    icon = Icons.Rounded.Subscriptions,
                    title = "Ưu tiên phiên phát YouTube",
                    subtitle = "Tự động chọn điều khiển YouTube khi có nhiều ứng dụng phát cùng lúc",
                    checked = overlayPrefs.prioritizeYouTube,
                    onCheckedChange = { settingsViewModel.setPrioritizeYouTube(it) }
                )

                HorizontalDivider(color = DividerColor)

                // Cấp quyền
                SettingsClickableRow(
                    icon = Icons.Rounded.Security,
                    title = "Thiết lập quyền hệ thống",
                    subtitle = "Quản lý quyền hiển thị nổi và truy cập thông báo media",
                    onClick = onNavigateToPermissions
                )
            }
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
            Spacer(modifier = Modifier.height(90.dp))
        }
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
}

@Composable
fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = AccentPrimary,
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
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextPrimary,
                checkedTrackColor = AccentPrimary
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
        Icon(icon, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
