package com.halo.player.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.halo.player.HaloApplication
import com.halo.player.companion.accessibility.PlayItAccessibilityService
import com.halo.player.companion.blackscreen.BlackScreenOverlayService
import com.halo.player.companion.media.PlayItNotificationListenerService
import com.halo.player.companion.youtube.YouTubeBackgroundEngine
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.theme.AccentPrimary
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.TextPrimary
import com.halo.player.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    homeViewModel: HomeViewModel? = null,
    playbackViewModel: PlaybackViewModel? = null,
    onNavigateToPlayer: () -> Unit = {},
    onNavigateToPermissions: () -> Unit = {}
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // State quan sát từ YouTubeBackgroundEngine
    val isEngineEnabled by YouTubeBackgroundEngine.isEngineEnabled.collectAsState()
    val isAutoSkipAds by YouTubeBackgroundEngine.isAutoSkipAds.collectAsState()
    val isBackgroundPlayEnabled by YouTubeBackgroundEngine.isBackgroundPlayEnabled.collectAsState()
    val isOledBlackScreen by BlackScreenOverlayService.isBlackScreenActive.collectAsState()
    val skippedAdsCount by YouTubeBackgroundEngine.skippedAdsCount.collectAsState()
    val currentTitle by YouTubeBackgroundEngine.currentTitle.collectAsState()
    val currentArtist by YouTubeBackgroundEngine.currentArtist.collectAsState()
    val currentArtworkUri by YouTubeBackgroundEngine.currentArtworkUri.collectAsState()
    val isBackgroundPlaying by YouTubeBackgroundEngine.isBackgroundPlaying.collectAsState()
    val currentTimeSeconds by YouTubeBackgroundEngine.currentTimeSeconds.collectAsState()
    val durationSeconds by YouTubeBackgroundEngine.durationSeconds.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isBackgroundPlaying) 1.06f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = if (isBackgroundPlaying) 0.85f else 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    // Trạng thái các quyền hệ thống
    var isAccessibilityGranted by remember { mutableStateOf(false) }
    var isNotificationListenerGranted by remember { mutableStateOf(false) }
    var isPostNotificationGranted by remember { mutableStateOf(false) }

    fun refreshPermissions() {
        isAccessibilityGranted = PlayItAccessibilityService.isAccessibilitySettingsEnabled(context)
        isNotificationListenerGranted = PlayItNotificationListenerService.isEnabled(context)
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
        refreshPermissions()
    }

    val requestNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissions()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // --- 1. HEADER ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "PLAY IT",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp
                    ),
                    color = TextPrimary
                )
                Text(
                    text = "Bỏ qua quảng cáo & Phát nền YouTube",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Trạng thái hoạt động
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isEngineEnabled && isAccessibilityGranted) Color(0xFF1B382B) else Color(0xFF382D1B)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isEngineEnabled && isAccessibilityGranted) Color(0xFF4CAF50) else Color(0xFFFFB300))
                    )
                    Text(
                        text = if (isEngineEnabled && isAccessibilityGranted) "Đang hoạt động" else "Chờ kích hoạt",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isEngineEnabled && isAccessibilityGranted) Color(0xFF81C784) else Color(0xFFFFD54F)
                    )
                }
            }
        }

        // --- 2. CÔNG TẮC TỔNG (MASTER TOGGLE) ---
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = DarkSurface
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Chế độ đồng hành YouTube",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tự động bỏ qua quảng cáo trong nền và phát tiếp nhạc lên thanh thông báo khi bạn thoát YouTube.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 18.sp
                        )
                    }

                    Switch(
                        checked = isEngineEnabled,
                        onCheckedChange = { enabled ->
                            YouTubeBackgroundEngine.setEngineEnabled(enabled)
                            if (enabled) {
                                refreshPermissions()
                                if (!PlayItAccessibilityService.isAccessibilitySettingsEnabled(context)) {
                                    Toast.makeText(context, "Vui lòng tìm 'Play It' và BẬT quyền Trợ năng!", Toast.LENGTH_LONG).show()
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        })
                                    } catch (_: Exception) {}
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AccentPrimary,
                            uncheckedThumbColor = Color.Gray,
                            uncheckedTrackColor = DarkSurfaceVariant
                        )
                    )
                }

                // Cảnh báo nếu chưa bật Trợ năng
                if (!isAccessibilityGranted) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF331B1B)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF5252)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    })
                                } catch (_: Exception) {}
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CHƯA BẬT QUYỀN TRỢ NĂNG",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFFF5252)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Bắt buộc để Play It nhận diện được khi bạn thoát YouTube và phát nhạc ngầm. Nhấn vào đây để bật ngay!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFFCDD2),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Nút mở YouTube nhanh
                Button(
                    onClick = {
                        try {
                            val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                            if (intent != null) {
                                context.startActivity(intent)
                            } else {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Không thể mở YouTube", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentPrimary
                    )
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mở YouTube để trải nghiệm ngay", fontWeight = FontWeight.Bold)
                }
            }
        }

        // --- 3. BẢNG THEO DÕI THỜI GIAN THỰC (LIVE STATS & CURRENT TRACK) ---
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Thống kê quảng cáo đã skip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF1E293B),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = AccentPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Quảng cáo đã tự động bỏ qua",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "$skippedAdsCount quảng cáo",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                color = TextPrimary
                            )
                        }
                    }
                }

                Divider(color = DarkSurfaceVariant, thickness = 1.dp)

                // Bài hát đang theo dõi / phát nền
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Thumbnail với hiệu ứng viền phát sáng nhịp thở khi đang phát
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                2.dp,
                                if (isBackgroundPlaying) AccentPrimary.copy(alpha = glowAlpha) else Color.Transparent,
                                RoundedCornerShape(12.dp)
                            )
                            .background(DarkSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!currentArtworkUri.isNullOrBlank()) {
                            AsyncImage(
                                model = currentArtworkUri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Tên bài & Nghệ sĩ
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTitle ?: "Sẵn sàng đồng hành",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentArtist ?: "Mở YouTube để bắt đầu",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Cụm nút điều khiển: Lùi bài (Prev), Play/Pause (Animated Scale), Tiến bài (Next)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { YouTubeBackgroundEngine.playPrevious() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                YouTubeBackgroundEngine.togglePlayPause(context)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .scale(if (isBackgroundPlaying) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(AccentPrimary)
                        ) {
                            Icon(
                                imageVector = if (isBackgroundPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        IconButton(
                            onClick = { YouTubeBackgroundEngine.playNext() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Thanh tiến trình video dễ kéo để tua tới bất kì đoạn nào muốn
                if (durationSeconds > 0 || currentTimeSeconds > 0) {
                    var isUserDragging by remember { mutableStateOf(false) }
                    var draggedProgress by remember { mutableFloatStateOf(0f) }

                    val progressRatio = if (durationSeconds > 0) {
                        (currentTimeSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    val displayProgress = if (isUserDragging) draggedProgress else progressRatio
                    val displayCurrentSec = if (isUserDragging) {
                        (draggedProgress * durationSeconds).toInt()
                    } else {
                        currentTimeSeconds
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        Slider(
                            value = displayProgress,
                            onValueChange = { newVal ->
                                isUserDragging = true
                                draggedProgress = newVal
                            },
                            onValueChangeFinished = {
                                if (durationSeconds > 0) {
                                    val targetMs = (draggedProgress * durationSeconds * 1000L).toLong()
                                    YouTubeBackgroundEngine.seekTo(targetMs)
                                }
                                isUserDragging = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = AccentPrimary,
                                inactiveTrackColor = DarkSurfaceVariant
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val curM = displayCurrentSec / 60
                            val curS = displayCurrentSec % 60
                            val durM = durationSeconds / 60
                            val durS = durationSeconds % 60
                            Text(
                                text = String.format("%02d:%02d", curM, curS),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isUserDragging) AccentPrimary else TextSecondary,
                                fontSize = 11.sp
                            )
                            if (durationSeconds > 0) {
                                Text(
                                    text = String.format("%02d:%02d", durM, durS),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 4. TRẠNG THÁI QUYỀN HỆ THỐNG (SYSTEM PERMISSIONS) ---
        Text(
            text = "YÊU CẦU QUYỀN HỆ THỐNG",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = TextSecondary
        )

        // Quyền 1: Trợ năng (Accessibility)
        PermissionItemCard(
            title = "Quyền Trợ năng (Accessibility)",
            subtitle = "Bắt buộc để tự động bấm 'Bỏ qua quảng cáo' trong nền không cần chạm.",
            isGranted = isAccessibilityGranted,
            onActionClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                } catch (e: Exception) {
                    Toast.makeText(context, "Không thể mở Cài đặt Trợ năng", Toast.LENGTH_SHORT).show()
                }
            }
        )

        // Quyền 2: Truy cập Thông báo (Notification Listener)
        PermissionItemCard(
            title = "Quyền Truy cập Thông báo (Notification Access)",
            subtitle = "Để nhận diện bài hát, ca sĩ và ảnh bìa YouTube để đưa lên thanh thông báo.",
            isGranted = isNotificationListenerGranted,
            onActionClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                } catch (e: Exception) {
                    Toast.makeText(context, "Không thể mở Cài đặt Thông báo", Toast.LENGTH_SHORT).show()
                }
            }
        )

        // Quyền 3: Gửi thông báo (POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionItemCard(
                title = "Quyền Hiển thị Thông báo",
                subtitle = "Để hiển thị thanh điều khiển phát nhạc kiểu Spotify trên thanh trạng thái.",
                isGranted = isPostNotificationGranted,
                onActionClick = {
                    requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            )
        }

        // --- 5. CÀI ĐẶT & TIỆN ÍCH (SETTINGS INLINE) ---
        Text(
            text = "CÀI ĐẶT & TÙY CHỌN",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = TextSecondary
        )

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                // Tùy chọn 1: Tự động skip ads
                SettingRow(
                    icon = Icons.Rounded.Security,
                    title = "Tự động bỏ qua quảng cáo",
                    subtitle = "Tự động bấm Skip Ad sau 0 giây khi nút xuất hiện",
                    checked = isAutoSkipAds,
                    onCheckedChange = { YouTubeBackgroundEngine.setAutoSkipAds(it) }
                )

                Divider(color = DarkSurfaceVariant, thickness = 1.dp)

                // Tùy chọn 2: Phát nhạc dưới nền khi thoát
                SettingRow(
                    icon = Icons.Rounded.Headphones,
                    title = "Phát tiếp dưới nền khi thoát YouTube",
                    subtitle = "Tự động đưa bài hát lên thanh thông báo kiểu Spotify khi về màn hình chính",
                    checked = isBackgroundPlayEnabled,
                    onCheckedChange = { YouTubeBackgroundEngine.setBackgroundPlayEnabled(it) }
                )

                Divider(color = DarkSurfaceVariant, thickness = 1.dp)

                // Tùy chọn 3: Màn hình đen OLED tiết kiệm pin
                SettingRow(
                    icon = Icons.Rounded.DarkMode,
                    title = "Màn hình đen tiết kiệm pin OLED",
                    subtitle = "Phủ đen màn hình khi nghe nhạc YouTube giúp tiết kiệm 90% pin",
                    checked = isOledBlackScreen,
                    onCheckedChange = { enabled ->
                        YouTubeBackgroundEngine.setOledBlackScreenEnabled(enabled)
                        if (enabled) {
                            if (Settings.canDrawOverlays(context)) {
                                BlackScreenOverlayService.start(context)
                            } else {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            }
                        } else {
                            BlackScreenOverlayService.stop(context)
                        }
                    }
                )
            }
        }

        // --- 6. HƯỚNG DẪN 3 BƯỚC SỬ DỤNG ---
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurfaceVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Cách sử dụng cực kỳ đơn giản:",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )

                GuideStep(step = "1", text = "Bật Quyền Trợ năng và Quyền Thông báo ở trên.")
                GuideStep(step = "2", text = "Mở ứng dụng YouTube và bấm phát video bạn muốn.")
                GuideStep(step = "3", text = "Quảng cáo sẽ tự động được bỏ qua; khi thoát ra màn hình chính, nhạc sẽ tự nhảy lên thanh thông báo để bạn tiếp tục nghe!")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PermissionItemCard(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onActionClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = DarkSurface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (isGranted) Color(0xFF4CAF50) else Color(0xFFFFB300),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 16.sp
                )
            }

            if (!isGranted) {
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentPrimary
                    )
                ) {
                    Text("Kích hoạt", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF1B382B)
                ) {
                    Text(
                        text = "Đã bật",
                        color = Color(0xFF81C784),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AccentPrimary,
                modifier = Modifier.size(24.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 16.sp
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AccentPrimary,
                uncheckedThumbColor = Color.Gray,
                uncheckedTrackColor = DarkSurfaceVariant
            )
        )
    }
}

@Composable
private fun GuideStep(step: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = AccentPrimary,
            modifier = Modifier.size(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
