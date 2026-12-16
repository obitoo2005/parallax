package com.parallax.player.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Person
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
    DISCOVER(DiscoverRoute, R.string.nav_discover, Icons.Rounded.AutoAwesome),
    LIBRARY(LibraryRoute, R.string.nav_library, Icons.Rounded.VideoLibrary),
    MOMENTS(MomentsRoute, R.string.nav_moments, Icons.Rounded.Bookmarks),
    STUDIO(StudioRoute, R.string.nav_studio, Icons.Rounded.ContentCut),
    SPACE(SpaceRoute, R.string.nav_space, Icons.Rounded.Person),
}
