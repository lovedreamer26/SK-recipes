package com.sk.app.data.omdb

import kotlinx.serialization.Serializable

/**
 * Ответы OMDb API.
 *
 * Имена полей повторяют то, что отдаёт сервис: `Title`, `Year`, `imdbID`.
 * Значение «N/A» OMDb означает «данных нет» — при разборе оно превращается
 * в null, чтобы в интерфейсе не появлялось «N/A» как текст.
 */
@Serializable
data class OmdbSearchResponse(
    val Response: String = "",
    val Error: String? = null,
    val Search: List<OmdbSearchItem>? = null,
    val totalResults: String = "0"
)

/** Один результат поиска: минимум данных, без описания и рейтингов. */
@Serializable
data class OmdbSearchItem(
    val Title: String = "",
    val Year: String = "",
    val imdbID: String = "",
    val Type: String = "",
    val Poster: String? = null,
    val titleRu: String? = null
)

/** Подробная карточка произведения. */
@Serializable
data class OmdbDetailResponse(
    val Response: String = "",
    val Error: String? = null,
    val Title: String = "",
    val Year: String = "",
    val Rated: String? = null,
    val Released: String? = null,
    val Runtime: String? = null,
    val Genre: String? = null,
    val Director: String? = null,
    val Writer: String? = null,
    val Actors: String? = null,
    val Plot: String = "",
    val Poster: String? = null,
    val imdbID: String = "",
    val imdbRating: String? = null,
    val imdbVotes: String? = null,
    val Metascore: String? = null,
    val totalSeasons: String? = null,
    val totalEpisodes: String? = null,
    val type: String? = null,
    val Ratings: List<OmdbRating>? = null
)

/** Рейтинг одного агрегатора: Rotten Tomatoes, Metacritic и другие. */
@Serializable
data class OmdbRating(
    val Source: String = "",
    val Value: String = ""
)

/** Страница результатов поиска вместе со счётчиком. */
data class OmdbSearchPage(
    val items: List<OmdbSearchItem>,
    val totalResults: Int,
    val page: Int
)

/**
 * Разбор значений OMDb.
 *
 * Пустые строки и «N/A» — это отсутствие данных, а не данные.
 */
object OmdbValues {

    /** «N/A» и пустые строки превращаются в null. */
    fun text(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && !it.equals("N/A", ignoreCase = true) }

    /** Число из строки: «8.5» → 8.5, «1,234» → 1234. */
    fun number(value: String?): Double? = text(value)
        ?.replace(",", "")
        ?.replace(" ", "")
        ?.toDoubleOrNull()

    /** Целое число из строки. */
    fun int(value: String?): Int? = text(value)
        ?.replace(",", "")
        ?.replace(" ", "")
        ?.toIntOrNull()

    /**
     * Год выпуска.
     *
     * У сериалов OMDb отдаёт диапазон вида «2005-2012» — берётся первый год.
     */
    fun year(value: String?): Int? {
        val raw = text(value) ?: return null
        val first = raw.takeWhile { it.isDigit() }.take(4)
        return first.toIntOrNull()
    }

    /** Продолжительность в минутах из строки вида «152 min». */
    fun runtimeMinutes(value: String?): Int? {
        val raw = text(value) ?: return null
        return raw.filter { it.isDigit() }.toIntOrNull()
    }

    /** Жанры из строки «Action, Crime, Drama». */
    fun genres(value: String?): List<String> =
        text(value)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    /** Значение рейтинга агрегатора по названию источника. */
    fun ratingValue(ratings: List<OmdbRating>?, source: String): String? =
        ratings
            ?.firstOrNull { it.Source.equals(source, ignoreCase = true) }
            ?.let { text(it.Value) }
}
