package com.parallax.player.ui.navigation

import com.parallax.core.command.StudioToolName
import com.parallax.core.query.LibraryQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hand-offs between screens that don't share a ViewModel: the command palette asking the
 * Library to show a filtered view, or Studio to open a tool for the current video.
 */
@Singleton
class UiRequests @Inject constructor() {
    private val _libraryQuery = MutableStateFlow<Pair<LibraryQuery, String>?>(null)
    val libraryQuery: StateFlow<Pair<LibraryQuery, String>?> = _libraryQuery.asStateFlow()

    private val _studioTool = MutableStateFlow<Pair<StudioToolName, Long?>?>(null)
    val studioTool: StateFlow<Pair<StudioToolName, Long?>?> = _studioTool.asStateFlow()

    fun showInLibrary(query: LibraryQuery, description: String) { _libraryQuery.value = query to description }
    fun consumeLibraryQuery() { _libraryQuery.value = null }

    fun openStudioTool(tool: StudioToolName, videoId: Long?) { _studioTool.value = tool to videoId }
    fun consumeStudioTool() { _studioTool.value = null }
}
