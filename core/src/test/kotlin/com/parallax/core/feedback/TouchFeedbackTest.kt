package com.parallax.core.feedback

import com.parallax.core.feedback.TouchFeedback.Cue
import kotlin.test.Test
import kotlin.test.assertEquals

class TouchFeedbackTest {
    private var enabled = true
    private var time = 0L
    private val pulses = mutableListOf<Cue>()
    private val feedback = TouchFeedback({ enabled }, { time }) { pulses += it }

    @Test fun livePreferenceMutesCustomAndStandardActionsWithoutQueuingPulses() {
        enabled = false
        feedback.hold()
        feedback.platform { error("disabled") }
        feedback.tick()
        enabled = true
        feedback.select()
        enabled = false
        time += 1_000
        feedback.reject()
        feedback.platform { error("disabled") }
        assertEquals(listOf(Cue.SELECT), pulses)
    }

    @Test fun duplicateCallbacksAcrossControlsShareOneGate() {
        feedback.hold()
        time += 12
        feedback.platform { error("duplicate long press") }
        time += 36
        feedback.platform { pulses += Cue.SELECT }
        feedback.select()
        assertEquals(listOf(Cue.HOLD, Cue.SELECT), pulses)
    }

    @Test fun continuousDragCannotBuzzAtFrameRateOrBlockTheNextAction() {
        feedback.hold()
        for (ms in 1L..1_000L) {
            time = ms
            feedback.tick()
        }
        time += 50
        feedback.confirm()
        assertEquals(listOf(Cue.HOLD) + List(8) { Cue.TICK } + Cue.CONFIRM, pulses)
    }

    @Test fun distinctControlEffectsAreNotCollapsedIntoOneKindOfBuzz() {
        feedback.toggle(true)
        time += 100
        feedback.toggle(false)
        time += 100
        feedback.reject()
        assertEquals(listOf(Cue.ON, Cue.OFF, Cue.REJECT), pulses)
    }
}
