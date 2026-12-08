package com.sk.app.data.repo

import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.TmdbCacheEntity
import com.sk.app.data.tmdb.TmdbClient
import com.sk.app.data.tmdb.TmdbCollection
import com.sk.app.data.tmdb.TmdbCollectionRef
import com.sk.app.data.tmdb.TmdbCollectionPage
import com.sk.app.data.tmdb.TmdbEpisode
import com.sk.app.data.tmdb.TmdbErrorKind
import com.sk.app.data.tmdb.TmdbGenreList
import com.sk.app.data.tmdb.TmdbMapper
import com.sk.app.data.tmdb.TmdbMultiPage
import com.sk.app.data.tmdb.TmdbPage
import com.sk.app.data.tmdb.TmdbResult
import com.sk.app.data.tmdb.TmdbSeasonDetail
import com.sk.app.data.tmdb.TmdbSettings
import com.sk.app.data.tmdb.TmdbSettingsStore
import com.sk.app.data.tmdb.TmdbWork
import com.sk.app.domain.MediaEpisode
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.net.URLEncoder

/**
 * Доступ к данным TMDB.
 *
 * Ответы кладутся в локальный кэш: последний успешный ответ каждого запроса
 * сохраняется и используется, когда сети нет. Ошибки не выдумываются —
 * наружу выходит причина: нет ключа, ключ не принят, нет сети, превышен
 * лимит запросов, произведение не найдено.
 */
