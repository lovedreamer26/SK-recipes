package com.sk.app.data.repo

import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.OmdbCacheEntity
import com.sk.app.data.omdb.OmdbClient
import com.sk.app.data.omdb.OmdbErrorKind
import com.sk.app.data.omdb.OmdbResult
import com.sk.app.data.omdb.OmdbSearchPage
import com.sk.app.data.omdb.OmdbSettingsStore
import com.sk.app.domain.OmdbType
import com.sk.app.domain.OmdbWork
import kotlinx.coroutines.flow.first

/**
 * База кино OMDb: поиск, карточки и кэш ответов.
 *
 * Бесплатный тариф OMDb — 1000 запросов в сутки, поэтому запрос делается
 * только тогда, когда свежих данных в кэше нет. Свежий ответ берётся из кэша
 * без обращения к сети; при обрыве связи показывается последний сохранённый
 * ответ, даже если он устарел, — так список и карточки остаются рабочими
 * без интернета. Остальные ошибки — неверный ключ, исчерпанный лимит —
 * показываются честно, без маскировки под «пустой результат».
 */
class OmdbRepository(
    private val db: SkDatabase,
    private val client: OmdbClient,
    private val settingsStore: OmdbSettingsStore
) {

    private val cache = db.omdbCacheDao()

    // ------------------------------------------------------------- настройки

    /** Сохранение ключа. */
    suspend fun setApiKey(value: String) = settingsStore.setApiKey(value)

    /** Удаление ключа — подключение к базе кино выключается. */
    suspend fun clearApiKey() = settingsStore.clearApiKey()

    /** Текущий ключ. */
    suspend fun apiKey(): String = settingsStore.settings.first().apiKey

    /** Задан ли ключ. */
    suspend fun hasKey(): Boolean = apiKey().isNotBlank()

    /** Поток настроек: подписка на появление ключа. */
    val settings = settingsStore.settings

    // ---------------------------------------------------------------- поиск

    /**
     * Поиск произведений.
     *
     * @param query название или часть названия.
     * @param page номер страницы, начиная с 1.
     * @param type фильтр по типу: фильм, сериал или ничего.
     * @param year год выпуска.
     * @param forceRefresh обновить принудительно, минуя кэш.
     */
    suspend fun search(
        query: String,
        page: Int = 1,
        type: OmdbType? = null,
        year: Int? = null,
        forceRefresh: Boolean = false
    ): OmdbResult<OmdbSearchPage> {
        val params = OmdbClient.searchParams(query, page, type, year)
        val key = cacheKey("search", query, page.toString(), type?.code ?: "all", year?.toString() ?: "any")
        return cached(
            key = key,
            params = params,
            ttlMs = SEARCH_TTL,
            forceRefresh = forceRefresh,
            emptyOnNotFound = OmdbSearchPage(items = emptyList(), totalResults = 0, page = page)
        ) { body ->
            parseSearchPage(body, page)
        }
    }

    /** Подробная карточка по IMDb ID. */
    suspend fun details(imdbId: String, forceRefresh: Boolean = false): OmdbResult<OmdbWork> {
        val id = imdbId.trim()
        val params = OmdbClient.detailParams(id)
        val key = cacheKey("detail", id)
        return cached(key, params, DETAIL_TTL, forceRefresh) { body ->
            parseWork(body)
        }
    }

    /** Поиск по точному названию: один результат или ничего. */
    suspend fun byTitle(
        title: String,
        year: Int? = null,
        type: OmdbType? = null,
        forceRefresh: Boolean = false
    ): OmdbResult<OmdbWork?> {
        val params = OmdbClient.titleParams(title, year, type)
        val key = cacheKey("title", title, year?.toString() ?: "any", type?.code ?: "all")
        return cached(
            key = key,
            params = params,
            ttlMs = DETAIL_TTL,
            forceRefresh = forceRefresh,
            allowNotFound = true
        ) { body ->
            parseWork(body)
        }
    }

    /** Проверка подключения: один запрос по заведомо существующему IMDb ID. */
    suspend fun check(): OmdbResult<String> = client.check()

    // ----------------------------------------------------------------- кэш

    /**
     * Запрос с кэшем.
     *
     * @param key ключ кэша.
     * @param params параметры запроса к OMDb.
     * @param ttlMs сколько свежим считается ответ.
     * @param forceRefresh обновить принудительно, минуя кэш.
     * @param allowNotFound «не найдено» — это не ошибка, а пустой результат.
     * @param emptyOnNotFound значение, которое показывается, если ничего не найдено.
     * @param parse разбор сохранённого ответа.
     */
    private suspend fun <T> cached(
        key: String,
        params: Map<String, String>,
        ttlMs: Long,
        forceRefresh: Boolean,
        allowNotFound: Boolean = false,
        emptyOnNotFound: T? = null,
        parse: (String) -> T
    ): OmdbResult<T> {
        val entry = cache.get(key)
        val fresh = entry != null && System.currentTimeMillis() - entry.fetchedAt < ttlMs
        if (entry != null && fresh && !forceRefresh) {
            return try {
                OmdbResult.Ok(parse(entry.payload))
            } catch (e: Exception) {
                // Кэш повреждён — идём в сеть.
                fetchAndCache(key, params, allowNotFound, emptyOnNotFound, parse)
            }
        }
        return fetchAndCache(
            key,
            params,
            allowNotFound,
            emptyOnNotFound,
            parse,
            fallback = entry?.payload
        )
    }

    /**
     * Запрос к сети с сохранением в кэш и запасным вариантом из кэша.
     *
     * Запасной вариант используется только при обрыве связи: без сети
     * приложение показывает то, что уже скачано. Неверный ключ и исчерпанный
     * лимит показываются как есть — это не «нет данных», а настоящая ошибка.
     */
    private suspend fun <T> fetchAndCache(
        key: String,
        params: Map<String, String>,
        allowNotFound: Boolean,
        emptyOnNotFound: T?,
        parse: (String) -> T,
        fallback: String? = null
    ): OmdbResult<T> {
        val body = when (val result = client.requestRaw(params)) {
            is OmdbResult.Ok -> result.value
            is OmdbResult.Err -> {
                if (fallback != null && result.kind == OmdbErrorKind.NETWORK) {
                    return try {
                        OmdbResult.Ok(parse(fallback))
                    } catch (e: Exception) {
                        result
                    }
                }
                return result
            }
        }

        // OMDb сообщает об ошибке кодом 200 и полем Error.
        val error = client.errorOf(body)
        if (error != null) {
            return when {
                error.kind == OmdbErrorKind.NOT_FOUND && emptyOnNotFound != null ->
                    OmdbResult.Ok(emptyOnNotFound)

                error.kind == OmdbErrorKind.NOT_FOUND && allowNotFound ->
                    OmdbResult.Ok(null as T)

                else -> error
            }
        }

        val value = try {
            parse(body)
        } catch (e: Exception) {
            return OmdbResult.Err(OmdbErrorKind.PARSE, "Не удалось разобрать ответ OMDb. Попробуйте позже.")
        }
        // В кэш попадают только проверенные ответы, ошибки разбора не скрываются.
        runCatching {
            cache.put(OmdbCacheEntity(key, key.substringBefore('|'), body, System.currentTimeMillis()))
        }
        return OmdbResult.Ok(value)
    }

    /** Удаление просроченных записей кэша. */
    suspend fun trimCache(maxAgeMs: Long = CACHE_MAX_AGE) {
        cache.trim(System.currentTimeMillis() - maxAgeMs)
    }

    /** Очистка кэша — например, при смене ключа. */
    suspend fun clearCache() {
        cache.clear()
    }

    /** Ключ кэша: раздел и параметры. */
    private fun cacheKey(vararg parts: String): String = parts.joinToString("|")

    // -------------------------------------------------------------- разбор

    /** Разбор страницы результатов поиска. */
    private fun parseSearchPage(body: String, page: Int): OmdbSearchPage =
        when (val result = client.parseSearch(body, page)) {
            is OmdbResult.Ok -> result.value
            is OmdbResult.Err -> error(result.message)
        }

    /** Один валидатор для сетевого ответа и сохранённой карточки. */
    private fun parseWork(body: String): OmdbWork =
        when (val result = client.parseDetail(body)) {
            is OmdbResult.Ok -> result.value
            is OmdbResult.Err -> error(result.message)
        }

    companion object {
        /** Поиск хранится недолго: свежие результаты полезнее кэша. */
        const val SEARCH_TTL = 24 * 60 * 60 * 1000L

        /** Карточки и рейтинги хранятся неделю: оценки IMDb меняются медленно. */
        const val DETAIL_TTL = 7 * 24 * 60 * 60 * 1000L

        /** Записи кэша старше этого срока удаляются. */
        const val CACHE_MAX_AGE = 60 * 24 * 60 * 60 * 1000L
    }
}
