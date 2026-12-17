package com.parallax.player.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.parallax.player.R
import kotlinx.serialization.Serializable

@Serializable data object DiscoverRoute
@Serializable data object LibraryRoute
@Serializable data object MomentsRoute
@Serializable data object StudioRoute
@Serializable data object SpaceRoute
@Serializable data object PlayerRoute
@Serializable data object CapabilitiesRoute
@Serializable data object PlaybackSettingsRoute
@Serializable data object HistoryRoute
@Serializable data class DetailsRoute(val videoId: Long)
@Serializable data class LensRoute(val videoId: Long)
@Serializable data object TeleportRoute
@Serializable data object QuantumQueueRoute
@Serializable data object DnaRoute
@Serializable data object TimeMachineRoute
/** [importUri] is a library video to move in once the vault is open; empty for none. */
@Serializable data class VaultRoute(val importUri: String = "")
@Serializable data object PlaylistsRoute
@Serializable data class PlaylistRoute(val playlistId: Long)
@Serializable data class SmartPlaylistRoute(val id: String)
@Serializable data class SmartPlaylistEditRoute(val id: String = "")
/** [firstVideoId] is -1 when no video is chosen yet. */
@Serializable data class VideoMicroscopeRoute(val uri: String, val positionMs: Long, val frameRate: Float = 0f)
@Serializable data class FocusLensRoute(val uri: String, val positionMs: Long)
@Serializable data class ParallelRoute(val firstVideoId: Long = -1L)

enum class TopDestination(val route: Any, @StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    DISCOVER(DiscoverRoute, R.string.nav_discover, Icons.Outlined.Home, Icons.Rounded.Home),
    LIBRARY(LibraryRoute, R.string.nav_library, Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary),
    MOMENTS(MomentsRoute, R.string.nav_moments, Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
    STUDIO(StudioRoute, R.string.nav_studio, Icons.Outlined.ContentCut, Icons.Rounded.ContentCut),
    SPACE(SpaceRoute, R.string.nav_space, Icons.Outlined.Face, Icons.Rounded.Face),
}
