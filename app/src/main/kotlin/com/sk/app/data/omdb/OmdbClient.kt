package com.sk.app.data.omdb

import com.sk.app.domain.OmdbType
import com.sk.app.domain.OmdbWork
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicLong

/** Причина неудачи запроса к OMDb. */
enum class OmdbErrorKind {
    /** Ключ не задан в настройках. */
    NO_KEY,

    /** Ключ задан, но OMDb его не принимает. */
    INVALID_KEY,

    /** Нет сети или сервер недоступен. */
    NETWORK,

    /** Исчерпан суточный лимит запросов. */
    RATE_LIMIT,

    /** Произведение не найдено. */
    NOT_FOUND,

    /** Ответ не удалось разобрать. */
    PARSE,

    /** Ошибка на стороне OMDb. */
    SERVER
}

/** Результат запроса: либо данные, либо честная причина неудачи. */
sealed interface OmdbResult<out T> {
    data class Ok<T>(val value: T) : OmdbResult<T>
    data class Err(val kind: OmdbErrorKind, val message: String) : OmdbResult<Nothing>
}

/**
 * HTTP-клиент OMDb.
 *
 * Сеть — `HttpURLConnection`, разбор — `kotlinx.serialization`, как и в
 * остальных сетевых модулях приложения. Ключ передаётся провайдером: пока
 * ключа нет, запросы не выполняются вовсе, чтобы приложение честно работало
 * офлайн.
 *
 * Бесплатный тариф OMDb — 1000 запросов в сутки, поэтому клиент бережёт
 * лимит: между запросами пауза, одинаковые параллельные запросы объединяются
 * в один, а сам ключ никогда не попадает в текст ошибки.
 */
