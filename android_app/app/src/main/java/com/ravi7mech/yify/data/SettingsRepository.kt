package com.ravi7mech.yify.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val recentSearches: List<String> = emptyList(),
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val recent = stringPreferencesKey("recent_searches")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = p[Keys.dynamic] ?: false,
            recentSearches = p[Keys.recent]?.split(SEP)?.filter { it.isNotBlank() }.orEmpty(),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }

    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[Keys.dynamic] = enabled }

    suspend fun addRecentSearch(term: String) {
        val clean = term.trim().replace(SEP, " ")
        if (clean.length < 2) return
        context.dataStore.edit { p ->
            val current = p[Keys.recent]?.split(SEP)?.filter { it.isNotBlank() }.orEmpty()
            p[Keys.recent] = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) })
                .take(10).joinToString(SEP)
        }
    }

    suspend fun removeRecentSearch(term: String) = context.dataStore.edit { p ->
        val current = p[Keys.recent]?.split(SEP)?.filter { it.isNotBlank() }.orEmpty()
        p[Keys.recent] = current.filterNot { it == term }.joinToString(SEP)
    }

    suspend fun clearRecentSearches() = context.dataStore.edit { it.remove(Keys.recent) }

    private companion object {
        const val SEP = "\u001F"
    }
}
