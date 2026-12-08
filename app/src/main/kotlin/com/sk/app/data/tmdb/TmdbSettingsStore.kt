package com.sk.app.data.tmdb

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Настройки работы с TMDB. */
data class TmdbSettings(
    /** Собственный ключ пользователя. Пустая строка — работа офлайн. */
    val apiKey: String = "",
    /** Язык данных TMDB: `ru-RU` по умолчанию. */
    val language: String = "ru-RU"
) {
    /** Задан ли ключ. */
    val hasKey: Boolean get() = apiKey.isNotBlank()
}

/**
 * Хранилище настроек TMDB.
 *
 * Ключ лежит в отдельном файле настроек (`sk_tmdb`) и намеренно не входит
 * ни в общие настройки приложения, ни в резервную копию, ни в экспорт
 * коллекции: это секрет пользователя, который должен остаться у него.
 */
private val Context.tmdbStore: DataStore<Preferences> by preferencesDataStore(name = "sk_tmdb")

/** Доступ к настройкам TMDB. */
class TmdbSettingsStore(context: Context) {

    private val store = context.applicationContext.tmdbStore

    /** Текущие настройки. */
    val settings: Flow<TmdbSettings> = store.data.map { prefs ->
        TmdbSettings(
            apiKey = prefs[KEY_API_KEY].orEmpty(),
            language = prefs[KEY_LANGUAGE] ?: "ru-RU"
        )
    }

    /** Сохранение ключа. */
    suspend fun setApiKey(value: String) {
        store.edit { prefs -> prefs[KEY_API_KEY] = value.trim() }
    }

    /** Сохранение языка данных. */
    suspend fun setLanguage(value: String) {
        store.edit { prefs -> prefs[KEY_LANGUAGE] = value.trim().ifBlank { "ru-RU" } }
    }

    private companion object {
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_LANGUAGE = stringPreferencesKey("language")
    }
}
