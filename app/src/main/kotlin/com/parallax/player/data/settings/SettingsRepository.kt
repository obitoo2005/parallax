package com.parallax.player.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.parallax.core.query.SortField
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ControlMode { STANDARD, MINIMAL, CINEMA, PRECISION }
enum class AtmosphereStyle { EDGE_GLOW, GRADIENT, LETTERBOX }

enum class LibraryLayout { GRID, LIST, COMPACT, POSTERS, FOLDERS }
enum class VideoSurfaceKind {
    /** TextureView: supports zoom, pan, rotation and frame capture. */
    TEXTURE,
    /** SurfaceView: best battery and HDR output, but no frame capture. */
    SURFACE,
}

data class SubtitleStyle(
    val sizeSp: Float = 20f,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val backgroundOpacity: Float = 0.35f,
    val bold: Boolean = false,
    val outline: Boolean = true,
    val bottomPaddingFraction: Float = 0.06f,
)

data class AppSettings(
    val themeKey: String = "amoled",
    val controlMode: ControlMode = ControlMode.STANDARD,
    val skipSeconds: Int = 10,
    val doubleTapSeekSeconds: Int = 10,
    val longPressSpeed: Float = 2f,
    val defaultSpeed: Float = 1f,
    val resumePlayback: Boolean = true,
    val completionThreshold: Float = 0.95f,
    val keepScreenOn: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val autoPip: Boolean = true,
    val autoRotate: Boolean = true,
    val surfaceKind: VideoSurfaceKind = VideoSurfaceKind.TEXTURE,
    val ambientLight: Boolean = true,
    val ambientIntensity: Float = 0.55f,
    val gestureSeek: Boolean = true,
    val gestureBrightness: Boolean = true,
    val gestureVolume: Boolean = true,
    val gestureZoom: Boolean = true,
    val gestureDoubleTap: Boolean = true,
    val gestureLongPressBoost: Boolean = true,
    val leftHanded: Boolean = false,
    val haptics: Boolean = true,
    val historyEnabled: Boolean = true,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val librarySort: SortField = SortField.DATE_ADDED,
    val librarySortDescending: Boolean = true,
    val libraryLayout: LibraryLayout = LibraryLayout.GRID,
    val reduceMotion: Boolean = false,
    /** Analyse unanalysed videos while charging. Off by default to spare the battery. */
    val analyzeInBackground: Boolean = false,
    /** Scene Deck: skip scenes the user hid. */
    val skipHiddenScenes: Boolean = true,
    /** Playback Time Machine: save automatic checkpoints. */
    val timeMachine: Boolean = true,
    val atmosphereStyle: AtmosphereStyle = AtmosphereStyle.EDGE_GLOW,
    /** Cinematic Atmosphere: dims everything but the picture. */
    val darkRoom: Boolean = false,
    /** Shadow Room: how dark the surroundings get, 0..1. */
    val shadowDarkness: Float = 0.85f,
    /** Shadow Room: also lower the screen brightness by the darkness level. */
    val shadowDimScreen: Boolean = false,
    /** Shadow Room: only play, the seek bar and the session clock. */
    val shadowMinimal: Boolean = true,
    /** Shadow Room: Do Not Disturb level, used only when the user granted access. */
    val shadowDnd: com.parallax.player.playback.ShadowDnd = com.parallax.player.playback.ShadowDnd.OFF,
    /** Shadow Room: pause when the last headphones disconnect. */
    val shadowHeadphonesOnly: Boolean = false,
    val eqEnabled: Boolean = false,
    /** Equalizer band levels in millibels, comma-separated, or empty for flat. */
    val eqLevels: String = "",
    /** Loudness gain in millibels (0 = off). */
    val loudnessGainMb: Int = 0,
    /** In-app stereo mix: -1 left .. 1 right. */
    val stereoBalance: Float = 0f,
    val stereoMono: Boolean = false,
    val stereoSwap: Boolean = false,
    /** Audio delay sync in milliseconds; positive plays the sound later. */
    val audioDelayMs: Int = 0,
    val dynamicsMode: com.parallax.core.audio.DynamicsMode = com.parallax.core.audio.DynamicsMode.OFF,
    val voiceFocus: Boolean = false,
    /** Draws the live spectrum over the video. */
    val showSpectrum: Boolean = false,
)

