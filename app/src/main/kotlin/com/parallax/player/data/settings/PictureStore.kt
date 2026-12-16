package com.parallax.player.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.parallax.core.visual.VisualAdjustments
import com.parallax.core.visual.VisualCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saved picture adjustments: named presets, the adjustments remembered for single videos, and
 * the adjustments used for everything else. Only these settings are stored; the media files are
 * never touched.
 */
@Singleton
class PictureStore @Inject constructor(@ApplicationContext context: Context) {
    private val store: DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("picture") }

    private val presetsKey = stringPreferencesKey("presets")
    private val defaultKey = stringPreferencesKey("default")
    private fun videoKey(id: Long) = stringPreferencesKey("v_$id")

    val presets: Flow<List<VisualCodec.Preset>> =
        store.data.map { p -> p[presetsKey]?.let(VisualCodec::decodePresets).orEmpty() }

    suspend fun default(): VisualAdjustments =
        store.data.first()[defaultKey]?.let(VisualCodec::decode) ?: VisualAdjustments()

    suspend fun setDefault(a: VisualAdjustments) {
        store.edit { p -> if (a.isNeutral) p.remove(defaultKey) else p[defaultKey] = VisualCodec.encode(a) }
    }

    /** The adjustments remembered for one video, or null when it has none. */
    suspend fun forVideo(id: Long): VisualAdjustments? =
        store.data.first()[videoKey(id)]?.let(VisualCodec::decode)

    suspend fun rememberForVideo(id: Long, a: VisualAdjustments?) {
        store.edit { p -> if (a == null) p.remove(videoKey(id)) else p[videoKey(id)] = VisualCodec.encode(a) }
    }

    suspend fun savePreset(name: String, a: VisualAdjustments) {
        val clean = VisualCodec.cleanName(name).ifEmpty { return }
        store.edit { p ->
            val list = p[presetsKey]?.let(VisualCodec::decodePresets).orEmpty().filterNot { it.name == clean }
            p[presetsKey] = VisualCodec.encodePresets((list + VisualCodec.Preset(clean, a)).takeLast(MAX_PRESETS))
        }
    }

    suspend fun deletePreset(name: String) {
        store.edit { p ->
            val list = p[presetsKey]?.let(VisualCodec::decodePresets).orEmpty().filterNot { it.name == name }
            if (list.isEmpty()) p.remove(presetsKey) else p[presetsKey] = VisualCodec.encodePresets(list)
        }
    }

    private companion object { const val MAX_PRESETS = 30 }
}
