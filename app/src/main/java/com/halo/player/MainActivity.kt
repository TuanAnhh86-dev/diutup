package com.halo.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase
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

    @Inject
    lateinit var importYouTubePlaylistUseCase: ImportYouTubePlaylistUseCase

    private val playbackViewModel: PlaybackViewModel by viewModels()
    private val homeViewModel: HomeViewModel by viewModels()
    private val searchViewModel: SearchViewModel by viewModels()
    private val libraryViewModel: LibraryViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    private var navigateToNowPlayingTrigger by mutableIntStateOf(0)
    private var navigateToPlaylistTrigger by mutableStateOf<Pair<Int, Long>?>(null)
    private var navigateToDownloadedTrigger by mutableIntStateOf(0)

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
                    navigateToNowPlayingTrigger = navigateToNowPlayingTrigger,
                    navigateToPlaylistTrigger = navigateToPlaylistTrigger,
                    navigateToDownloadedTrigger = navigateToDownloadedTrigger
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

        if (intent.getBooleanExtra(EXTRA_OPEN_DOWNLOADED_LIBRARY, false)) {
            intent.removeExtra(EXTRA_OPEN_DOWNLOADED_LIBRARY)
            navigateToDownloadedTrigger += 1
        }

        try {
            when (intent.action) {
                Intent.ACTION_SEND -> {
                    val mimeType = intent.type.orEmpty()
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if ((mimeType.startsWith("text/") || mimeType.isBlank()) && !sharedText.isNullOrBlank()) {
                        processSharedText(sharedText)
                    }
                }
                Intent.ACTION_VIEW -> {
                    val dataUri = intent.data?.toString()?.trim()
                    if (!dataUri.isNullOrBlank()) {
                        processSharedText(dataUri)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun processSharedText(text: String) {
        val videoId = YouTubeUrlParser.extractVideoId(text)
        val isPlaylist = YouTubeUrlParser.isPlaylistUrl(text)

        if (videoId.isNullOrBlank() && !isPlaylist) {
            return
        }

        if (isPlaylist && videoId.isNullOrBlank()) {
            lifecycleScope.launch {
                try {
                    val imported = importYouTubePlaylistUseCase(text)
                    if (imported != null) {
                        val nextSeq = (navigateToPlaylistTrigger?.first ?: 0) + 1
                        navigateToPlaylistTrigger = nextSeq to imported.playlistId
                        playbackViewModel.playQueue(imported.tracks, 0)
                    }
                } catch (_: Exception) {
                }
            }
            return
        }

        val fullUrl = "https://www.youtube.com/watch?v=$videoId"

        lifecycleScope.launch {
            try {
                val track = youTubeStreamExtractor.resolveTrack(fullUrl)
                if (track != null) {
                    playbackViewModel.playTrack(track)
                    navigateToNowPlayingTrigger += 1
                }
            } catch (_: Exception) {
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

    companion object {
        const val EXTRA_OPEN_DOWNLOADED_LIBRARY = "extra_open_downloaded_library"
    }
}
