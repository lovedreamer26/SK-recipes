package com.sk.app.data.tmdb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/** Причина неудачи запроса к TMDB. */
enum class TmdbErrorKind {
    /** Ключ не задан в настройках. */
    NO_KEY,

    /** Ключ задан, но TMDB его не принимает. */
    INVALID_KEY,

    /** Нет сети или сервер недоступен. */
    NETWORK,

    /** Превышен лимит запросов. */
    RATE_LIMIT,

    /** Произведение не найдено. */
    NOT_FOUND,

    /** Ответ не удалось разобрать. */
    PARSE,

    /** Ошибка на стороне TMDB. */
    SERVER
}

/** Результат запроса: либо данные, либо честная причина неудачи. */
sealed interface TmdbResult<out T> {
    data class Ok<T>(val value: T) : TmdbResult<T>
    data class Err(val kind: TmdbErrorKind, val message: String) : TmdbResult<Nothing>
}

/**
 * HTTP-клиент TMDB.
 *
 * Сеть — `HttpURLConnection`, разбор — `kotlinx.serialization`, как и в остальных
 * сетевых модулях приложения. Ключ передаётся провайдером: пока ключа нет,
 * запросы не выполняются вовсе, чтобы приложение честно работало офлайн.
 *
 * Запросы идут не чаще одного раза в [minIntervalMs] и не чаще одного
 * одновременно: это ограничение частоты обращений к TMDB.
 */
class TmdbClient(
    private val keyProvider: suspend () -> String?,
    /** Язык данных TMDB: русский по умолчанию. */
    private val languageProvider: suspend () -> String = { "ru-RU" },
    private val minIntervalMs: Long = 260L
) {

    /** Разбор ответов: лишние поля игнорируются, пустые значения допустимы. */
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val mutex = Mutex()
    private val lastRequestAt = AtomicLong(0L)

    /** Базовый адрес TMDB. */
    private val base = "https://api.themoviedb.org/3"

    /**
     * Выполняет GET-запрос и разбирает ответ.
     *
     * @param path путь вместе с параметрами, начинающийся с «/».
     */
    suspend fun request(path: String): TmdbResult<String> = withContext(Dispatchers.IO) {
        val key = keyProvider()?.trim().orEmpty()
        if (key.isEmpty()) {
            return@withContext TmdbResult.Err(
                TmdbErrorKind.NO_KEY,
                "Не задан ключ TMDB. Укажите его в настройках раздела «Что посмотреть?»."
            )
        }

        throttle()
        val separator = if (path.contains('?')) "&" else "?"
        val language = languageProvider().trim().ifBlank { "ru-RU" }
        val url = URL("$base$path${separator}api_key=$key&language=$language")

        var connection: HttpURLConnection? = null
        try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 18_000
                doInput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SK-Android/1.7.0")
            }
            val code = connection.responseCode
            when {
                code in 200..299 -> {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    TmdbResult.Ok(body)
                }
                code == 401 || code == 403 -> TmdbResult.Err(
                    TmdbErrorKind.INVALID_KEY,
                    "TMDB не принял ключ. Проверьте ключ в настройках раздела."
                )
                code == 404 -> TmdbResult.Err(
                    TmdbErrorKind.NOT_FOUND,
                    "Произведение не найдено в базе TMDB."
                )
                code == 429 -> TmdbResult.Err(
                    TmdbErrorKind.RATE_LIMIT,
                    "Превышен лимит запросов к TMDB. Попробуйте чуть позже."
                )
                else -> TmdbResult.Err(
                    TmdbErrorKind.SERVER,
                    "TMDB ответил ошибкой $code."
                )
            }
        } catch (e: SocketTimeoutException) {
            TmdbResult.Err(TmdbErrorKind.NETWORK, "TMDB не ответил вовремя. Проверьте соединение.")
        } catch (e: Exception) {
            TmdbResult.Err(
                TmdbErrorKind.NETWORK,
                e.message?.takeIf { it.isNotBlank() } ?: "Нет связи с TMDB."
            )
        } finally {
            connection?.disconnect()
        }
    }

    /** Разбор ответа в объект. */
    suspend inline fun <reified T> get(path: String): TmdbResult<T> {
        val raw = request(path)
        return when (raw) {
            is TmdbResult.Err -> raw
            is TmdbResult.Ok -> try {
                TmdbResult.Ok(json.decodeFromString<T>(raw.value))
            } catch (e: Exception) {
                TmdbResult.Err(
                    TmdbErrorKind.PARSE,
                    "Не удалось разобрать ответ TMDB: ${e.message?.take(120) ?: "неизвестная ошибка"}"
                )
            }
        }
    }

    /** Пауза между запросами и запрет параллельных обращений к TMDB. */
    private suspend fun throttle() = mutex.withLock {
        val now = System.currentTimeMillis()
        val wait = lastRequestAt.get() + minIntervalMs - now
        if (wait > 0) delay(wait)
        lastRequestAt.set(System.currentTimeMillis())
    }

    companion object {
        /** Адрес картинки TMDB. */
        const val IMAGE_BASE = "https://image.tmdb.org/t/p/"

        /** Адрес постера. */
        fun posterUrl(path: String?, size: String = "w342"): String? =
            path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }

        /** Адрес фонового изображения. */
        fun backdropUrl(path: String?, size: String = "w780"): String? =
            path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }

        /** Адрес кадра эпизода. */
        fun stillUrl(path: String?, size: String = "w300"): String? =
            path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }

        /** Адрес фотографии актёра. */
        fun profileUrl(path: String?, size: String = "w185"): String? =
            path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }
    }
}