@Singleton
class SettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val controlMode = stringPreferencesKey("control_mode")
        val skip = intPreferencesKey("skip_seconds")
        val doubleTap = intPreferencesKey("double_tap_seconds")
        val longPressSpeed = floatPreferencesKey("long_press_speed")
        val defaultSpeed = floatPreferencesKey("default_speed")
        val resume = booleanPreferencesKey("resume")
        val completion = floatPreferencesKey("completion_threshold")
        val keepOn = booleanPreferencesKey("keep_screen_on")
        val background = booleanPreferencesKey("background_playback")
        val autoPip = booleanPreferencesKey("auto_pip")
        val autoRotate = booleanPreferencesKey("auto_rotate")
        val surface = stringPreferencesKey("surface_kind")
        val ambient = booleanPreferencesKey("ambient")
        val ambientIntensity = floatPreferencesKey("ambient_intensity")
        val gSeek = booleanPreferencesKey("g_seek")
        val gBright = booleanPreferencesKey("g_brightness")
        val gVol = booleanPreferencesKey("g_volume")
        val gZoom = booleanPreferencesKey("g_zoom")
        val gDouble = booleanPreferencesKey("g_double_tap")
        val gLong = booleanPreferencesKey("g_long_press")
        val leftHanded = booleanPreferencesKey("left_handed")
        val haptics = booleanPreferencesKey("haptics")
        val history = booleanPreferencesKey("history_enabled")
        val subSize = floatPreferencesKey("sub_size")
        val subColor = intPreferencesKey("sub_color")
        val subBg = floatPreferencesKey("sub_bg")
        val subBold = booleanPreferencesKey("sub_bold")
        val subOutline = booleanPreferencesKey("sub_outline")
        val subPad = floatPreferencesKey("sub_pad")
        val sort = stringPreferencesKey("library_sort")
        val sortDesc = booleanPreferencesKey("library_sort_desc")
        val layout = stringPreferencesKey("library_layout")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val analyzeBg = booleanPreferencesKey("analyze_background")
        val skipHidden = booleanPreferencesKey("skip_hidden_scenes")
        val timeMachine = booleanPreferencesKey("time_machine")
        val atmosphere = stringPreferencesKey("atmosphere_style")
        val darkRoom = booleanPreferencesKey("dark_room")
        val shadow = floatPreferencesKey("shadow_darkness")
        val shadowDim = booleanPreferencesKey("shadow_dim_screen")
        val shadowMinimal = booleanPreferencesKey("shadow_minimal")
        val shadowDnd = stringPreferencesKey("shadow_dnd")
        val shadowHeadphones = booleanPreferencesKey("shadow_headphones_only")
        val audioDelay = intPreferencesKey("audio_delay_ms")
        val dynamics = stringPreferencesKey("dynamics_mode")
        val voiceFocus = booleanPreferencesKey("voice_focus")
        val showSpectrum = booleanPreferencesKey("show_spectrum")
        val eqEnabled = booleanPreferencesKey("eq_enabled")
        val eqLevels = stringPreferencesKey("eq_levels")
        val loudness = intPreferencesKey("loudness_gain_mb")
        val stereoBalance = floatPreferencesKey("stereo_balance")
        val stereoMono = booleanPreferencesKey("stereo_mono")
        val stereoSwap = booleanPreferencesKey("stereo_swap")
    }

    val settings: Flow<AppSettings> = store.data.map { read(it) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val current = read(p)
            val n = transform(current)
            p[K.theme] = n.themeKey
            p[K.controlMode] = n.controlMode.name
            p[K.skip] = n.skipSeconds.coerceIn(1, 120)
            p[K.doubleTap] = n.doubleTapSeekSeconds.coerceIn(1, 120)
            p[K.longPressSpeed] = n.longPressSpeed.coerceIn(0.25f, 4f)
            p[K.defaultSpeed] = n.defaultSpeed.coerceIn(0.1f, 8f)
            p[K.resume] = n.resumePlayback
            p[K.completion] = n.completionThreshold.coerceIn(0.5f, 1f)
            p[K.keepOn] = n.keepScreenOn
            p[K.background] = n.backgroundPlayback
            p[K.autoPip] = n.autoPip
            p[K.autoRotate] = n.autoRotate
            p[K.surface] = n.surfaceKind.name
            p[K.ambient] = n.ambientLight
            p[K.ambientIntensity] = n.ambientIntensity.coerceIn(0f, 1f)
            p[K.gSeek] = n.gestureSeek
            p[K.gBright] = n.gestureBrightness
            p[K.gVol] = n.gestureVolume
            p[K.gZoom] = n.gestureZoom
            p[K.gDouble] = n.gestureDoubleTap
            p[K.gLong] = n.gestureLongPressBoost
            p[K.leftHanded] = n.leftHanded
            p[K.haptics] = n.haptics
            p[K.history] = n.historyEnabled
            p[K.subSize] = n.subtitleStyle.sizeSp.coerceIn(10f, 48f)
            p[K.subColor] = n.subtitleStyle.textColor
            p[K.subBg] = n.subtitleStyle.backgroundOpacity.coerceIn(0f, 1f)
            p[K.subBold] = n.subtitleStyle.bold
            p[K.subOutline] = n.subtitleStyle.outline
            p[K.subPad] = n.subtitleStyle.bottomPaddingFraction.coerceIn(0f, 0.4f)
            p[K.sort] = n.librarySort.name
            p[K.sortDesc] = n.librarySortDescending
            p[K.layout] = n.libraryLayout.name
            p[K.reduceMotion] = n.reduceMotion
            p[K.analyzeBg] = n.analyzeInBackground
            p[K.skipHidden] = n.skipHiddenScenes
            p[K.timeMachine] = n.timeMachine
            p[K.atmosphere] = n.atmosphereStyle.name
            p[K.darkRoom] = n.darkRoom
            p[K.shadow] = n.shadowDarkness.coerceIn(0f, 1f)
            p[K.shadowDim] = n.shadowDimScreen
            p[K.shadowMinimal] = n.shadowMinimal
            p[K.shadowDnd] = n.shadowDnd.name
            p[K.shadowHeadphones] = n.shadowHeadphonesOnly
            p[K.audioDelay] = n.audioDelayMs.coerceIn(-com.parallax.core.audio.AudioDelay.MAX_MS, com.parallax.core.audio.AudioDelay.MAX_MS)
            p[K.dynamics] = n.dynamicsMode.name
            p[K.voiceFocus] = n.voiceFocus
            p[K.showSpectrum] = n.showSpectrum
            p[K.eqEnabled] = n.eqEnabled
            p[K.eqLevels] = n.eqLevels
            p[K.loudness] = n.loudnessGainMb.coerceIn(0, 2000)
            p[K.stereoBalance] = n.stereoBalance.coerceIn(-1f, 1f)
            p[K.stereoMono] = n.stereoMono
            p[K.stereoSwap] = n.stereoSwap
        }
    }

    private fun read(p: Preferences): AppSettings {
        val result = AppSettings()
        return result.copy(
            themeKey = p[K.theme] ?: result.themeKey,
            controlMode = enumOr(p[K.controlMode], result.controlMode),
            skipSeconds = p[K.skip] ?: result.skipSeconds,
            doubleTapSeekSeconds = p[K.doubleTap] ?: result.doubleTapSeekSeconds,
            longPressSpeed = p[K.longPressSpeed] ?: result.longPressSpeed,
            defaultSpeed = p[K.defaultSpeed] ?: result.defaultSpeed,
            resumePlayback = p[K.resume] ?: result.resumePlayback,
            completionThreshold = p[K.completion] ?: result.completionThreshold,
            keepScreenOn = p[K.keepOn] ?: result.keepScreenOn,
            backgroundPlayback = p[K.background] ?: result.backgroundPlayback,
            autoPip = p[K.autoPip] ?: result.autoPip,
            autoRotate = p[K.autoRotate] ?: result.autoRotate,
            surfaceKind = enumOr(p[K.surface], result.surfaceKind),
            ambientLight = p[K.ambient] ?: result.ambientLight,
            ambientIntensity = p[K.ambientIntensity] ?: result.ambientIntensity,
            gestureSeek = p[K.gSeek] ?: result.gestureSeek,
            gestureBrightness = p[K.gBright] ?: result.gestureBrightness,
            gestureVolume = p[K.gVol] ?: result.gestureVolume,
            gestureZoom = p[K.gZoom] ?: result.gestureZoom,
            gestureDoubleTap = p[K.gDouble] ?: result.gestureDoubleTap,
            gestureLongPressBoost = p[K.gLong] ?: result.gestureLongPressBoost,
            leftHanded = p[K.leftHanded] ?: result.leftHanded,
            haptics = p[K.haptics] ?: result.haptics,
            historyEnabled = p[K.history] ?: result.historyEnabled,
            subtitleStyle = SubtitleStyle(
                sizeSp = p[K.subSize] ?: result.subtitleStyle.sizeSp,
                textColor = p[K.subColor] ?: result.subtitleStyle.textColor,
                backgroundOpacity = p[K.subBg] ?: result.subtitleStyle.backgroundOpacity,
                bold = p[K.subBold] ?: result.subtitleStyle.bold,
                outline = p[K.subOutline] ?: result.subtitleStyle.outline,
                bottomPaddingFraction = p[K.subPad] ?: result.subtitleStyle.bottomPaddingFraction,
            ),
            librarySort = enumOr(p[K.sort], result.librarySort),
            librarySortDescending = p[K.sortDesc] ?: result.librarySortDescending,
            libraryLayout = enumOr(p[K.layout], result.libraryLayout),
            reduceMotion = p[K.reduceMotion] ?: result.reduceMotion,
            analyzeInBackground = p[K.analyzeBg] ?: result.analyzeInBackground,
            skipHiddenScenes = p[K.skipHidden] ?: result.skipHiddenScenes,
            timeMachine = p[K.timeMachine] ?: result.timeMachine,
            atmosphereStyle = enumOr(p[K.atmosphere], result.atmosphereStyle),
            darkRoom = p[K.darkRoom] ?: result.darkRoom,
            shadowDarkness = p[K.shadow] ?: result.shadowDarkness,
            shadowDimScreen = p[K.shadowDim] ?: result.shadowDimScreen,
            shadowMinimal = p[K.shadowMinimal] ?: result.shadowMinimal,
            shadowDnd = enumOr(p[K.shadowDnd], result.shadowDnd),
            shadowHeadphonesOnly = p[K.shadowHeadphones] ?: result.shadowHeadphonesOnly,
            audioDelayMs = p[K.audioDelay] ?: result.audioDelayMs,
            dynamicsMode = enumOr(p[K.dynamics], result.dynamicsMode),
            voiceFocus = p[K.voiceFocus] ?: result.voiceFocus,
            showSpectrum = p[K.showSpectrum] ?: result.showSpectrum,
            eqEnabled = p[K.eqEnabled] ?: result.eqEnabled,
            eqLevels = p[K.eqLevels] ?: result.eqLevels,
            loudnessGainMb = p[K.loudness] ?: result.loudnessGainMb,
            stereoBalance = p[K.stereoBalance] ?: result.stereoBalance,
            stereoMono = p[K.stereoMono] ?: result.stereoMono,
            stereoSwap = p[K.stereoSwap] ?: result.stereoSwap,
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: fallback
}
