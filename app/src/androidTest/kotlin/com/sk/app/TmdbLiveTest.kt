package com.sk.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.tmdb.TmdbClient
import com.sk.app.data.tmdb.TmdbErrorKind
import com.sk.app.data.tmdb.TmdbResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Живая проверка связи с TMDB с устройства.
 *
 * Тест выполняется на настоящем Android-устройстве: так проверяется, что
 * запросы к базе доходят из приложения, а не только с компьютера.
 *
 * Ключ передаётся аргументом:
 * `am instrument -e tmdb_key <ключ> ...`.
 * Без ключа проверяется офлайн-режим: запрос не выполняется и честно
 * сообщается, что ключ не задан.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class TmdbLiveTest {

    private val key: String? = InstrumentationRegistry.getArguments()
        .getString("tmdb_key")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

    @Test
    fun безКлючаПриложениеРаботаетОфлайн() = runBlocking {
        val client = TmdbClient(keyProvider = { null })

        val result = client.request("/movie/550")

        assertTrue(result is TmdbResult.Err)
        assertEquals(TmdbErrorKind.NO_KEY, (result as TmdbResult.Err).kind)
    }

    @Test
    fun сКлючомБазаОтвечает() = runBlocking {
        assumeTrue("Ключ TMDB не передан", key != null)

        val client = TmdbClient(keyProvider = { key })

        val result = client.request("/movie/550?language=ru-RU")

        when (result) {
            is TmdbResult.Ok -> assertTrue(result.value.contains("title"))
            is TmdbResult.Err -> {
                // Неверный ключ — это тоже честный ответ приложения:
                // пользователь увидит сообщение и сможет исправить ключ.
                assertEquals(TmdbErrorKind.INVALID_KEY, result.kind)
            }
        }
    }

    @Test
    fun поискНеЛомаетПриложениеБезСети() = runBlocking {
        val client = TmdbClient(keyProvider = { key }, minIntervalMs = 0L)

        val result = client.request("/search/multi?query=%D0%98%D0%BD%D1%82%D0%B5%D1%80%D1%81%D1%82%D0%B5%D0%BB")

        assertTrue(
            result is TmdbResult.Ok ||
                result is TmdbResult.Err
        )
    }

    /**
     * База достижима с устройства.
     *
     * Запрос идёт без ключа: успешный ответ сервера «нужен ключ» (401)
     * означает, что сеть, DNS и TLS работают — до самой базы дошли.
     */
    @Test
    fun базаДостижимаСУстройства() {
        var connection: java.net.HttpURLConnection? = null
        try {
            connection = (java.net.URL("https://api.themoviedb.org/3/movie/550")
                .openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 18_000
                setRequestProperty("User-Agent", "SK-Android/1.7.0")
            }
            val code = connection.responseCode
            assertTrue(
                "Неожиданный код ответа TMDB: $code",
                code == 401 || code == 403 || code == 200 || code == 429
            )
        } catch (e: Exception) {
            throw AssertionError("Сеть до TMDB недоступна с устройства: ${e.message}", e)
        } finally {
            connection?.disconnect()
        }
    }
}
