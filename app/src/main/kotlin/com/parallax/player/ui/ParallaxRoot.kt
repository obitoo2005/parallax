package com.parallax.player.ui

import com.parallax.player.ui.timemachine.TimeMachineScreen
import com.parallax.player.ui.navigation.TimeMachineRoute
import com.parallax.player.ui.navigation.GlassNavBar
import com.parallax.player.ui.navigation.rememberScreenMotion
import com.parallax.player.ui.navigation.VaultRoute
import com.parallax.player.ui.navigation.PlaylistsRoute
import com.parallax.player.ui.navigation.PlaylistRoute
import com.parallax.player.ui.navigation.SmartPlaylistRoute
import com.parallax.player.ui.navigation.SmartPlaylistEditRoute
import com.parallax.player.ui.navigation.ParallelRoute
import com.parallax.player.ui.navigation.VideoMicroscopeRoute
import com.parallax.player.ui.navigation.FocusLensRoute
import com.parallax.player.ui.lens.FocusLensScreen
import com.parallax.player.ui.scope.VideoMicroscopeScreen
import com.parallax.player.ui.parallel.ParallelRealityScreen
import com.parallax.player.ui.playlists.PlaylistsScreen
import com.parallax.player.ui.playlists.PlaylistDetailScreen
import com.parallax.player.ui.vault.VaultScreen
import com.parallax.player.ui.dna.DnaScreen
import com.parallax.player.ui.queue.QuantumQueueScreen
import com.parallax.player.ui.navigation.DnaRoute
import com.parallax.player.ui.navigation.QuantumQueueRoute
import com.parallax.player.ui.navigation.TeleportRoute
import com.parallax.player.ui.navigation.LensRoute
import com.parallax.player.ui.teleport.TeleportScreen
import com.parallax.player.ui.lens.TemporalLensScreen
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.parallax.core.command.Destination
import com.parallax.player.ActivityBridge
import com.parallax.player.LocalActivityBridge
import com.parallax.player.data.media.MediaPermissions
import com.parallax.player.ui.command.CommandPalette
import com.parallax.player.ui.components.AccessActions
import com.parallax.player.ui.components.LocalAccessActions
import com.parallax.player.ui.components.LocalCommandLauncher
import com.parallax.player.ui.components.MiniPlayer
import com.parallax.player.ui.discover.DiscoverScreen
import com.parallax.player.ui.library.DetailsScreen
import com.parallax.player.ui.library.LibraryScreen
import com.parallax.player.ui.moments.MomentsScreen
import com.parallax.player.ui.navigation.CapabilitiesRoute
import com.parallax.player.ui.navigation.DetailsRoute
import com.parallax.player.ui.navigation.DiscoverRoute
import com.parallax.player.ui.navigation.HistoryRoute
import com.parallax.player.ui.navigation.LibraryRoute
import com.parallax.player.ui.navigation.MomentsRoute
import com.parallax.player.ui.navigation.PlaybackSettingsRoute
import com.parallax.player.ui.navigation.PlayerRoute
import com.parallax.player.ui.navigation.SpaceRoute
import com.parallax.player.ui.navigation.StudioRoute
import com.parallax.player.ui.navigation.TopDestination
import com.parallax.player.ui.player.PlayerScreen
import com.parallax.player.ui.space.CapabilitiesScreen
import com.parallax.player.ui.space.HistoryScreen
import com.parallax.player.ui.space.PlaybackSettingsScreen
import com.parallax.player.ui.space.SpaceScreen
import com.parallax.player.ui.studio.StudioScreen
import com.parallax.player.R
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.ParallaxTheme
import com.parallax.player.ui.theme.Palettes
import com.parallax.player.ui.theme.backdropSource
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxWidth

@Composable
fun ParallaxRoot(appViewModel: AppViewModel, bridge: ActivityBridge) {
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val s = settings ?: run {
        // DataStore answers in milliseconds; keep the window's own colour until then.
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFF4F2EF)))
        return
    }
    ParallaxTheme(Palettes.byKey(s.themeKey), reduceMotion = s.reduceMotion) {
        CompositionLocalProvider(LocalActivityBridge provides bridge) {
            AppShell(appViewModel)
        }
    }
}

