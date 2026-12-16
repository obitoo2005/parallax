package com.parallax.core.visual

/**
 * A small, stable text form for [VisualAdjustments] and named presets. Only values that differ
 * from neutral are written, and unknown keys are ignored, so older and newer builds can read
 * each other's data.
 */
object VisualCodec {
    fun encode(a: VisualAdjustments): String {
        val d = VisualAdjustments()
        val parts = ArrayList<String>()
        fun f(key: String, v: Float, neutral: Float) { if (v != neutral) parts += "$key=$v" }
        f("br", a.brightness, d.brightness)
        f("ct", a.contrast, d.contrast)
        f("sa", a.saturation, d.saturation)
        f("hu", a.hue, d.hue)
        f("ex", a.exposure, d.exposure)
        f("ga", a.gamma, d.gamma)
        f("te", a.temperature, d.temperature)
        f("ti", a.tint, d.tint)
        f("bl", a.blueLight, d.blueLight)
        if (a.mode != d.mode) parts += "mo=${a.mode.name}"
        if (a.assist != d.assist) parts += "as=${a.assist.name}"
        if (a.night) parts += "ni=1"
        if (a.flipHorizontal) parts += "fh=1"
        if (a.flipVertical) parts += "fv=1"
        return parts.joinToString(";")
    }

    fun decode(text: String): VisualAdjustments {
        var a = VisualAdjustments()
        for (part in text.split(';')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val key = part.substring(0, eq).trim()
            val value = part.substring(eq + 1).trim()
            val num = value.toFloatOrNull()?.takeIf { it.isFinite() }
            a = when (key) {
                "br" -> num?.let { a.copy(brightness = it.coerceIn(-1f, 1f)) } ?: a
                "ct" -> num?.let { a.copy(contrast = it.coerceIn(-1f, 1f)) } ?: a
                "sa" -> num?.let { a.copy(saturation = it.coerceIn(-1f, 1f)) } ?: a
                "hu" -> num?.let { a.copy(hue = it.coerceIn(-180f, 180f)) } ?: a
                "ex" -> num?.let { a.copy(exposure = it.coerceIn(-2f, 2f)) } ?: a
                "ga" -> num?.let { a.copy(gamma = it.coerceIn(0.5f, 2f)) } ?: a
                "te" -> num?.let { a.copy(temperature = it.coerceIn(-1f, 1f)) } ?: a
                "ti" -> num?.let { a.copy(tint = it.coerceIn(-1f, 1f)) } ?: a
                "bl" -> num?.let { a.copy(blueLight = it.coerceIn(0f, 1f)) } ?: a
                "mo" -> ColorMode.entries.firstOrNull { it.name == value }?.let { a.copy(mode = it) } ?: a
                "as" -> ColorAssist.entries.firstOrNull { it.name == value }?.let { a.copy(assist = it) } ?: a
                "ni" -> a.copy(night = value == "1")
                "fh" -> a.copy(flipHorizontal = value == "1")
                "fv" -> a.copy(flipVertical = value == "1")
                else -> a
            }
        }
        return a
    }

    /** A named, saved set of adjustments. */
    data class Preset(val name: String, val adjustments: VisualAdjustments)

    /** One preset per line: the name, a tab, then the encoded adjustments. */
    fun encodePresets(presets: List<Preset>): String =
        presets.joinToString("\n") { p -> cleanName(p.name) + "\t" + encode(p.adjustments) }

    fun decodePresets(text: String): List<Preset> =
        text.lineSequence().mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val name = line.substring(0, tab).trim().ifEmpty { return@mapNotNull null }
            Preset(name, decode(line.substring(tab + 1)))
        }.toList()

    fun cleanName(name: String): String = name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim().take(40)
}
