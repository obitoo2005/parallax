package com.parallax.core.feedback

/**
 * A single gate per window so a gesture and its resulting control change don't buzz twice.
 * Call from user events on the UI thread, never from state collection or playback updates.
 */
class TouchFeedback(
    private val enabled: () -> Boolean,
    private val nowMs: () -> Long,
    private val perform: (Cue) -> Unit,
) {
    enum class Cue { SELECT, ON, OFF, HOLD, TICK, CONFIRM, REJECT }

    private var lastPulse: Long? = null

    fun select() = pulse(Cue.SELECT)
    fun toggle(enabled: Boolean) = pulse(if (enabled) Cue.ON else Cue.OFF)
    fun hold() = pulse(Cue.HOLD)
    fun tick() = pulse(Cue.TICK)
    fun confirm() = pulse(Cue.CONFIRM)
    fun reject() = pulse(Cue.REJECT)

    /** Keep standard framework effects (e.g. long-press on a list row) behind the same switch. */
    fun platform(effect: () -> Unit) {
        if (accept(DISCRETE_MS)) effect()
    }

    private fun pulse(cue: Cue) {
        if (accept(if (cue == Cue.TICK) SCRUB_MS else DISCRETE_MS)) perform(cue)
    }

    private fun accept(interval: Long): Boolean {
        if (!enabled()) return false
        val now = nowMs()
        val previous = lastPulse
        if (previous != null && now - previous < interval) return false
        lastPulse = now
        return true
    }

    private companion object {
        const val DISCRETE_MS = 48L
        // At most eight soft detents per second, even on high-refresh displays.
        const val SCRUB_MS = 125L
    }
}
