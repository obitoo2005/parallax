package com.parallax.player.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.parallax.core.library.SmartPlaylist
import com.parallax.core.library.SmartPlaylists
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Smart playlists are saved as their rules only; which videos match is worked out when shown. */
@Singleton
class SmartPlaylistStore @Inject constructor(@ApplicationContext context: Context) {
    private val store: DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("smart_playlists") }
    private val key = stringPreferencesKey("playlists")

    val playlists: Flow<List<SmartPlaylist>> = store.data.map { SmartPlaylists.decode(it[key].orEmpty()) }

    /** Adds [p], or replaces the one with the same id. */
    suspend fun save(p: SmartPlaylist) {
        store.edit { prefs ->
            val list = SmartPlaylists.decode(prefs[key].orEmpty())
            val i = list.indexOfFirst { it.id == p.id }
            prefs[key] = SmartPlaylists.encode(if (i >= 0) list.toMutableList().also { it[i] = p } else list + p)
        }
    }

    suspend fun delete(id: String) {
        store.edit { prefs -> prefs[key] = SmartPlaylists.encode(SmartPlaylists.decode(prefs[key].orEmpty()).filterNot { it.id == id }) }
    }
}
