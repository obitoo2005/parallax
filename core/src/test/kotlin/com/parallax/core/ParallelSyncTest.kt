package com.parallax.core

import com.parallax.core.timeline.ParallelSync
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ParallelSyncTest {
    @Test fun targetFollowsOffsetInsideTheVideo() {
        assertEquals(12_500L, ParallelSync.target(10_000, 2_500, 60_000))
        assertNull(ParallelSync.target(1_000, -2_000, 60_000))
        assertNull(ParallelSync.target(59_000, 2_000, 60_000))
        assertEquals(5_000L, ParallelSync.target(5_000, 0, null))
    }

    @Test fun resyncOnlyPastTolerance() {
        assertFalse(ParallelSync.needsResync(10_000, 10_100, 0, 60_000))
        assertTrue(ParallelSync.needsResync(10_000, 10_300, 0, 60_000))
        assertTrue(ParallelSync.needsResync(10_000, 11_000, 1_500, 60_000))
        // Outside the second video there is nothing to line up with.
        assertFalse(ParallelSync.needsResync(59_500, 0, 1_000, 60_000))
    }

    @Test fun offsetsAndFrames() {
        assertEquals(-1_200L, ParallelSync.offsetFrom(5_000, 3_800))
        assertEquals(40L, ParallelSync.frameMs(25f))
        assertEquals(33L, ParallelSync.frameMs(null))
        assertEquals(16L, ParallelSync.frameMs(59.94f))
    }
}
