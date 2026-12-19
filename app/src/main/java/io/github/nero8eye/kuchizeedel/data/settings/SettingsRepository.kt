package io.github.nero8eye.kuchizeedel.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val stockEnabled: Boolean = false,
    val roundingEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private val stockKey = booleanPreferencesKey("stock_enabled")
    private val roundingKey = booleanPreferencesKey("rounding_enabled")
    private val themeKey = stringPreferencesKey("theme_mode")

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            stockEnabled = prefs[stockKey] ?: false,
            roundingEnabled = prefs[roundingKey] ?: true,
            themeMode = prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setStockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[stockKey] = enabled }
    }

    suspend fun setRoundingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[roundingKey] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeKey] = mode.name }
    }
}
