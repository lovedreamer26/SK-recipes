package com.sk.app.data.repo

import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaMatchCandidate
import com.sk.app.domain.MediaMatchResult
import com.sk.app.domain.MediaTmdbMatcher
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import com.sk.app.data.tmdb.TmdbResult

/**
 * Обогащение карточек данными TMDB.
 *
 * Связь с TMDB отключена в интерфейсе, но сам модуль и данные в базе
 * сохранены: удалять их нельзя, пока не подтверждена сохранность данных.
 * Итог обогащения — общий с базой кино OMDb (`MediaEnrichOutcome`).
 */
class MediaTmdbEnricher(
    private val media: MediaRepository,
    private val tmdb: TmdbRepository
) {

    /**
     * Поиск произведения в базе и заполнение карточки.
     *
     * @param titleId идентификатор карточки в коллекции.
     * @param draft заготовка произведения.
     */
    suspend fun enrich(titleId: Long, draft: MediaDraft): MediaEnrichOutcome {
        if (!tmdb.hasKey()) return MediaEnrichOutcome.NO_KEY

        val type = when (draft.type) {
            com.sk.app.domain.MediaType.MOVIE -> TmdbType.MOVIE
            com.sk.app.domain.MediaType.CARTOON -> TmdbType.MOVIE
            com.sk.app.domain.MediaType.SERIES,
            com.sk.app.domain.MediaType.ANIMATED_SERIES,
            com.sk.app.domain.MediaType.ANIME -> TmdbType.TV
            com.sk.app.domain.MediaType.OTHER -> null
        }

        val found = when (val result = tmdb.search(draft.title, type)) {
            is TmdbResult.Ok -> result.value
            is TmdbResult.Err -> return MediaEnrichOutcome.UNAVAILABLE
        }
        if (found.isEmpty()) return MediaEnrichOutcome.NOT_FOUND

        return when (val match = MediaTmdbMatcher.match(draft, found)) {
            is MediaMatchResult.None -> MediaEnrichOutcome.NOT_FOUND
            is MediaMatchResult.Unique -> {
                media.linkToWork(titleId, match.work)
                MediaEnrichOutcome.FILLED
            }
            is MediaMatchResult.Ambiguous -> {
                media.setMatchCandidates(
                    titleId,
                    match.candidates.map { it.toCandidate() }
                )
                MediaEnrichOutcome.AMBIGUOUS
            }
        }
    }

    /** Кандидат для выбора пользователем. */
    private fun MediaWork.toCandidate(): MediaMatchCandidate = MediaMatchCandidate(
        tmdbId = tmdbId,
        tmdbType = tmdbType,
        title = title,
        originalTitle = originalTitle,
        year = year,
        posterPath = posterPath
    )
}
