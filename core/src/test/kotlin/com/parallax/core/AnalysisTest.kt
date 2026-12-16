package com.parallax.core

import com.parallax.core.analysis.Analysis
import com.parallax.core.analysis.AnalysisCodec
import com.parallax.core.analysis.ColorName
import com.parallax.core.analysis.ColorNames
import com.parallax.core.analysis.EchoMoments
import com.parallax.core.analysis.FrameSample
import com.parallax.core.analysis.GenomeBuilder
import com.parallax.core.analysis.HashedFrame
import com.parallax.core.analysis.Teleport
import com.parallax.core.analysis.TeleportParser
import com.parallax.core.analysis.TeleportQuery
import com.parallax.core.analysis.VideoAnalysis
import com.parallax.core.subtitle.SubtitleCue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AnalysisTest {

    private fun frame(t: Long, r: Float, g: Float, b: Float, pattern: (Int) -> Int) =
        FrameSample(t, r, g, b, ByteArray(64) { pattern(it).coerceIn(0, 255).toByte() })

    /** 30 s: 0-10 s dark gradient, 10-20 s blue checker, 20-30 s the gradient again. 1 sample per second. */
    private fun sample(): VideoAnalysis {
        val frames = (0 until 30).map { s ->
            val t = s * 1000L
            when {
                s < 10 -> frame(t, 0.3f, 0.3f, 0.3f) { it * 3 + s }
                s < 20 -> frame(t, 0.1f, 0.2f, 0.8f) { if ((it / 8 + it % 8) % 2 == 0) 230 else 20 }
                else -> frame(t, 0.3f, 0.3f, 0.3f) { it * 3 + s }
            }
        }
        // 250 ms windows: loud first 10 s, silent 10-20 s, medium after, one peak at 25 s.
        val audio = FloatArray(120) { i ->
            val t = i * 250
            when {
                t == 25_000 -> -3f
                t < 10_000 -> -12f
                t < 20_000 -> -80f
                else -> -24f
            }
        }
        return VideoAnalysis(30_000, frames, 250, audio)
    }

    @Test fun scenesFindTheTwoCuts() {
        val scenes = Analysis.scenes(sample())
        assertEquals(listOf(0L, 10_000L, 20_000L), scenes.map { it.startMs })
        assertEquals(30_000L, scenes.last().endMs)
    }

    @Test fun silenceAndLoudness() {
        val a = sample()
        val silence = Analysis.silences(a)
        assertEquals(1, silence.size)
        assertEquals(10_000L, silence[0].startMs)
        assertEquals(20_000L, silence[0].endMs)
        assertEquals(25_000L, Analysis.loudest(a, 1).single().first)
    }

    @Test fun colorSpansAndNames() {
        assertEquals(ColorName.BLUE, ColorNames.classify(0.1f, 0.2f, 0.8f))
        assertEquals(ColorName.DARK, ColorNames.classify(0.02f, 0.02f, 0.03f))
        assertEquals(ColorName.RED, ColorNames.classify(0.9f, 0.1f, 0.1f))
        val blue = Analysis.colorSpans(sample(), ColorName.BLUE)
        assertEquals(10_000L, blue.single().startMs)
        assertEquals(20_000L, blue.single().endMs)
    }

    @Test fun codecRoundTrip() {
        val a = sample()
        val back = assertNotNull(AnalysisCodec.decode(AnalysisCodec.encode(a)))
        assertEquals(a.frames.size, back.frames.size)
        assertEquals(a.frames[12].hash, back.frames[12].hash)
        assertEquals(-80f, back.audioDb!![50])
        assertEquals(Analysis.scenes(a).map { it.startMs }, Analysis.scenes(back).map { it.startMs })
        val noAudio = VideoAnalysis(5_000, a.frames.take(5), 250, null)
        assertEquals(null, AnalysisCodec.decode(AnalysisCodec.encode(noAudio))!!.audioDb)
    }

    @Test fun genomeAndSimilarity() {
        val g = assertNotNull(GenomeBuilder.build(sample()))
        assertEquals(48, g.cells.size)
        assertTrue(g.cells.any { it.sceneStart })
        assertEquals(1f, GenomeBuilder.similarity(g.descriptor, g.descriptor), 1e-4f)
        val other = VideoAnalysis(30_000, (0 until 30).map { frame(it * 1000L, 0.9f, 0.1f, 0.1f) { 128 } }, 250, null)
        val g2 = assertNotNull(GenomeBuilder.build(other))
        assertTrue(GenomeBuilder.similarity(g.descriptor, g2.descriptor) < 0.5f)
        val decoded = GenomeBuilder.decodeDescriptor(GenomeBuilder.encodeDescriptor(g.descriptor))!!
        assertEquals(g.descriptor[19], decoded[19], 1e-3f)
    }

    @Test fun echoFindsTheSameFrameInAnotherVideo() {
        val checker = sample().frames[12]
        val a = listOf(HashedFrame(1, 12_000, checker.hash, 0.4f))
        val b = listOf(HashedFrame(2, 3_000, checker.hash xor 0b11, 0.4f), HashedFrame(2, 9_000, checker.hash.inv(), 0.4f))
        val m = EchoMoments.find(a, b).single()
        assertEquals(3_000L, m.otherTimeMs)
        assertEquals(1f - 2f / 64f, m.similarity, 1e-4f)
    }

    @Test fun teleportParsesAndSearches() {
        assertEquals(TeleportQuery.Silence, TeleportParser.parse("find sections with no dialogue"))
        assertEquals(TeleportQuery.Color(ColorName.BLUE), TeleportParser.parse("where the screen turns blue"))
        assertEquals(TeleportQuery.Loud, TeleportParser.parse("loudest moments"))
        assertEquals(TeleportQuery.Words("alex"), TeleportParser.parse("the moment someone mentions alex"))
        assertEquals(TeleportQuery.Words("Hello there"), TeleportParser.parse("\"Hello there\""))
        assertTrue(TeleportParser.parse("videos containing a bicycle") is TeleportQuery.Unsupported)
        val a = sample()
        assertEquals(10_000L, Teleport.search(1, a, null, TeleportQuery.Color(ColorName.BLUE)).single().startMs)
        val cues = listOf(SubtitleCue(1, 4_000, 6_000, "Hi Alex, ready?"), SubtitleCue(2, 7_000, 8_000, "Sure"))
        assertEquals(4_000L, Teleport.search(1, null, cues, TeleportQuery.Words("alex")).single().startMs)
        assertTrue(Teleport.search(1, null, null, TeleportQuery.Silence).isEmpty())
    }
}
