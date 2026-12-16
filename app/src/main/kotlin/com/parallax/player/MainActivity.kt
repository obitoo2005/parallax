package com.parallax.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.IntentCompat
import com.parallax.player.ui.AppViewModel
import com.parallax.player.ui.ParallaxRoot
import dagger.hilt.android.AndroidEntryPoint

/** Lets Compose tell the activity whether the player is on screen, and learn about PiP. */
class ActivityBridge {
    var playerVisible by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var autoPip by mutableStateOf(true)
    var aspectRatio by mutableStateOf(16f / 9f)
    var inPictureInPicture by mutableStateOf(false)
    var onBridgeChanged: () -> Unit = {}
}

val LocalActivityBridge = staticCompositionLocalOf { ActivityBridge() }

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()
    private val bridge = ActivityBridge()

    @javax.inject.Inject lateinit var vault: com.parallax.player.vault.Vault

    override fun onStart() {
        super.onStart()
        vault.onAppForeground()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vault.onAppBackground()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        bridge.onBridgeChanged = ::updatePictureInPictureParams
        setContent { ParallaxRoot(appViewModel, bridge) }
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let(appViewModel::handleExternal)
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.let(appViewModel::handleExternal)
            ACTION_OPEN_PLAYER -> appViewModel.requestOpenPlayer()
            ACTION_RESUME_LAST -> appViewModel.resumeLast()
            ACTION_SURPRISE -> appViewModel.surpriseMe()
        }
    }

    // region Picture-in-picture

    private fun pipAllowed() = bridge.playerVisible && bridge.playing && bridge.autoPip &&
        packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun pipParams(): PictureInPictureParams {
        // Android rejects ratios outside 1:2.39..2.39:1, so clamp.
        val ratio = bridge.aspectRatio.coerceIn(1f / 2.39f, 2.39f)
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(pipAllowed())
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updatePictureInPictureParams() {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ enters automatically through setAutoEnterEnabled.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && pipAllowed()) {
            runCatching { enterPictureInPictureMode(pipParams()) }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        bridge.inPictureInPicture = isInPictureInPictureMode
    }

    // endregion

    companion object {
        const val ACTION_OPEN_PLAYER = "com.parallax.player.action.OPEN_PLAYER"
        const val ACTION_RESUME_LAST = "com.parallax.player.action.RESUME_LAST"
        const val ACTION_SURPRISE = "com.parallax.player.action.SURPRISE"
    }
}
