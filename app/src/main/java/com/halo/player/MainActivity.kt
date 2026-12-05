package com.halo.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.ui.home.HomeViewModel
import com.halo.player.ui.library.LibraryViewModel
import com.halo.player.ui.navigation.MainAppNavHost
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.search.SearchViewModel
import com.halo.player.ui.settings.SettingsViewModel
import com.halo.player.ui.theme.HaloPlayerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var youTubeStreamExtractor: YouTubeStreamExtractor

    private val playbackViewModel: PlaybackViewModel by viewModels()
    private val homeViewModel: HomeViewModel by viewModels()
    private val searchViewModel: SearchViewModel by viewModels()
    private val libraryViewModel: LibraryViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    private var sharedYouTubeUrl by mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Handled by OS */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        setContent {
            HaloPlayerTheme {
                MainAppNavHost(
                    playbackViewModel = playbackViewModel,
                    homeViewModel = homeViewModel,
                    searchViewModel = searchViewModel,
                    libraryViewModel = libraryViewModel,
                    settingsViewModel = settingsViewModel,
                    initialSharedUrl = sharedYouTubeUrl
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
                    processSharedText(sharedText)
                }
            }
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data?.toString() ?: ""
                processSharedText(dataUri)
            }
        }
    }

    private fun processSharedText(text: String) {
        val videoId = YouTubeUrlParser.extractVideoId(text)
        if (videoId != null) {
            val fullUrl = "https://www.youtube.com/watch?v=$videoId"
            sharedYouTubeUrl = fullUrl
            lifecycleScope.launch {
                val track = youTubeStreamExtractor.resolveTrack(fullUrl)
                if (track != null) {
                    playbackViewModel.playTrack(track)
                    Toast.makeText(
                        this@MainActivity,
                        "Play It: Đang phát nền ${track.title}",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Không thể phân giải luồng âm thanh YouTube",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
