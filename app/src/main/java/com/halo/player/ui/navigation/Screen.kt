package com.halo.player.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector? = null) {
    object Home : Screen("home", "Home", Icons.Rounded.Home)
    object Search : Screen("search", "Search", Icons.Rounded.Search)
    object Library : Screen("library", "Library", Icons.Rounded.LibraryMusic)
    object Settings : Screen("settings", "Settings", Icons.Rounded.Settings)
    object NowPlaying : Screen("now_playing", "Now Playing")
    object MediaCompanion : Screen("companion", "Companion", Icons.Rounded.Sensors)
    object PermissionSetup : Screen("permission_setup", "Quyền")
    object About : Screen("about", "Giới thiệu")

    companion object {
        val bottomNavItems = listOf(Home, MediaCompanion, Library, Settings)
    }
}