class TmdbRepository(
    private val db: SkDatabase,
    private val client: TmdbClient,
    private val settingsStore: TmdbSettingsStore
) {

    private val cache = db.tmdbCacheDao()

    /** Настройки TMDB: ключ и язык. */
    val settings: Flow<TmdbSettings> = settingsStore.settings

    /** Сохранение ключа. */
    suspend fun setApiKey(value: String) = settingsStore.setApiKey(value)

    /** Сохранение языка данных. */
    suspend fun setLanguage(value: String) = settingsStore.setLanguage(value)

    /** Текущий ключ. */
    suspend fun apiKey(): String = settingsStore.settings.first().apiKey

    /** Задан ли ключ. */
    suspend fun hasKey(): Boolean = apiKey().isNotBlank()

    /**
     * Проверка связи с TMDB.
     *
     * Запрашивается известное произведение: успешный ответ означает, что
     * ключ принят и сеть доступна.
     */
    suspend fun check(): TmdbResult<String> = when (val result = client.request("/movie/550")) {
        is TmdbResult.Ok -> {
            val title = Regex("\"title\"\\s*:\\s*\"([^\"]+)\"")
                .find(result.value)
                ?.groupValues
                ?.getOrNull(1)
                .orEmpty()
            if (title.isBlank()) {
                TmdbResult.Ok("TMDB отвечает, ключ принят.")
            } else {
                TmdbResult.Ok("Связь с TMDB установлена: «$title».")
            }
        }
        is TmdbResult.Err -> result
    }

    /** Поиск по названию. */
    suspend fun search(
        query: String,
        type: TmdbType? = null,
        page: Int = 1
    ): TmdbResult<List<MediaWork>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return TmdbResult.Ok(emptyList())
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val path = when (type) {
            null -> "/search/multi?query=$encoded&include_adult=false&page=$page"
            TmdbType.MOVIE -> "/search/movie?query=$encoded&include_adult=false&page=$page"
            TmdbType.TV -> "/search/tv?query=$encoded&include_adult=false&page=$page"
        }
        val kind = if (type == null) "multi" else type.code
        return cached(path, kind, LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbMultiPage>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Витрина: популярное за период. */
    suspend fun trending(page: Int = 1, window: String = "week"): TmdbResult<List<MediaWork>> {
        val path = "/trending/all/$window?page=$page"
        return cached(path, "trending", LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbMultiPage>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Популярные фильмы. */
    suspend fun popularMovies(page: Int = 1): TmdbResult<List<MediaWork>> {
        val path = "/discover/movie?sort_by=popularity.desc&page=$page"
        return cached(path, "movies", LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbPage<TmdbWork>>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Популярные сериалы. */
    suspend fun popularSeries(page: Int = 1): TmdbResult<List<MediaWork>> {
        val path = "/discover/tv?sort_by=popularity.desc&page=$page"
        return cached(path, "series", LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbPage<TmdbWork>>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Аниме: сериалы с японским оригиналом. */
    suspend fun anime(page: Int = 1): TmdbResult<List<MediaWork>> {
        val path = "/discover/tv?with_original_language=ja&sort_by=popularity.desc&page=$page"
        return cached(path, "anime", LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbPage<TmdbWork>>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Подборка по признакам: типу, жанру, году. */
    suspend fun discover(
        type: TmdbType,
        genreId: Int? = null,
        yearFrom: Int? = null,
        yearTo: Int? = null,
        page: Int = 1
    ): TmdbResult<List<MediaWork>> {
        val builder = StringBuilder("/discover/${type.code}?sort_by=popularity.desc&page=$page")
        genreId?.let { builder.append("&with_genres=$it") }
        yearFrom?.let { builder.append("&primary_release_date.gte=${it}-01-01") }
        yearTo?.let { builder.append("&primary_release_date.lte=${it}-12-31") }
        val path = builder.toString()
        return cached(path, "discover_${type.code}", LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbPage<TmdbWork>>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Полная карточка произведения. */
    suspend fun details(tmdbId: Int, type: TmdbType): TmdbResult<MediaWork> {
        val path = "/${type.code}/$tmdbId?append_to_response=credits"
        return cached(path, "detail", DETAIL_TTL) { body ->
            val work = client.json.decodeFromString<TmdbWork>(body)
            TmdbMapper.work(work, type)
        }
    }

    /** Похожие произведения. */
    suspend fun similar(tmdbId: Int, type: TmdbType): TmdbResult<List<MediaWork>> {
        val path = "/${type.code}/$tmdbId/similar?page=1"
        return cached(path, "similar", DETAIL_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbPage<TmdbWork>>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Рекомендации TMDB. */
    suspend fun recommendations(tmdbId: Int, type: TmdbType): TmdbResult<List<MediaWork>> {
        val path = "/${type.code}/$tmdbId/recommendations?page=1"
        return cached(path, "recommend", DETAIL_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbPage<TmdbWork>>(body)
            page0.results.map { it.toWork() }
        }
    }

    /** Кинофраншиза — коллекция TMDB. */
    suspend fun collection(collectionId: Int): TmdbResult<TmdbCollection> {
        val path = "/collection/$collectionId"
        return cached(path, "collection", DETAIL_TTL) { body ->
            client.json.decodeFromString<TmdbCollection>(body)
        }
    }

    /** Поиск кинофраншиз. */
    suspend fun searchCollection(query: String): TmdbResult<List<TmdbCollectionRef>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return TmdbResult.Ok(emptyList())
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val path = "/search/collection?query=$encoded&page=1"
        return cached(path, "search_collection", LIST_TTL) { body ->
            val page0 = client.json.decodeFromString<TmdbCollectionPage>(body)
            page0.results
        }
    }

    /** Эпизоды сезона. */
    suspend fun seasonEpisodes(tmdbId: Int, season: Int): TmdbResult<List<MediaEpisode>> {
        val path = "/tv/$tmdbId/season/$season"
        return cached(path, "season", DETAIL_TTL) { body ->
            val detail = client.json.decodeFromString<TmdbSeasonDetail>(body)
            TmdbMapper.episodes(detail)
        }
    }

    /** Жанры по типу произведения. */
    suspend fun genres(type: TmdbType): TmdbResult<List<String>> {
        val path = "/genre/${type.code}/list"
        return cached(path, "genres", GENRE_TTL) { body ->
            val list = client.json.decodeFromString<TmdbGenreList>(body)
            list.genres.map { it.name }
        }
    }

    /** Разбор произведения из элемента списка. */
    private fun TmdbWork.toWork(): MediaWork {
        val type = TmdbType.byCode(mediaType)
        return TmdbMapper.work(this, type)
    }

    /**
     * Запрос с кэшем: ответ сохраняется, при недоступности сети берётся
     * последний сохранённый.
     */
    private suspend fun <T> cached(
        path: String,
        kind: String,
        ttlMs: Long,
        parse: (String) -> T
    ): TmdbResult<T> {
        val now = System.currentTimeMillis()
        when (val result = client.request(path)) {
            is TmdbResult.Ok -> {
                runCatching { cache.put(TmdbCacheEntity(path, kind, result.value, now)) }
                return try {
                    TmdbResult.Ok(parse(result.value))
                } catch (e: Exception) {
                    TmdbResult.Err(
                        TmdbErrorKind.PARSE,
                        "Не удалось разобрать ответ TMDB: ${e.message?.take(120) ?: "неизвестная ошибка"}"
                    )
                }
            }
            is TmdbResult.Err -> {
                val fallback = when (result.kind) {
                    TmdbErrorKind.NETWORK, TmdbErrorKind.NO_KEY -> cachedValue(path, ttlMs)
                    else -> null
                }
                if (fallback != null) {
                    return try {
                        TmdbResult.Ok(parse(fallback))
                    } catch (e: Exception) {
                        result
                    }
                }
                return result
            }
        }
    }

    /** Последний сохранённый ответ по ключу. */
    private suspend fun cachedValue(path: String, ttlMs: Long): String? {
        val entry = cache.get(path) ?: return null
        val fresh = System.currentTimeMillis() - entry.fetchedAt < ttlMs
        return if (fresh || entry.fetchedAt > 0L) entry.payload else null
    }

    /** Удаление просроченных записей кэша. */
    suspend fun trimCache(maxAgeMs: Long = CACHE_MAX_AGE) {
        cache.trim(System.currentTimeMillis() - maxAgeMs)
    }

    companion object {
        /** Витрины и поиск хранятся недолго. */
        const val LIST_TTL = 6 * 60 * 60 * 1000L

        /** Карточки и сезоны хранятся дольше. */
        const val DETAIL_TTL = 24 * 60 * 60 * 1000L

        /** Списки жанров меняются редко. */
        const val GENRE_TTL = 30 * 24 * 60 * 60 * 1000L

        /** Записи кэша старше этого срока удаляются. */
        const val CACHE_MAX_AGE = 30 * 24 * 60 * 60 * 1000L
    }
}
