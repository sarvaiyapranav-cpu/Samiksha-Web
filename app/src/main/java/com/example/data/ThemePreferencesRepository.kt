package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.samikshaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "samiksha_preferences"
)

class ThemePreferencesRepository(private val context: Context) {

    private val darkModeKey = booleanPreferencesKey("warm_dark_mode")

    val isWarmDarkMode: Flow<Boolean> = context.samikshaPrefsDataStore.data.map { prefs ->
        prefs[darkModeKey] ?: false
    }

    suspend fun setWarmDarkMode(enabled: Boolean) {
        context.samikshaPrefsDataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }
}
