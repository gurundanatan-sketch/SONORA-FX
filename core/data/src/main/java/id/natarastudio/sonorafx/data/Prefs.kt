package id.natarastudio.sonorafx.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore("sonora_prefs")

data class Settings(
    val theme: String = "dark", val textScale: Float = 1f, val language: String = "id",
    val wifiOnly: Boolean = false, val saveToPhone: Boolean = true, val largeButtons: Boolean = false,
    val autoUpdateCheck: Boolean = true, val crashReports: Boolean = true, val grid: Boolean = false,
)

class Prefs(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val textScale = floatPreferencesKey("textScale")
        val language = stringPreferencesKey("language")
        val wifiOnly = booleanPreferencesKey("wifiOnly")
        val saveToPhone = booleanPreferencesKey("saveToPhone")
        val largeButtons = booleanPreferencesKey("largeButtons")
        val autoUpdate = booleanPreferencesKey("autoUpdate")
        val crash = booleanPreferencesKey("crash")
        val grid = booleanPreferencesKey("grid")
    }

    val settings = context.dataStore.data.map { p ->
        Settings(
            p[K.theme] ?: "dark", p[K.textScale] ?: 1f, p[K.language] ?: "id", p[K.wifiOnly] ?: false,
            p[K.saveToPhone] ?: true, p[K.largeButtons] ?: false, p[K.autoUpdate] ?: true, p[K.crash] ?: true, p[K.grid] ?: false,
        )
    }

    suspend fun save(s: Settings) {
        context.dataStore.edit {
            it[K.theme] = s.theme; it[K.textScale] = s.textScale; it[K.language] = s.language
            it[K.wifiOnly] = s.wifiOnly; it[K.saveToPhone] = s.saveToPhone; it[K.largeButtons] = s.largeButtons
            it[K.autoUpdate] = s.autoUpdateCheck; it[K.crash] = s.crashReports; it[K.grid] = s.grid
        }
    }

    suspend fun get(key: String): String = context.dataStore.data.first()[stringPreferencesKey(key)].orEmpty()
    suspend fun put(key: String, value: String) { context.dataStore.edit { it[stringPreferencesKey(key)] = value } }

    suspend fun deviceId(): String = get("deviceId").ifEmpty { UUID.randomUUID().toString().also { put("deviceId", it) } }
}
