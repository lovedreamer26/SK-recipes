package com.sk.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Кандидат для выбора пользователем.
 *
 * Когда в базе кино находится несколько произведений с подходящим названием,
 * карточка не объединяется ни с одним из них автоматически: пользователь
 * выбирает сам.
 */
data class OmdbMatchCandidate(
    val imdbId: String,
    val title: String,
    val year: Int? = null,
    val type: OmdbType = OmdbType.MOVIE,
    val posterUrl: String? = null
)

/**
 * Кодирование кандидатов в строку.
 *
 * Кандидаты хранятся в карточке отдельной колонкой: так данные TMDB,
 * которые остаются в базе после отключения интеграции, не смешиваются с
 * новыми.
 */
object OmdbMatchCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Список кандидатов в строку; пустой список — null. */
    fun encode(candidates: List<OmdbMatchCandidate>): String? {
        if (candidates.isEmpty()) return null
        return runCatching { json.encodeToString(candidates) }.getOrNull()
    }

    /** Строка в список кандидатов; повреждённые данные не ломают карточку. */
    fun decode(raw: String?): List<OmdbMatchCandidate> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        return runCatching {
            json.decodeFromString<List<StoredCandidate>>(text).map {
                OmdbMatchCandidate(
                    imdbId = it.imdbId,
                    title = it.title,
                    year = it.year,
                    type = OmdbType.byCode(it.type),
                    posterUrl = it.posterUrl
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Внутреннее представление: тип хранится кодом. */
    @Serializable
    private data class StoredCandidate(
        val imdbId: String = "",
        val title: String = "",
        val year: Int? = null,
        val type: String = "movie",
        val posterUrl: String? = null
    )
}
