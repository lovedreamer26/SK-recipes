package com.sk.app.data.omdb

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Настройки подключения к базе кино OMDb. */
data class OmdbSettings(
    /** Собственный ключ пользователя. Пустая строка — работа офлайн. */
    val apiKey: String = ""
) {
    /** Задан ли ключ. */
    val hasKey: Boolean get() = apiKey.isNotBlank()
}

/**
 * Хранилище настроек OMDb.
 *
 * Ключ лежит в отдельном файле настроек (`sk_omdb`) и намеренно не входит
 * ни в общие настройки приложения, ни в резервную копию, ни в экспорт
 * коллекции: это секрет пользователя, который должен остаться у него.
 */
private val Context.omdbStore: DataStore<Preferences> by preferencesDataStore(name = "sk_omdb")

/** Доступ к настройкам OMDb. */
class OmdbSettingsStore(context: Context) {

    private val store = context.applicationContext.omdbStore

    /** Текущие настройки. */
    val settings: Flow<OmdbSettings> = store.data.map { prefs ->
        OmdbSettings(apiKey = prefs[KEY_API_KEY].orEmpty())
    }

    /** Сохранение ключа. */
    suspend fun setApiKey(value: String) {
        store.edit { prefs -> prefs[KEY_API_KEY] = value.trim() }
    }

    /** Удаление ключа — подключение к базе кино выключается. */
    suspend fun clearApiKey() {
        store.edit { prefs -> prefs.remove(KEY_API_KEY) }
    }

    private companion object {
        val KEY_API_KEY = stringPreferencesKey("api_key")
    }
}
