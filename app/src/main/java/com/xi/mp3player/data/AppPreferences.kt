package com.xi.mp3player.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AppPreferences(context: Context) {
    private val dataStore = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("mp3player_prefs") }
    )

    private val rootFoldersKey = stringSetPreferencesKey("root_folders")

    val rootFoldersFlow: Flow<List<String>> = dataStore.data.map { prefs ->
        prefs[rootFoldersKey]?.toList().orEmpty()
    }

    suspend fun addRootFolder(uri: String) {
        dataStore.edit { prefs ->
            val existing = prefs[rootFoldersKey]?.toMutableSet() ?: mutableSetOf()
            existing += uri
            prefs[rootFoldersKey] = existing
        }
    }
}
