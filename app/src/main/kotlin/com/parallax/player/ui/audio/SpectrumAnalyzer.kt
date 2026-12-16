package com.parallax.player.ui.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.parallax.core.audio.LevelMeter
import com.parallax.core.audio.Spectrum
import com.parallax.player.R
import com.parallax.player.playback.AudioTapProcessor
import com.parallax.player.ui.theme.LocalPalette
import kotlin.math.max

private const val FFT_SIZE = 2048
private const val METER_SAMPLES = 1024
private const val SPECTRUM_FLOOR = -72f
private const val FALL_DB_PER_SECOND = 48f

/**
 * Live spectrum (log-spaced bands from 30 Hz to 16 kHz, loudest bin per band) and, unless
 * [compact], left and right level meters with peak hold. Frequencies run left to right in every
 * language, like a measuring scale.
 */
@Composable
fun SpectrumAnalyzer(
    tap: AudioTapProcessor,
    modifier: Modifier = Modifier,
    bands: Int = 32,
    height: Dp = 96.dp,
    compact: Boolean = false,
    color: Color = LocalPalette.current.accent,
) {
    val p = LocalPalette.current
    DisposableEffect(tap) {
        tap.watch()
        onDispose { tap.unwatch() }
    }
    val spectrum = remember { Spectrum(FFT_SIZE) }
    val edges = remember(bands) { Spectrum.bandEdges(bands) }
    val shown = remember(bands) { FloatArray(bands) { Spectrum.FLOOR_DB } }
    val raw = remember(bands) { FloatArray(bands) }
    val l = remember { FloatArray(FFT_SIZE) }
    val r = remember { FloatArray(FFT_SIZE) }
    val mono = remember { FloatArray(FFT_SIZE) }
    val tail = remember { FloatArray(METER_SAMPLES) }
    val left = remember { LevelMeter() }
    val right = remember { LevelMeter() }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tap, bands) {
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (last != 0L && now - last < 30_000_000L) continue
            val dt = if (last == 0L) 33 else ((now - last) / 1_000_000L).toInt().coerceIn(1, 500)
            last = now
            val rate = tap.sampleRate
            val fresh = rate > 0 && tap.snapshot(l, r, FFT_SIZE)
            val fall = FALL_DB_PER_SECOND * dt / 1000f
            if (fresh) {
                for (i in 0 until FFT_SIZE) mono[i] = (l[i] + r[i]) * 0.5f
                spectrum.analyze(mono)
                Spectrum.bands(spectrum.magnitudes, rate, edges, raw)
                for (i in 0 until bands) shown[i] = if (raw[i] > shown[i]) raw[i] else max(raw[i], shown[i] - fall)
                System.arraycopy(l, FFT_SIZE - METER_SAMPLES, tail, 0, METER_SAMPLES)
                left.update(tail, METER_SAMPLES, dt)
                System.arraycopy(r, FFT_SIZE - METER_SAMPLES, tail, 0, METER_SAMPLES)
                right.update(tail, METER_SAMPLES, dt)
            } else {
                for (i in 0 until bands) shown[i] = max(Spectrum.FLOOR_DB, shown[i] - fall)
                left.update(tail, 0, dt)
                right.update(tail, 0, dt)
            }
            tick++
        }
    }

    val description = stringResource(R.string.cd_spectrum)
    Column(modifier.semantics { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            if (tick < 0) return@Canvas
            val gap = 2.dp.toPx()
            val w = (size.width - gap * (bands - 1)) / bands
            for (i in 0 until bands) {
                val level = ((shown[i] - SPECTRUM_FLOOR) / -SPECTRUM_FLOOR).coerceIn(0f, 1f)
                val h = max(1.dp.toPx(), size.height * level)
                drawRoundRect(
                    color.copy(alpha = 0.35f + 0.65f * level),
                    topLeft = Offset(i * (w + gap), size.height - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(w / 4, w / 4),
                )
            }
        }
        if (!compact) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.spectrum_low), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                    Text(
                        stringResource(R.string.spectrum_mid), style = MaterialTheme.typography.labelSmall, color = p.textSecondary,
                        modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Text(stringResource(R.string.spectrum_high), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                }
                Meter(stringResource(R.string.spectrum_left), left, tick, color)
                Meter(stringResource(R.string.spectrum_right), right, tick, color)
            }
        }
    }
}

@Composable
private fun Meter(label: String, meter: LevelMeter, tick: Int, color: Color) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = p.textSecondary, modifier = Modifier.width(14.dp))
        Canvas(Modifier.weight(1f).height(8.dp)) {
            if (tick < 0) return@Canvas
            val radius = CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(p.hairline, size = size, cornerRadius = radius)
            val rms = LevelMeter.position(meter.rmsDb) * size.width
            val peak = LevelMeter.position(meter.peakDb) * size.width
            drawRoundRect(color.copy(alpha = 0.45f), size = Size(peak, size.height), cornerRadius = radius)
            drawRoundRect(color, size = Size(rms, size.height), cornerRadius = radius)
            val hold = LevelMeter.position(meter.holdDb) * size.width
            val warn = meter.holdDb > -1f
            drawRect(if (warn) p.danger else p.textPrimary, topLeft = Offset((hold - 1.dp.toPx()).coerceAtLeast(0f), 0f), size = Size(2.dp.toPx(), size.height))
        }
        Text(
            if (meter.peakDb <= Spectrum.FLOOR_DB) stringResource(R.string.spectrum_silent)
            else stringResource(R.string.spectrum_db, meter.peakDb),
            style = MaterialTheme.typography.labelSmall, color = p.textSecondary, modifier = Modifier.width(56.dp),
        )
    }
}
