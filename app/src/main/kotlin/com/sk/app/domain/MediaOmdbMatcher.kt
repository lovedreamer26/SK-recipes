package com.sk.app.domain

import com.sk.app.data.omdb.OmdbSearchItem
import java.util.Locale

/** Итог сопоставления карточки с произведением в базе кино. */
sealed interface OmdbMatchResult {
    /** Совпадение не найдено. */
    data object None : OmdbMatchResult

    /** Совпадение однозначное — карточку можно заполнить. */
    data class Unique(val candidate: OmdbMatchCandidate) : OmdbMatchResult

    /** Совпадений несколько — выбирает пользователь. */
    data class Ambiguous(val candidates: List<OmdbMatchCandidate>) : OmdbMatchResult
}

/**
 * Сопоставление карточки коллекции с произведением в базе кино.
 *
 * Совпадение считается по названию (с учётом «ё» и регистра), по оригинальному
 * названию, по году (±1) и по типу. Сравнение только по названию не считается
 * достаточным: одинаково называются разные произведения.
 */
object MediaOmdbMatcher {

    /**
     * Ищет соответствие между заготовкой карточки и результатами поиска.
     *
     * @param draft заготовка произведения из импорта или ручного ввода.
     * @param found результаты поиска в базе кино.
     */
    fun match(draft: MediaDraft, found: List<OmdbMatchCandidate>): OmdbMatchResult {
        if (found.isEmpty()) return OmdbMatchResult.None

        val wantedType = when (draft.type) {
            MediaType.MOVIE, MediaType.CARTOON -> OmdbType.MOVIE
            MediaType.SERIES, MediaType.ANIME, MediaType.ANIMATED_SERIES -> OmdbType.SERIES
            MediaType.OTHER -> null
        }

        val names = listOfNotNull(
            draft.title.trim().takeIf { it.isNotEmpty() },
            draft.originalTitle?.trim()?.takeIf { it.isNotEmpty() }
        ).map { normalize(it) }.toSet()

        val candidates = found.filter { candidate ->
            if (wantedType != null && candidate.type != wantedType) return@filter false
            if (draft.year != null && candidate.year != null &&
                kotlin.math.abs(candidate.year - draft.year) > 1
            ) {
                return@filter false
            }
            names.any { it.isNotEmpty() && normalize(candidate.title).contains(it) }
        }

        return when (candidates.size) {
            0 -> OmdbMatchResult.None
            1 -> OmdbMatchResult.Unique(candidates.first())
            else -> OmdbMatchResult.Ambiguous(candidates.take(MAX_CANDIDATES))
        }
    }

    /** Кандидат из результата поиска. */
    fun candidateOf(item: OmdbSearchItem): OmdbMatchCandidate = OmdbMatchCandidate(
        imdbId = item.imdbID,
        title = item.Title,
        year = com.sk.app.data.omdb.OmdbValues.year(item.Year),
        type = OmdbType.byCode(item.Type),
        posterUrl = com.sk.app.data.omdb.OmdbValues.text(item.Poster)
    )

    /**
     * Приведение названия к сравнимому виду.
     *
     * Убираются регистр, «ё», пробелы и знаки препинания: «В бой идут» и
     * «В БОЙ ИДУТ!» — одно и то же название.
     */
    fun normalize(value: String): String =
        value.trim()
            .lowercase(Locale.ROOT)
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")
            .trim()

    /** Максимум кандидатов, показываемых пользователю. */
    const val MAX_CANDIDATES = 8
}
