package com.halo.player.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector? = null) {
    object Home : Screen("home", "Trang chủ", Icons.Rounded.Home)
    object Search : Screen("search", "Tìm kiếm", Icons.Rounded.Search)
    object Library : Screen("library", "Thư viện", Icons.Rounded.LibraryMusic)
    object Settings : Screen("settings", "Cài đặt", Icons.Rounded.Settings)
    object NowPlaying : Screen("now_playing", "Đang phát")
    object About : Screen("about", "Giới thiệu")
    object PlaylistDetail : Screen("playlist_detail/{playlistId}", "Danh sách phát") {
        fun createRoute(playlistId: Long) = "playlist_detail/$playlistId"
    }

    companion object {
        val bottomNavItems: List<Screen> by lazy {
            listOf(Home, Search, Library, Settings)
        }
    }
}
