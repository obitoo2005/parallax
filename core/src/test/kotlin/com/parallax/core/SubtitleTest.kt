package com.parallax.core

import com.parallax.core.subtitle.SubtitleFormat
import com.parallax.core.subtitle.SubtitleParser
import com.parallax.core.subtitle.SubtitleTools
import kotlin.test.Test
import kotlin.test.assertEquals

class SubtitleTest {
    private val srt = "﻿1\r\n00:00:01,000 --> 00:00:02,500\r\nHello <i>there</i>\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nSecond line\r\nwraps\r\n\r\n"

    @Test fun parsesSrt() {
        val cues = SubtitleParser.parse(srt, SubtitleParser.detect("movie.srt", srt))
        assertEquals(2, cues.size)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(2500L, cues[0].endMs)
        assertEquals("Hello there", cues[0].plainText)
        assertEquals("Second line\nwraps", cues[1].text)
    }

    @Test fun parsesVtt() {
        val vtt = "WEBVTT\n\nNOTE comment\n\nintro\n00:01.000 --> 00:02.000 align:start\nHi\n\n01:00:00.500 --> 01:00:01.000\nLate"
        val cues = SubtitleParser.parse(vtt, SubtitleFormat.WEBVTT)
        assertEquals(2, cues.size)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(3_600_500L, cues[1].startMs)
    }

    @Test fun parsesAss() {
        val ass = """
            [Script Info]
            Title: x

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,,{\b1}Bold, with comma\NNext
        """.trimIndent()
        val cues = SubtitleParser.parse(ass, SubtitleParser.detect("a.ass", ass))
        assertEquals(1, cues.size)
        assertEquals(1500L, cues[0].startMs)
        assertEquals("Bold, with comma\nNext", cues[0].text)
    }

    @Test fun activeAndNavigation() {
        val cues = SubtitleParser.parseSrt(srt)
        assertEquals(0, SubtitleTools.activeIndex(cues, 1500))
        assertEquals(null, SubtitleTools.activeIndex(cues, 2800))
        assertEquals(1, SubtitleTools.nextIndex(cues, 1500))
        assertEquals(0, SubtitleTools.previousIndex(cues, 3500))
    }

    @Test fun shiftAndRetimeAndExport() {
        val cues = SubtitleParser.parseSrt(srt)
        assertEquals(0L, SubtitleTools.shift(cues, -5000)[0].startMs)
        val stretched = SubtitleTools.retime(cues, 1000, 1000, 3000, 4000)
        assertEquals(4000L, stretched[1].startMs)
        val round = SubtitleParser.parseSrt(SubtitleTools.toSrt(cues))
        assertEquals(cues.map { it.startMs to it.text }, round.map { it.startMs to it.text })
    }
}