@Composable
private fun AppShell(appViewModel: AppViewModel) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val hasMedia by appViewModel.hasMedia.collectAsStateWithLifecycle()
    var crashReport by remember { mutableStateOf(com.parallax.player.CrashLog.read(context)) }
    var paletteOpen by rememberSaveable { mutableStateOf(false) }
    var deniedBefore by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.none { it }) deniedBefore = true
        appViewModel.refreshLibrary()
    }
    val openFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(appViewModel::handleExternal)
    }
    val accessActions = AccessActions(
        requestAccess = { permissionLauncher.launch(MediaPermissions.requestable()) },
        openFile = { openFileLauncher.launch(arrayOf("video/*")) },
        openAppSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
        deniedBefore = deniedBefore,
    )

    crashReport?.let { report ->
        CrashReportDialog(
            report = report,
            onCopy = {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText(context.getString(R.string.crash_clip_label), report))
                com.parallax.player.CrashLog.clear(context)
                crashReport = null
            },
            onDismiss = { com.parallax.player.CrashLog.clear(context); crashReport = null },
        )
    }

    LaunchedEffect(Unit) {
        appViewModel.eventFlow.collect { event ->
            when (event) {
                AppEvent.OpenPlayer -> nav.navigate(PlayerRoute) { launchSingleTop = true }
                is AppEvent.Navigate -> nav.navigateTo(event.destination)
                is AppEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val onPlayer = destination?.hasRoute(PlayerRoute::class) == true
    val currentTop = TopDestination.entries.firstOrNull { top -> destination?.hierarchy?.any { it.hasRoute(top.route::class) } == true }
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    // Dark status bar icons on light screens; the player is always dark.
    val view = androidx.compose.ui.platform.LocalView.current
    val lightBars = palette.isLight && !onPlayer
    androidx.compose.runtime.SideEffect {
        view.context.findActivity()?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
    }

    val backdrop = remember { com.parallax.player.ui.theme.BackdropState() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.parallax.player.ui.theme.AppIcons.warmUp() }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    var overlayHeight by remember { mutableStateOf(0.dp) }
    var sheetVideo by remember { mutableStateOf<com.parallax.player.data.repo.LibraryVideo?>(null) }
    val handlers = remember(appViewModel, nav) {
        com.parallax.player.ui.components.VideoActionHandlers(
            playNext = appViewModel::playNext,
            addToQueue = appViewModel::addToQueue,
            setFavorite = appViewModel::setFavorite,
            addMoment = appViewModel::addMoment,
            rename = appViewModel::rename,
            moveToPrivateSpace = { v -> nav.navigate(VaultRoute(importUri = v.uri.toString())) },
            fileInfo = { v -> nav.navigate(DetailsRoute(v.id)) },
            onTrashed = appViewModel::onTrashed,
            addAllToQueue = appViewModel::addAllToQueue,
            setFavoriteAll = appViewModel::setFavoriteAll,
        )
    }

    CompositionLocalProvider(
        LocalCommandLauncher provides { paletteOpen = true },
        LocalAccessActions provides accessActions,
        com.parallax.player.ui.components.LocalVideoActions provides { v -> sheetVideo = v },
        com.parallax.player.ui.components.LocalVideoActionHandlers provides handlers,
    ) {
        Row(Modifier.fillMaxSize().background(palette.background)) {
            if (wide && !onPlayer && currentTop != null) {
                NavigationRail(containerColor = palette.background, modifier = Modifier.statusBarsPadding()) {
                    TopDestination.entries.forEach { top ->
                        NavigationRailItem(
                            selected = top == currentTop,
                            onClick = { nav.navigateTop(top) },
                            icon = { Icon(if (top == currentTop) top.selectedIcon else top.icon, contentDescription = null) },
                            label = { Text(stringResource(top.label)) },
                            colors = NavigationRailItemDefaults.colors(indicatorColor = palette.accent.copy(alpha = 0.16f)),
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxSize()) {
                // Everything here is what the bars and sheets see through.
                Box(
                    Modifier.fillMaxSize()
                        // No blur of the whole screen when the actions sheet opens: switching it on cost a
                        // dropped frame at the start of the slide. The sheet's own glass blurs what's behind it.
                        .backdropSource(backdrop),
                ) {
                    val motion = rememberScreenMotion()
                    CompositionLocalProvider(com.parallax.player.ui.components.LocalBottomInset provides overlayHeight) {
                    NavHost(
                        nav, startDestination = DiscoverRoute,
                        // Main screens scroll under the floating bar; others stop above the mini player.
                        modifier = Modifier.fillMaxSize().padding(bottom = if (currentTop == null && !onPlayer) overlayHeight else 0.dp),
                        enterTransition = { motion.enter(initialState.destination, targetState.destination) },
                        exitTransition = { motion.exit(initialState.destination, targetState.destination) },
                        popEnterTransition = { motion.popEnter(initialState.destination, targetState.destination) },
                        popExitTransition = { motion.popExit(initialState.destination, targetState.destination) },
                    ) {
                        composable<DiscoverRoute> {
                            DiscoverScreen(
                                onOpenDetails = { nav.navigate(DetailsRoute(it)) },
                                onPlay = appViewModel::play,
                                onOpenTeleport = { nav.navigate(TeleportRoute) { launchSingleTop = true } },
                                onOpenLibrary = { nav.navigateTop(TopDestination.LIBRARY) },
                            )
                        }
                        composable<LibraryRoute> {
                            LibraryScreen(
                                onOpenDetails = { nav.navigate(DetailsRoute(it)) },
                                onPlay = appViewModel::play,
                                onOpenQueue = { nav.navigate(QuantumQueueRoute) { launchSingleTop = true } },
                                onOpenPlaylists = { nav.navigate(PlaylistsRoute) { launchSingleTop = true } },
                            )
                        }
                        composable<MomentsRoute> { MomentsScreen(onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } }) }
                        composable<StudioRoute> { StudioScreen() }
                        composable<SpaceRoute> {
                            SpaceScreen(
                                onOpenCapabilities = { nav.navigate(CapabilitiesRoute) },
                                onOpenPlaybackSettings = { nav.navigate(PlaybackSettingsRoute) },
                                onOpenHistory = { nav.navigate(HistoryRoute) },
                                onOpenDna = { nav.navigate(DnaRoute) },
                                onOpenTimeMachine = { nav.navigate(TimeMachineRoute) },
                                onOpenVault = { nav.navigate(VaultRoute()) },
                                onOpenParallel = { nav.navigate(ParallelRoute()) },
                                onRescan = appViewModel::refreshLibrary,
                            )
                        }
                        composable<CapabilitiesRoute> { CapabilitiesScreen(onBack = { nav.popBackStack() }) }
                        composable<PlaybackSettingsRoute> { PlaybackSettingsScreen(onBack = { nav.popBackStack() }) }
                        composable<HistoryRoute> { HistoryScreen(onBack = { nav.popBackStack() }) }
                        composable<DetailsRoute> { entry ->
                            DetailsScreen(
                                videoId = entry.toRoute<DetailsRoute>().videoId,
                                onBack = { nav.popBackStack() },
                                onPlay = { v -> appViewModel.play(listOf(v), 0) },
                                onOpenLens = { nav.navigate(LensRoute(it)) },
                                onCompare = { nav.navigate(ParallelRoute(it)) },
                            )
                        }
                        composable<ParallelRoute> { entry ->
                            ParallelRealityScreen(
                                firstVideoId = entry.toRoute<ParallelRoute>().firstVideoId.takeIf { it >= 0 },
                                onBack = { nav.popBackStack() },
                            )
                        }
                        composable<LensRoute> { entry ->
                            TemporalLensScreen(
                                videoId = entry.toRoute<LensRoute>().videoId,
                                onBack = { nav.popBackStack() },
                                onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } },
                                onOpenDetails = { nav.navigate(DetailsRoute(it)) },
                            )
                        }
                        composable<QuantumQueueRoute> {
                            QuantumQueueScreen(onBack = { nav.popBackStack() }, onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } })
                        }
                        composable<DnaRoute> { DnaScreen(onBack = { nav.popBackStack() }) }
                        composable<TimeMachineRoute> {
                            TimeMachineScreen(onBack = { nav.popBackStack() }, onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } })
                        }
                        composable<PlaylistsRoute> {
                            PlaylistsScreen(
                                onBack = { nav.popBackStack() },
                                onOpen = { nav.navigate(PlaylistRoute(it)) },
                                onOpenSmart = { nav.navigate(SmartPlaylistRoute(it)) },
                                onNewSmart = { nav.navigate(SmartPlaylistEditRoute()) },
                            )
                        }
                        composable<SmartPlaylistRoute> { entry ->
                            com.parallax.player.ui.playlists.SmartPlaylistScreen(
                                playlistId = entry.toRoute<SmartPlaylistRoute>().id,
                                onBack = { nav.popBackStack() },
                                onEdit = { nav.navigate(SmartPlaylistEditRoute(it)) },
                                onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } },
                            )
                        }
                        composable<SmartPlaylistEditRoute> { entry ->
                            val editing = entry.toRoute<SmartPlaylistEditRoute>().id
                            com.parallax.player.ui.playlists.SmartPlaylistEditorScreen(
                                playlistId = editing,
                                onBack = { nav.popBackStack() },
                                onSaved = { id ->
                                    if (editing.isBlank()) {
                                        nav.navigate(SmartPlaylistRoute(id)) { popUpTo<SmartPlaylistEditRoute> { inclusive = true } }
                                    } else nav.popBackStack()
                                },
                            )
                        }
                        composable<PlaylistRoute> { entry ->
                            PlaylistDetailScreen(
                                playlistId = entry.toRoute<PlaylistRoute>().playlistId,
                                onBack = { nav.popBackStack() },
                                onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } },
                            )
                        }
                        composable<VaultRoute> { entry ->
                            VaultScreen(
                                importUri = entry.toRoute<VaultRoute>().importUri.takeIf { it.isNotEmpty() }?.let(android.net.Uri::parse),
                                onBack = { nav.popBackStack() },
                                onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } },
                            )
                        }
                        composable<TeleportRoute> {
                            TeleportScreen(
                                onBack = { nav.popBackStack() },
                                onOpenPlayer = { nav.navigate(PlayerRoute) { launchSingleTop = true } },
                            )
                        }
                        composable<PlayerRoute> {
                            PlayerScreen(
                                onClose = { nav.popBackStack() },
                                onOpenVideoMicroscope = { u, ms, fr -> nav.navigate(VideoMicroscopeRoute(u, ms, fr ?: 0f)) },
                                onOpenFocusLens = { u, ms -> nav.navigate(FocusLensRoute(u, ms)) },
                            )
                        }
                        composable<FocusLensRoute> { entry ->
                            val r = entry.toRoute<FocusLensRoute>()
                            FocusLensScreen(
                                uri = android.net.Uri.parse(r.uri),
                                positionMs = r.positionMs,
                                onBack = { nav.popBackStack() },
                            )
                        }
                        composable<VideoMicroscopeRoute> { entry ->
                            val r = entry.toRoute<VideoMicroscopeRoute>()
                            VideoMicroscopeScreen(
                                uri = android.net.Uri.parse(r.uri),
                                positionMs = r.positionMs,
                                frameRate = r.frameRate.takeIf { it > 0f },
                                onBack = { nav.popBackStack() },
                            )
                        }
                    }
                    }
                }
                CompositionLocalProvider(com.parallax.player.ui.theme.LocalBackdrop provides backdrop) {
                    // The actions sheet is see-through glass, so the bar and mini player fade out under it.
                    val barAlpha by androidx.compose.animation.core.animateFloatAsState(if (sheetVideo != null || paletteOpen) 0f else 1f, label = "barAlpha")
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { alpha = barAlpha }) {
                        SnackbarHost(snackbar, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp))
                        Column(Modifier.fillMaxWidth().onSizeChanged { overlayHeight = with(density) { it.height.toDp() } }) {
                            if (!onPlayer && hasMedia) {
                                MiniPlayer(
                                    stateFlow = appViewModel.playback,
                                    progress = appViewModel.progress,
                                    onOpen = { nav.navigate(PlayerRoute) { launchSingleTop = true } },
                                    onToggle = appViewModel::togglePlay,
                                    onNext = appViewModel::next,
                                    onClose = appViewModel::closePlayback,
                                    video = { m ->
                                        com.parallax.player.ui.player.VideoSurface(
                                            controller = appViewModel.controller,
                                            kind = com.parallax.player.data.settings.VideoSurfaceKind.TEXTURE,
                                            modifier = m,
                                        )
                                    },
                                )
                            }
                            if (!wide && !onPlayer && currentTop != null) {
                                GlassNavBar(current = currentTop, onSelect = { nav.navigateTop(it) })
                            }
                        }
                    }
                    com.parallax.player.ui.components.VideoActionsSheet(sheetVideo, onDismiss = { sheetVideo = null }, handlers = handlers)
                    CommandPalette(visible = paletteOpen, onRun = appViewModel::runCommand, onDismiss = { paletteOpen = false })
                }
            }
        }
    }
}

private fun NavHostController.navigateTop(top: TopDestination) {
    navigate(top.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.navigateTo(destination: Destination) {
    when (destination) {
        Destination.DISCOVER -> navigateTop(TopDestination.DISCOVER)
        Destination.LIBRARY -> navigateTop(TopDestination.LIBRARY)
        Destination.MOMENTS -> navigateTop(TopDestination.MOMENTS)
        Destination.STUDIO -> navigateTop(TopDestination.STUDIO)
        Destination.SPACE -> navigateTop(TopDestination.SPACE)
        Destination.DEVICE_CAPABILITIES -> navigate(CapabilitiesRoute) { launchSingleTop = true }
    }
}

/** Shown once after the app closed unexpectedly, so the details can be copied and passed on. */
@Composable
private fun CrashReportDialog(report: String, onCopy: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    com.parallax.player.ui.components.glass.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.crash_title), color = p.textPrimary) },
        text = {
            androidx.compose.foundation.layout.Column {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.crash_body), color = p.textSecondary)
                androidx.compose.material3.Text(
                    report.lineSequence().take(8).joinToString("\n"),
                    color = p.textSecondary,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    maxLines = 8,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onCopy) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.crash_copy)) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.action_close)) } },
    )
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
