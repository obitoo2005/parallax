package com.parallax.player.playback

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** How much Do Not Disturb lets through while the Shadow Room is open. */
enum class ShadowDnd { OFF, PRIORITY, ALARMS }

data class ShadowSession(
    val startedAtMs: Long,
    /** True when this room turned Do Not Disturb on and will turn it off again. */
    val dndApplied: Boolean,
    /** Set when headphones were asked for but none are connected. */
    val noHeadphones: Boolean = false,
    /** Set when playback was paused because the headphones went away. */
    val pausedForSpeaker: Boolean = false,
)

/**
 * Shadow Room: a distraction-free viewing session. It can turn on Do Not Disturb (only after the
 * user grants access in system settings) and put it back as it was, and it can pause playback when
 * the last pair of headphones disconnects. Parallax's own in-player messages are held back by the
 * player screen while a session is open.
 */
@Singleton
class ShadowRoom @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = context.getSharedPreferences("shadow_room", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    private val _session = MutableStateFlow<ShadowSession?>(null)
    val session: StateFlow<ShadowSession?> = _session.asStateFlow()

    private var onHeadphonesGone: (() -> Unit)? = null
    private var deviceCallback: AudioDeviceCallback? = null

    fun dndAccessGranted(): Boolean = notifications.isNotificationPolicyAccessGranted

    /** The system screen where the user can let Parallax change Do Not Disturb. */
    fun dndAccessIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun headphonesConnected(): Boolean = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }

    fun enter(dnd: ShadowDnd, headphonesOnly: Boolean, pause: () -> Unit) {
        if (_session.value != null) return
        restoreIfLeftOn()
        val applied = dnd != ShadowDnd.OFF && applyDnd(dnd)
        val noHeadphones = headphonesOnly && !headphonesConnected()
        _session.value = ShadowSession(System.currentTimeMillis(), applied, noHeadphones = noHeadphones)
        if (headphonesOnly) watchHeadphones(pause)
    }

    fun leave() {
        val s = _session.value ?: return
        stopWatchingHeadphones()
        if (s.dndApplied) restoreDnd()
        _session.value = null
    }

    fun clearNotice() = _session.update { it?.copy(noHeadphones = false, pausedForSpeaker = false) }

    /**
     * Puts Do Not Disturb back if an earlier session turned it on and the app was closed before it
     * could. Leaves it alone if the user has changed it since.
     */
    fun restoreIfLeftOn() {
        if (_session.value == null && prefs.contains(KEY_OURS)) restoreDnd()
    }

    private fun applyDnd(dnd: ShadowDnd): Boolean {
        if (!dndAccessGranted()) return false
        val current = notifications.currentInterruptionFilter
        // If Do Not Disturb is already on, the user set it; don't touch it.
        if (current != NotificationManager.INTERRUPTION_FILTER_ALL) return false
        val ours = if (dnd == ShadowDnd.ALARMS) NotificationManager.INTERRUPTION_FILTER_ALARMS else NotificationManager.INTERRUPTION_FILTER_PRIORITY
        return runCatching {
            notifications.setInterruptionFilter(ours)
            prefs.edit().putInt(KEY_PREVIOUS, current).putInt(KEY_OURS, ours).apply()
            true
        }.getOrDefault(false)
    }

    private fun restoreDnd() {
        val ours = prefs.getInt(KEY_OURS, -1)
        val previous = prefs.getInt(KEY_PREVIOUS, NotificationManager.INTERRUPTION_FILTER_ALL)
        prefs.edit().remove(KEY_OURS).remove(KEY_PREVIOUS).apply()
        if (ours < 0 || !dndAccessGranted()) return
        if (notifications.currentInterruptionFilter == ours) {
            runCatching { notifications.setInterruptionFilter(previous) }
        }
    }

    private fun watchHeadphones(pause: () -> Unit) {
        onHeadphonesGone = pause
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                if (removedDevices.any { it.type in HEADPHONE_TYPES } && !headphonesConnected()) {
                    onHeadphonesGone?.invoke()
                    _session.update { it?.copy(pausedForSpeaker = true) }
                }
            }
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (addedDevices.any { it.type in HEADPHONE_TYPES }) _session.update { it?.copy(noHeadphones = false) }
            }
        }
        deviceCallback = cb
        audio.registerAudioDeviceCallback(cb, main)
    }

    private fun stopWatchingHeadphones() {
        deviceCallback?.let { audio.unregisterAudioDeviceCallback(it) }
        deviceCallback = null
        onHeadphonesGone = null
    }

    private companion object {
        const val KEY_PREVIOUS = "previous_filter"
        const val KEY_OURS = "our_filter"

        val HEADPHONE_TYPES: Set<Int> = buildSet {
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) add(AudioDeviceInfo.TYPE_USB_HEADSET)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        }
    }
}
