package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "text2vid_settings")

class ThemePreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("is_dark_mode")

    fun observeIsDarkMode(defaultDark: Boolean): Flow<Boolean> =
        context.themeDataStore.data.map { prefs ->
            prefs[darkModeKey] ?: defaultDark
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.themeDataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }
}
