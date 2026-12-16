package com.parallax.core

import com.parallax.core.command.Command
import com.parallax.core.command.CommandParser
import com.parallax.core.command.ControlModeName
import com.parallax.core.command.Destination
import com.parallax.core.command.StudioToolName
import com.parallax.core.model.WatchState
import com.parallax.core.query.SortField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CommandParserTest {
    private val parser = CommandParser(mapOf("cinema red" to "cinema_red", "frost" to "frost"))
    private val now = 1_800_000_000_000L
    private val today = now - 3_600_000

    private fun p(s: String) = parser.parse(s, now, today)

    @Test fun playNewest() {
        val c = assertIs<Command.PlayFirst>(p("Play my newest video"))
        assertEquals(SortField.DATE_ADDED, c.sort.field)
        assertTrue(c.sort.descending)
    }

    @Test fun unwatchedLongerThanTenMinutes() {
        val c = assertIs<Command.ShowLibrary>(p("Show unwatched videos longer than ten minutes"))
        assertEquals(setOf(WatchState.UNWATCHED), c.filter.watchStates)
        assertEquals(600_000L, c.filter.durationMs.min)
        assertEquals(null, c.filter.durationMs.max)
    }

    @Test fun nameSearch() {
        val c = assertIs<Command.ShowLibrary>(p("Find sunset videos"))
        assertEquals("sunset", c.filter.text)
    }

    @Test fun largest() {
        val c = assertIs<Command.PlayFirst>(p("Open the largest video"))
        assertEquals(SortField.SIZE, c.sort.field)
    }

    @Test fun resumeYesterday() {
        val c = assertIs<Command.Resume>(p("Resume what I watched yesterday"))
        assertEquals(today - 86_400_000L, c.watchedSinceMs)
        assertEquals(today, c.watchedBeforeMs)
    }

    @Test fun cinemaMode() {
        assertEquals(Command.SetControlMode(ControlModeName.CINEMA), p("Enable cinema mode"))
    }

    @Test fun extractAudio() {
        assertEquals(Command.OpenStudioTool(StudioToolName.EXTRACT_AUDIO), p("Extract audio from this video"))
    }

    @Test fun navigation() {
        assertEquals(Command.Navigate(Destination.MOMENTS), p("go to moments"))
        assertEquals(Command.Navigate(Destination.SPACE), p("settings"))
    }

    @Test fun theme() {
        assertEquals(Command.SetTheme("cinema_red"), p("use cinema red theme"))
        assertIs<Command.Unknown>(p("use banana theme"))
    }

    @Test fun sizeIsNotDuration() {
        val c = assertIs<Command.ShowLibrary>(p("show videos over 500 mb"))
        assertEquals(500L * 1024 * 1024, c.filter.sizeBytes.min)
        assertEquals(null, c.filter.durationMs.min)
    }

    @Test fun durationBetween() {
        val c = assertIs<Command.ShowLibrary>(p("show videos between 2 and 5 minutes"))
        assertEquals(120_000L, c.filter.durationMs.min)
        assertEquals(300_000L, c.filter.durationMs.max)
    }

    @Test fun surprise() {
        assertEquals(Command.SurpriseMe, p("surprise me"))
    }

    @Test fun gibberishIsUnknown() {
        assertIs<Command.Unknown>(p("   "))
    }
}
