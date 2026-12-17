package com.parallax.player.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.FolderOpen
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
@Serializable data object VaultRoute
@Serializable data object PlaylistsRoute
@Serializable data class PlaylistRoute(val playlistId: Long)
@Serializable data class SmartPlaylistRoute(val id: String)
@Serializable data class SmartPlaylistEditRoute(val id: String = "")
/** [firstVideoId] is -1 when no video is chosen yet. */
@Serializable data class VideoMicroscopeRoute(val uri: String, val positionMs: Long, val frameRate: Float = 0f)
@Serializable data class FocusLensRoute(val uri: String, val positionMs: Long)
@Serializable data class ParallelRoute(val firstVideoId: Long = -1L)

enum class TopDestination(val route: Any, @StringRes val label: Int, val icon: ImageVector) {
    DISCOVER(DiscoverRoute, R.string.nav_discover, Icons.Outlined.Home),
    LIBRARY(LibraryRoute, R.string.nav_library, Icons.Outlined.FolderOpen),
    MOMENTS(MomentsRoute, R.string.nav_moments, Icons.Outlined.BookmarkBorder),
    STUDIO(StudioRoute, R.string.nav_studio, Icons.Outlined.ContentCut),
    SPACE(SpaceRoute, R.string.nav_space, Icons.Outlined.AccountCircle),
}
