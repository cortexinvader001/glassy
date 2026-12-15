package com.glass.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.launcherDataStore by preferencesDataStore(name = "launcher_prefs")

data class LauncherPrefs(
    val use24Hour: Boolean = true,
    val showStats: Boolean = true,
    val aiModel: String = "agnes-1.5-flash",
    val aiBaseUrl: String = "https://apihub.agnes-ai.com/v1",
    val homeTextColor: Int = 0xFFFFFFFF.toInt(),
    val drawerColumns: Int = 4,
    val drawerIconSize: Int = 60,
    val drawerLabelSize: Int = 11,
    val drawerGlass: Boolean = true,
)

/** Lightweight preferences (DataStore). */
class SettingsRepository(private val context: Context) {
    private object Keys {
        val DOCK_SEEDED = booleanPreferencesKey("dock_seeded")
        val USE_24H = booleanPreferencesKey("use_24h")
        val SHOW_STATS = booleanPreferencesKey("show_stats")
        val RECENTS = stringPreferencesKey("recent_apps")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val HOME_TEXT_COLOR = intPreferencesKey("home_text_color")
        val DRAWER_COLUMNS = intPreferencesKey("drawer_columns")
        val DRAWER_ICON_SIZE = intPreferencesKey("drawer_icon_size")
        val DRAWER_LABEL_SIZE = intPreferencesKey("drawer_label_size")
        val DRAWER_GLASS = booleanPreferencesKey("drawer_glass")
    }

    val prefs: Flow<LauncherPrefs> = context.launcherDataStore.data.map {
        LauncherPrefs(
            use24Hour = it[Keys.USE_24H] ?: true,
            showStats = it[Keys.SHOW_STATS] ?: true,
            aiModel = it[Keys.AI_MODEL] ?: "agnes-1.5-flash",
            aiBaseUrl = it[Keys.AI_BASE_URL] ?: "https://apihub.agnes-ai.com/v1",
            homeTextColor = it[Keys.HOME_TEXT_COLOR] ?: 0xFFFFFFFF.toInt(),
            drawerColumns = (it[Keys.DRAWER_COLUMNS] ?: 4).coerceIn(3, 6),
            drawerIconSize = (it[Keys.DRAWER_ICON_SIZE] ?: 60).coerceIn(40, 84),
            drawerLabelSize = (it[Keys.DRAWER_LABEL_SIZE] ?: 11).coerceIn(8, 15),
            drawerGlass = it[Keys.DRAWER_GLASS] ?: true,
        )
    }

    /** Most recently launched apps (launched through this launcher), newest first. */
    val recentKeys: Flow<List<String>> = context.launcherDataStore.data.map { p ->
        (p[Keys.RECENTS] ?: "").split("|").filter { k -> k.isNotBlank() }
    }

    suspend fun recordLaunch(key: String) {
        context.launcherDataStore.edit { p ->
            val cur = (p[Keys.RECENTS] ?: "").split("|").filter { k -> k.isNotBlank() }
            p[Keys.RECENTS] = (listOf(key) + cur.filter { k -> k != key }).take(8).joinToString("|")
        }
    }

    suspend fun isDockSeeded(): Boolean = context.launcherDataStore.data.first()[Keys.DOCK_SEEDED] ?: false
    suspend fun markDockSeeded() { context.launcherDataStore.edit { it[Keys.DOCK_SEEDED] = true } }
    suspend fun setUse24Hour(value: Boolean) { context.launcherDataStore.edit { it[Keys.USE_24H] = value } }
    suspend fun setShowStats(value: Boolean) { context.launcherDataStore.edit { it[Keys.SHOW_STATS] = value } }
    suspend fun setAiModel(value: String) { context.launcherDataStore.edit { it[Keys.AI_MODEL] = value.ifBlank { "agnes-1.5-flash" } } }
    suspend fun setAiBaseUrl(value: String) { context.launcherDataStore.edit { it[Keys.AI_BASE_URL] = value.ifBlank { "https://apihub.agnes-ai.com/v1" } } }

    /** Writes every preference from [p] (used by the appearance settings). */
    suspend fun save(p: LauncherPrefs) {
        context.launcherDataStore.edit {
            it[Keys.USE_24H] = p.use24Hour
            it[Keys.SHOW_STATS] = p.showStats
            it[Keys.AI_MODEL] = p.aiModel
            it[Keys.AI_BASE_URL] = p.aiBaseUrl
            it[Keys.HOME_TEXT_COLOR] = p.homeTextColor
            it[Keys.DRAWER_COLUMNS] = p.drawerColumns
            it[Keys.DRAWER_ICON_SIZE] = p.drawerIconSize
            it[Keys.DRAWER_LABEL_SIZE] = p.drawerLabelSize
            it[Keys.DRAWER_GLASS] = p.drawerGlass
        }
    }
}
