package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_detector_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultPreset: DesignPreset = DesignPreset.AUTO,
    val defaultStrictness: AuditStrictness = AuditStrictness.COMPREHENSIVE
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_PRESET = stringPreferencesKey("default_preset")
        val DEFAULT_STRICTNESS = stringPreferencesKey("default_strictness")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.DARK
        val preset = DesignPreset.fromRaw(prefs[Keys.DEFAULT_PRESET])
        val strictness = AuditStrictness.fromRaw(prefs[Keys.DEFAULT_STRICTNESS])
        UserPreferences(
            themeMode = theme,
            defaultPreset = preset,
            defaultStrictness = strictness
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultPreset(preset: DesignPreset) {
        context.dataStore.edit { it[Keys.DEFAULT_PRESET] = preset.name }
    }

    suspend fun setDefaultStrictness(strictness: AuditStrictness) {
        context.dataStore.edit { it[Keys.DEFAULT_STRICTNESS] = strictness.name }
    }
}
