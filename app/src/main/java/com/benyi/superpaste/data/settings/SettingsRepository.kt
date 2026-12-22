package com.benyi.superpaste.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.benyi.superpaste.domain.settings.AppSettings
import com.benyi.superpaste.domain.settings.AppSettingsCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "superpaste_settings")

/**
 * 设置仓库：整份设置以 JSON 存在 DataStore 的一个键里。
 * 设置里只有规则开关与主题，不含任何用户内容。
 */
class SettingsRepository(private val context: Context) {

    private val key = stringPreferencesKey("settings_json")

    val settings: Flow<AppSettings> = context.settingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { AppSettingsCodec.fromJson(it[key]) }

    suspend fun snapshot(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsStore.edit { prefs ->
            val current = AppSettingsCodec.fromJson(prefs[key])
            prefs[key] = AppSettingsCodec.toJson(transform(current))
        }
    }

    suspend fun replace(value: AppSettings) = update { value }
}
