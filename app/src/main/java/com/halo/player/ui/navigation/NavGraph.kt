package com.halo.player.ui.navigation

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
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.halo.player.ui.about.AboutScreen
import com.halo.player.ui.components.MiniPlayer
import com.halo.player.ui.home.HomeScreen
import com.halo.player.ui.home.HomeViewModel
import com.halo.player.ui.library.LibraryScreen
import com.halo.player.ui.library.LibraryViewModel
import com.halo.player.ui.permissions.PermissionSetupScreen
import com.halo.player.ui.player.NowPlayingScreen
import com.halo.player.ui.player.PlaybackViewModel
import com.halo.player.ui.search.SearchScreen
import com.halo.player.ui.search.SearchViewModel
import com.halo.player.ui.settings.SettingsScreen
import com.halo.player.ui.settings.SettingsViewModel
import com.halo.player.ui.theme.DarkBackground

@Composable
fun MainAppNavHost(
    playbackViewModel: PlaybackViewModel,
    homeViewModel: HomeViewModel,
    searchViewModel: SearchViewModel? = null,
    libraryViewModel: LibraryViewModel? = null,
    settingsViewModel: SettingsViewModel? = null,
    initialSharedUrl: String? = null
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val playbackState by playbackViewModel.playbackState.collectAsState()
    val isFullScreen = currentRoute == Screen.NowPlaying.route ||
            currentRoute == Screen.PermissionSetup.route ||
            currentRoute == Screen.About.route

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = DarkBackground,
        bottomBar = {
            if (!isFullScreen) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // MiniPlayer bar hiển thị khi đang ở các tab phụ
                    AnimatedVisibility(
                        visible = playbackState.currentTrack != null && currentRoute != Screen.Home.route,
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
                        MiniPlayer(
                            playbackState = playbackState,
                            onPlayPause = { playbackViewModel.togglePlayPause() },
                            onNext = { playbackViewModel.playNext() },
                            onClick = { navController.navigate(Screen.NowPlaying.route) }
                        )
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
                enterTransition = {
                    slideInHorizontally(
                        initialOffsetX = { 300 },
                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                    ) + fadeIn(animationSpec = tween(300))
                },
                exitTransition = {
                    slideOutHorizontally(
                        targetOffsetX = { -300 },
                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(300))
                },
                popEnterTransition = {
                    slideInHorizontally(
                        initialOffsetX = { -300 },
                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                    ) + fadeIn(animationSpec = tween(300))
                },
                popExitTransition = {
                    slideOutHorizontally(
                        targetOffsetX = { 300 },
                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(300))
                }
            ) {
                composable(Screen.Home.route) {
                    HomeScreen(
                        homeViewModel = homeViewModel,
                        playbackViewModel = playbackViewModel,
                        onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) },
                        onNavigateToPermissions = { navController.navigate(Screen.PermissionSetup.route) },
                        onNavigateToLibrary = { navController.navigate(Screen.Library.route) },
                        onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                        onNavigateToAbout = { navController.navigate(Screen.About.route) }
                    )
                }

                composable(Screen.Library.route) {
                    if (libraryViewModel != null) {
                        LibraryScreen(
                            libraryViewModel = libraryViewModel,
                            playbackViewModel = playbackViewModel,
                            onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) }
                        )
                    }
                }

                composable(Screen.Search.route) {
                    if (searchViewModel != null) {
                        SearchScreen(
                            searchViewModel = searchViewModel,
                            playbackViewModel = playbackViewModel,
                            onNavigateToPlayer = { navController.navigate(Screen.NowPlaying.route) }
                        )
                    }
                }

                composable(Screen.Settings.route) {
                    if (settingsViewModel != null) {
                        SettingsScreen(
                            settingsViewModel = settingsViewModel,
                            onNavigateToPermissions = { navController.navigate(Screen.PermissionSetup.route) },
                            onNavigateToAbout = { navController.navigate(Screen.About.route) }
                        )
                    }
                }

                composable(Screen.PermissionSetup.route) {
                    PermissionSetupScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(Screen.About.route) {
                    AboutScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(Screen.NowPlaying.route) {
                    NowPlayingScreen(
                        playbackViewModel = playbackViewModel,
                        onCollapse = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