class OmdbClient(
    private val keyProvider: suspend () -> String?,
    private val minIntervalMs: Long = 320L,
    /** Базовый адрес OMDb. */
    private val baseUrl: String = "https://www.omdbapi.com/"
) {

    /** Разбор ответов: лишние поля игнорируются, пустые значения допустимы. */
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val mutex = Mutex()
    private val lastRequestAt = AtomicLong(0L)
    private val inFlight = mutableMapOf<String, CompletableDeferred<OmdbResult<String>>>()

    /**
     * Поиск произведений.
     *
     * @param query название или часть названия.
     * @param page номер страницы, начиная с 1.
     * @param type фильтр по типу: фильм, сериал или ничего.
     * @param year год выпуска.
     */
    suspend fun search(
        query: String,
        page: Int = 1,
        type: OmdbType? = null,
        year: Int? = null
    ): OmdbResult<OmdbSearchPage> {
        val params = searchParams(query, page, type, year)
        return when (val raw = requestRaw(params)) {
            is OmdbResult.Err -> raw
            is OmdbResult.Ok -> parseSearch(raw.value, page)
        }
    }

    /** Подробная карточка по IMDb ID. */
    suspend fun details(imdbId: String): OmdbResult<OmdbWork> {
        val id = imdbId.trim()
        if (id.isEmpty()) {
            return OmdbResult.Err(OmdbErrorKind.NOT_FOUND, "Не указан IMDb ID произведения.")
        }
        val params = detailParams(id)
        return when (val raw = requestRaw(params)) {
            is OmdbResult.Err -> raw
            is OmdbResult.Ok -> parseDetail(raw.value)
        }
    }

    /** Поиск по точному названию: один результат или ничего. */
    suspend fun byTitle(
        title: String,
        year: Int? = null,
        type: OmdbType? = null
    ): OmdbResult<OmdbWork?> {
        val params = titleParams(title, year, type)
        return when (val raw = requestRaw(params)) {
            is OmdbResult.Err -> raw
            is OmdbResult.Ok -> when (val parsed = parseDetail(raw.value)) {
                is OmdbResult.Err ->
                    if (parsed.kind == OmdbErrorKind.NOT_FOUND) OmdbResult.Ok(null) else parsed
                is OmdbResult.Ok -> OmdbResult.Ok(parsed.value)
            }
        }
    }

    /** Проверка подключения: один дешёвый запрос по заведомо существующему ID. */
    suspend fun check(): OmdbResult<String> {
        return when (val result = details("tt0111161")) {
            is OmdbResult.Ok -> if (result.value.imdbId == "tt0111161") {
                OmdbResult.Ok("Подключение подтверждено: ${result.value.title}, IMDb ${result.value.imdbRating ?: "нет оценки"}.")
            } else {
                OmdbResult.Err(OmdbErrorKind.PARSE, "OMDb вернул другую карточку. Повторите проверку.")
            }
            is OmdbResult.Err -> result
        }
    }

    // ----------------------------------------------------------------- сеть

    /**
     * Выполняет GET-запрос и возвращает тело ответа.
     *
     * Одинаковые запросы, идущие одновременно, объединяются: наружу уходит
     * только один сетевой вызов.
     */
    private suspend fun request(params: Map<String, String>): OmdbResult<String> = requestRaw(params)

    /**
     * Выполняет GET-запрос и возвращает тело ответа.
     *
     * Одинаковые запросы, идущие одновременно, объединяются: наружу уходит
     * только один сетевой вызов. Такой вызов может делать и репозиторий — он
     * кладёт ответ в кэш.
     */
    suspend fun requestRaw(params: Map<String, String>): OmdbResult<String> {
        val key = keyProvider()?.trim().orEmpty()
        if (key.isEmpty()) {
            return OmdbResult.Err(
                OmdbErrorKind.NO_KEY,
                "Не задан ключ OMDb. Укажите его в настройках раздела «Что посмотреть?»."
            )
        }

        val cacheKey = key + "|" + params.entries
            .sortedBy { it.key }
            .joinToString("&") { "${it.key}=${it.value}" }

        val (deferred, owner) = mutex.withLock {
            val existing = inFlight[cacheKey]
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<OmdbResult<String>>()
                inFlight[cacheKey] = created
                created to true
            }
        }

        if (owner) {
            try {
                val result = performRequest(key, params)
                deferred.complete(result)
                return result
            } catch (e: kotlinx.coroutines.CancellationException) {
                deferred.cancel(e)
                throw e
            } catch (e: Exception) {
                val error = OmdbResult.Err(OmdbErrorKind.NETWORK, "Нет связи с OMDb. Проверьте подключение к интернету.")
                deferred.complete(error)
                return error
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) {
                    mutex.withLock { inFlight.remove(cacheKey) }
                }
            }
        }
        return deferred.await()
    }

    /** Собственно сетевой вызов. */
    private suspend fun performRequest(key: String, params: Map<String, String>): OmdbResult<String> =
        withContext(Dispatchers.IO) {
            throttle()
            val query = buildString {
                append("apikey=").append(URLEncoder.encode(key, "UTF-8"))
                params.forEach { (name, value) ->
                    append("&").append(name).append("=").append(URLEncoder.encode(value, "UTF-8"))
                }
            }
            val url = URL("$baseUrl?$query")

            var connection: HttpURLConnection? = null
            try {
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 18_000
                    doInput = true
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "SK-Android")
                }
                val code = connection.responseCode
                if (code !in 200..299) {
                    // OMDb может вернуть лимит вместе с HTTP 401: тело точнее кода.
                    val serviceError = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use {
                        errorOf(it.readText())
                    }
                    if (serviceError != null) return@withContext serviceError
                }
                when {
                    code in 200..299 -> {
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        OmdbResult.Ok(body)
                    }
                    code == 401 || code == 403 -> OmdbResult.Err(
                        OmdbErrorKind.INVALID_KEY,
                        "OMDb не принял ключ. Проверьте ключ в настройках раздела."
                    )
                    code == 429 -> OmdbResult.Err(
                        OmdbErrorKind.RATE_LIMIT,
                        "Исчерпан суточный лимит запросов к OMDb. Попробуйте завтра."
                    )
                    else -> OmdbResult.Err(
                        OmdbErrorKind.SERVER,
                        "OMDb ответил ошибкой $code."
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                OmdbResult.Err(OmdbErrorKind.NETWORK, "OMDb не ответил вовремя. Проверьте соединение.")
            } catch (e: Exception) {
                OmdbResult.Err(
                    OmdbErrorKind.NETWORK,
                    "Нет связи с OMDb. Проверьте подключение к интернету."
                )
            } finally {
                connection?.disconnect()
            }
        }

    /** Пауза между запросами: ограничение частоты обращений к OMDb. */
    private suspend fun throttle() = mutex.withLock {
        val now = System.currentTimeMillis()
        val wait = lastRequestAt.get() + minIntervalMs - now
        if (wait > 0) delay(wait)
        lastRequestAt.set(System.currentTimeMillis())
    }

    // -------------------------------------------------------------- разбор

    /** Разбор ответа поиска. */
    internal fun parseSearch(body: String, page: Int): OmdbResult<OmdbSearchPage> {
        errorOf(body)?.let { return it }
        val response = try {
            json.decodeFromString<OmdbSearchResponse>(body)
        } catch (e: Exception) {
            return OmdbResult.Err(
                OmdbErrorKind.PARSE,
                "Не удалось разобрать ответ OMDb. Попробуйте позже."
            )
        }
        if (response.Response != "True" || response.Search == null) {
            return OmdbResult.Err(OmdbErrorKind.PARSE, "OMDb вернул неполные результаты поиска.")
        }
        val items = response.Search.filter { com.sk.app.domain.ImdbIds.isValid(it.imdbID) }
        return OmdbResult.Ok(
            OmdbSearchPage(
                items = items,
                totalResults = OmdbValues.int(response.totalResults) ?: items.size,
                page = page
            )
        )
    }

    /** Разбор подробной карточки. */
    internal fun parseDetail(body: String): OmdbResult<OmdbWork> {
        errorOf(body)?.let { return it }
        val response = try {
            json.decodeFromString<OmdbDetailResponse>(body)
        } catch (e: Exception) {
            return OmdbResult.Err(
                OmdbErrorKind.PARSE,
                "Не удалось разобрать ответ OMDb. Попробуйте позже."
            )
        }
        if (response.Response != "True" || !com.sk.app.domain.ImdbIds.isValid(response.imdbID) ||
            OmdbValues.text(response.Title) == null) {
            return OmdbResult.Err(OmdbErrorKind.PARSE, "OMDb вернул неполную карточку произведения.")
        }
        return OmdbResult.Ok(
            OmdbWork(
                imdbId = response.imdbID,
                title = response.Title.ifBlank { response.imdbID },
                year = OmdbValues.year(response.Year),
                type = OmdbType.byCode(response.type),
                imdbRating = OmdbValues.number(response.imdbRating),
                imdbVotes = OmdbValues.text(response.imdbVotes),
                metascore = OmdbValues.text(response.Metascore),
                rottenTomatoes = OmdbValues.ratingValue(response.Ratings, "Rotten Tomatoes"),
                rated = OmdbValues.text(response.Rated),
                released = OmdbValues.text(response.Released),
                runtimeMinutes = OmdbValues.runtimeMinutes(response.Runtime),
                runtimeText = OmdbValues.text(response.Runtime),
                genres = OmdbValues.genres(response.Genre),
                director = OmdbValues.text(response.Director),
                actors = OmdbValues.text(response.Actors),
                plot = OmdbValues.text(response.Plot).orEmpty(),
                posterUrl = OmdbValues.text(response.Poster),
                imdbUrl = "https://www.imdb.com/title/${response.imdbID}/",
                totalSeasons = OmdbValues.int(response.totalSeasons),
                totalEpisodes = OmdbValues.int(response.totalEpisodes)
            )
        )
    }

    /**
     * Ошибка из тела ответа.
     *
     * OMDb отвечает кодом 200 и полем `Error`: «Incorrect API key!»,
     * «Too many requests.», «Movie not found!».
     */
    internal fun errorOf(body: String): OmdbResult.Err? {
        val error = try {
            json.decodeFromString<OmdbErrorResponse>(body).Error
        } catch (e: Exception) {
            null
        }
        val text = error?.trim().orEmpty()
        if (text.isEmpty()) return null
        val lower = text.lowercase()
        return when {
            lower.contains("no api key") ->
                OmdbResult.Err(OmdbErrorKind.NO_KEY, "Не задан ключ OMDb.")
            lower.contains("api key") ->
                OmdbResult.Err(
                    OmdbErrorKind.INVALID_KEY,
                    "OMDb не принял ключ. Проверьте ключ в настройках раздела."
                )
            lower.contains("too many requests") || lower.contains("limit") ->
                OmdbResult.Err(
                    OmdbErrorKind.RATE_LIMIT,
                    "Исчерпан суточный лимит запросов к OMDb. Попробуйте завтра."
                )
            lower.contains("not found") ->
                OmdbResult.Err(OmdbErrorKind.NOT_FOUND, "Произведение не найдено в базе OMDb.")
            lower.contains("too many results") ->
                OmdbResult.Err(OmdbErrorKind.SERVER, "Слишком много результатов. Уточните название, попробуйте оригинальное название или IMDb ID.")
            else -> OmdbResult.Err(OmdbErrorKind.SERVER, "OMDb ответил ошибкой: $text")
        }
    }

    /** Ответ с ошибкой: OMDb отдаёт код 200 и поле `Error`. */
    @kotlinx.serialization.Serializable
    private data class OmdbErrorResponse(
        val Response: String = "",
        val Error: String? = null
    )

    companion object {

        /** Параметры поиска по названию. */
        fun searchParams(
            query: String,
            page: Int = 1,
            type: OmdbType? = null,
            year: Int? = null
        ): Map<String, String> = buildMap {
            put("s", query.trim())
            put("page", page.coerceAtLeast(1).toString())
            type?.let { put("type", it.code) }
            year?.let { put("y", it.toString()) }
        }

        /** Параметры подробной карточки по IMDb ID. */
        fun detailParams(imdbId: String): Map<String, String> = mapOf(
            "i" to imdbId.trim(),
            "plot" to "full"
        )

        /** Параметры поиска по точному названию. */
        fun titleParams(
            title: String,
            year: Int? = null,
            type: OmdbType? = null
        ): Map<String, String> = buildMap {
            put("t", title.trim())
            put("plot", "full")
            year?.let { put("y", it.toString()) }
            type?.let { put("type", it.code) }
        }
    }
}
