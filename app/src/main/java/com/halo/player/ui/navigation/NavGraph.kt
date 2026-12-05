package com.halo.player.ui.navigation

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.halo.player.domain.model.Track
import com.halo.player.ui.about.AboutScreen
import com.halo.player.ui.components.AddToPlaylistBottomSheet
import com.halo.player.ui.components.SwipeableMiniPlayer
import com.halo.player.ui.home.HomeScreen
import com.halo.player.ui.home.HomeViewModel
import com.halo.player.ui.library.LibraryScreen
import com.halo.player.ui.library.LibraryViewModel
import com.halo.player.ui.player.NowPlayingScreen
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.playlist.PlaylistDetailScreen
import com.halo.player.ui.playlist.PlaylistDetailViewModel
import com.halo.player.ui.search.SearchScreen
import com.halo.player.ui.search.SearchViewModel
import com.halo.player.ui.settings.SettingsScreen
import com.halo.player.ui.settings.SettingsViewModel
import com.halo.player.ui.theme.DarkBackground
import com.halo.player.ui.theme.DarkSurface
import com.halo.player.ui.theme.OfflineGreen
import com.halo.player.ui.theme.TextSecondary

@Composable
fun MainAppNavHost(
    playbackViewModel: PlaybackViewModel,
    homeViewModel: HomeViewModel,
    searchViewModel: SearchViewModel? = null,
    libraryViewModel: LibraryViewModel? = null,
    settingsViewModel: SettingsViewModel? = null,
    initialSharedUrl: String? = null,
    navigateToNowPlayingTrigger: Int = 0,
    navigateToPlaylistTrigger: Pair<Int, Long>? = null
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route

    val navigateToTab: (String) -> Unit = { targetRoute ->
        if (currentRoute != targetRoute) {
            navController.navigate(targetRoute) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(navigateToNowPlayingTrigger) {
        if (navigateToNowPlayingTrigger > 0 && currentRoute != Screen.NowPlaying.route) {
            navController.navigate(Screen.NowPlaying.route) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(navigateToPlaylistTrigger) {
        val target = navigateToPlaylistTrigger
        if (target != null && target.first > 0) {
            navController.navigate(Screen.PlaylistDetail.createRoute(target.second)) {
                launchSingleTop = true
            }
        }
    }

    val playbackState by playbackViewModel.playbackState.collectAsState()
    val liveTrack by playbackViewModel.currentTrackLive.collectAsState()
    val playlistsState = libraryViewModel?.playlists?.collectAsState()
    val playlists = playlistsState?.value ?: emptyList()

    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var miniPlayerDismissNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(playbackState.currentTrack == null) {
        if (playbackState.currentTrack == null) {
            miniPlayerDismissNonce += 1
        }
    }

    LaunchedEffect(playbackState.errorMessage) {
        val errMsg = playbackState.errorMessage
        if (!errMsg.isNullOrBlank()) {
            Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(playbackViewModel) {
        playbackViewModel.downloadErrors.collect { errMsg ->
            Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
        }
    }

    val isFullScreen = currentRoute == Screen.NowPlaying.route ||
            currentRoute == Screen.About.route
    val showBottomNavBar = !isFullScreen && currentRoute != Screen.PlaylistDetail.route

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = DarkBackground,
        bottomBar = {
            if (!isFullScreen) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = playbackState.currentTrack != null,
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it }
                        ) + fadeIn(),
                        exit = slideOutVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            targetOffsetY = { it }
                        ) + fadeOut()
                    ) {
                        SwipeableMiniPlayer(
                            playbackState = playbackState,
                            dismissNonce = miniPlayerDismissNonce,
                            onDismiss = { playbackViewModel.stop() },
                            isFavoriteOverride = liveTrack?.isFavorite,
                            onToggleFavorite = { playbackViewModel.toggleFavoriteCurrentTrack() },
                            onPlayPause = { playbackViewModel.togglePlayPause() },
                            onNext = { playbackViewModel.playNext() },
                            onClick = { navController.navigate(Screen.NowPlaying.route) }
                        )
                    }

                    if (showBottomNavBar) {
                        NavigationBar(
                            containerColor = DarkSurface.copy(alpha = 0.96f),
                            contentColor = Color.White
                        ) {
                            Screen.bottomNavItems.forEach { screen ->
                                val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(screen.route) },
                                    icon = {
                                        screen.icon?.let { iconVector ->
                                            Icon(
                                                imageVector = iconVector,
                                                contentDescription = screen.title
                                            )
                                        }
                                    },
                                    label = { Text(screen.title) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = OfflineGreen,
                                        selectedTextColor = OfflineGreen,
                                        indicatorColor = OfflineGreen.copy(alpha = 0.14f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(animationSpec = tween(180)) },
                exitTransition = { fadeOut(animationSpec = tween(140)) },
                popEnterTransition = { fadeIn(animationSpec = tween(180)) },
                popExitTransition = { fadeOut(animationSpec = tween(140)) }
            ) {
                composable(Screen.Home.route) {
                    HomeScreen(
                        homeViewModel = homeViewModel,
                        playbackViewModel = playbackViewModel,
                        onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) },
                        onNavigateToLibrary = { navigateToTab(Screen.Library.route) },
                        onNavigateToSettings = { navigateToTab(Screen.Settings.route) },
                        onNavigateToAbout = { navController.navigate(Screen.About.route) },
                        onOpenPlaylist = { playlistId ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(playlistId))
                        },
                        onAddToPlaylist = { track -> trackForPlaylistSheet = track }
                    )
                }

                composable(Screen.Search.route) {
                    if (searchViewModel != null) {
                        SearchScreen(
                            searchViewModel = searchViewModel,
                            playbackViewModel = playbackViewModel,
                            onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) },
                            onOpenPlaylist = { playlistId ->
                                navController.navigate(Screen.PlaylistDetail.createRoute(playlistId))
                            },
                            onAddToPlaylist = { track -> trackForPlaylistSheet = track }
                        )
                    }
                }

                composable(Screen.Library.route) {
                    if (libraryViewModel != null) {
                        LibraryScreen(
                            libraryViewModel = libraryViewModel,
                            playbackViewModel = playbackViewModel,
                            onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) },
                            onOpenPlaylist = { playlistId ->
                                navController.navigate(Screen.PlaylistDetail.createRoute(playlistId))
                            },
                            onAddToPlaylist = { track -> trackForPlaylistSheet = track }
                        )
                    }
                }

                composable(
                    route = Screen.PlaylistDetail.route,
                    arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
                ) {
                    val playlistDetailViewModel: PlaylistDetailViewModel = hiltViewModel()
                    PlaylistDetailScreen(
                        viewModel = playlistDetailViewModel,
                        playbackViewModel = playbackViewModel,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) }
                    )
                }

                composable(Screen.Settings.route) {
                    if (settingsViewModel != null) {
                        SettingsScreen(
                            settingsViewModel = settingsViewModel,
                            onNavigateToAbout = { navController.navigate(Screen.About.route) }
                        )
                    }
                }

                composable(Screen.About.route) {
                    AboutScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(Screen.NowPlaying.route) {
                    NowPlayingScreen(
                        playbackViewModel = playbackViewModel,
                        onCollapse = { navController.popBackStack() },
                        onAddToPlaylist = { track -> trackForPlaylistSheet = track }
                    )
                }
            }
        }
    }

    val pendingTrack = trackForPlaylistSheet
    if (pendingTrack != null && libraryViewModel != null) {
        AddToPlaylistBottomSheet(
            track = pendingTrack,
            playlists = playlists,
            onSelectPlaylist = { playlist ->
                libraryViewModel.addTrackToPlaylist(playlist.id, pendingTrack)
                Toast.makeText(
                    context,
                    "Đã thêm vào \"${playlist.name}\"",
                    Toast.LENGTH_SHORT
                ).show()
                trackForPlaylistSheet = null
            },
            onCreateAndAdd = { newName ->
                libraryViewModel.createPlaylistAndAddTrack(newName, pendingTrack) {
                    trackForPlaylistSheet = null
                }
                Toast.makeText(
                    context,
                    "Đã tạo playlist \"$newName\" & thêm bài hát",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { trackForPlaylistSheet = null }
        )
    }
}
