package com.sk.app.domain

import kotlin.math.abs

/**
 * Итог сопоставления произведения с базой TMDB.
 */
sealed interface MediaMatchResult {

    /** Совпадений нет: карточка остаётся локальной. */
    data object None : MediaMatchResult

    /** Совпадение однозначное: карточка заполняется данными TMDB. */
    data class Unique(val work: MediaWork) : MediaMatchResult

    /** Совпадений несколько: пользователь выбирает сам. */
    data class Ambiguous(val candidates: List<MediaWork>) : MediaMatchResult
}

/**
 * Сопоставление произведения с базой TMDB.
 *
 * Сравниваются русское и оригинальное названия, год и тип. Год отбрасывает
 * одноимённые фильмы разных лет, тип — сериалы и фильмы с одинаковым
 * названием. Ничего не выдумывается: если подходящих произведений нет,
 * карточка остаётся такой, какой была.
 */
object MediaTmdbMatcher {

    /** Максимум кандидатов, которые предлагается выбрать вручную. */
    const val MAX_CANDIDATES = 8

    /** Допустимое расхождение по году. */
    private const val YEAR_TOLERANCE = 1

    /**
     * Сопоставление заготовки с найденными произведениями.
     *
     * @param draft произведение из импорта или ручного ввода.
     * @param works произведения, найденные в базе TMDB.
     */
    fun match(draft: MediaDraft, works: List<MediaWork>): MediaMatchResult {
        val titleKey = MediaNormalizer.normalize(draft.title)
        val originalKey = draft.originalTitle?.let { MediaNormalizer.normalize(it) }
            ?.takeIf { it.isNotEmpty() }
        if (titleKey.isEmpty() && originalKey.isNullOrEmpty()) return MediaMatchResult.None

        val matched = works.filter { work -> matches(draft, work, titleKey, originalKey) }
        return when (matched.size) {
            0 -> MediaMatchResult.None
            1 -> MediaMatchResult.Unique(matched.first())
            else -> MediaMatchResult.Ambiguous(matched.take(MAX_CANDIDATES))
        }
    }

    /** Подходит ли произведение из базы под заготовку. */
    private fun matches(
        draft: MediaDraft,
        work: MediaWork,
        titleKey: String,
        originalKey: String?
    ): Boolean {
        val workTitle = MediaNormalizer.normalize(work.title)
        val workOriginal = work.originalTitle?.let { MediaNormalizer.normalize(it) }
            ?.takeIf { it.isNotEmpty() }

        val sameName = (titleKey.isNotEmpty() && (titleKey == workTitle || titleKey == workOriginal)) ||
            (originalKey != null && (originalKey == workTitle || originalKey == workOriginal))
        if (!sameName) return false

        // Год: расхождение больше года — это другое произведение.
        val draftYear = draft.year
        val workYear = work.year
        if (draftYear != null && workYear != null && abs(draftYear - workYear) > YEAR_TOLERANCE) {
            return false
        }

        // Тип: «Другое» не ограничивает, остальные отсекают чужой тип.
        val expected = draft.type.toTmdbType()
        if (expected != null && work.tmdbType != expected) return false

        return true
    }
}

/** Тип произведения в TMDB для локального типа. */
fun MediaType.toTmdbType(): TmdbType? = when (this) {
    MediaType.MOVIE, MediaType.CARTOON -> TmdbType.MOVIE
    MediaType.SERIES, MediaType.ANIMATED_SERIES, MediaType.ANIME -> TmdbType.TV
    MediaType.OTHER -> null
}
