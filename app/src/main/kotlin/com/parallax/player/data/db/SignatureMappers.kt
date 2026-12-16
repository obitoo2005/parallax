package com.parallax.player.data.db

import com.parallax.core.model.Orientation
import com.parallax.core.queue.DnaMatch
import com.parallax.core.queue.DnaRule

object DnaMatchType {
    const val FOLDER = "folder"
    const val ORIENTATION = "orientation"
    const val LONGER_THAN = "longer_than"
    const val SHORTER_THAN = "shorter_than"
    const val NAME_CONTAINS = "name_contains"
}

/** Null when the stored rule can't be read, so a damaged row never changes playback. */
fun DnaRuleEntity.toRule(): DnaRule? {
    val match = when (matchType) {
        DnaMatchType.FOLDER -> DnaMatch.Folder(matchValue)
        DnaMatchType.ORIENTATION -> runCatching { DnaMatch.OrientationIs(Orientation.valueOf(matchValue)) }.getOrNull()
        DnaMatchType.LONGER_THAN -> matchValue.toLongOrNull()?.let { DnaMatch.LongerThan(it) }
        DnaMatchType.SHORTER_THAN -> matchValue.toLongOrNull()?.let { DnaMatch.ShorterThan(it) }
        DnaMatchType.NAME_CONTAINS -> matchValue.takeIf { it.isNotBlank() }?.let { DnaMatch.NameContains(it) }
        else -> null
    } ?: return null
    return DnaRule(id, match, enabled, speed, subtitlesOn, skipSilence, portraitLock)
}
