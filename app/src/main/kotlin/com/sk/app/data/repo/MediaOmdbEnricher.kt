package com.sk.app.data.repo

import com.sk.app.data.omdb.OmdbResult
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaOmdbMatcher
import com.sk.app.domain.MediaMatchResult
import com.sk.app.domain.OmdbMatchResult

/** Итог обогащения карточки данными базы кино. */
enum class MediaEnrichOutcome {
    /** Карточка заполнена: совпадение оказалось однозначным. */
    FILLED,

    /** Найдено несколько подходящих произведений — ждём выбора пользователя. */
    AMBIGUOUS,

    /** В базе нет подходящего произведения: карточка остаётся локальной. */
    NOT_FOUND,

    /** Ключ не задан: карточка остаётся локальной. */
    NO_KEY,

    /** База недоступна: карточка остаётся локальной. */
    UNAVAILABLE
}

/**
 * Обогащение карточек данными базы кино OMDb.
 *
 * После импорта рекомендаций приложение само ищет каждое произведение: при
 * однозначном совпадении карточка заполняется постером, описанием и
 * рейтингами; при неоднозначном — пользователю предлагается выбор; если
 * произведения нет, карточка остаётся локальной. Личные оценки и комментарии
 * при этом не перезаписываются.
 */
class MediaOmdbEnricher(
    private val media: MediaRepository,
    private val omdb: OmdbRepository
) {

    /**
     * Поиск произведения в базе кино и заполнение карточки.
     *
     * @param titleId идентификатор карточки в коллекции.
     * @param draft заготовка произведения.
     */
    suspend fun enrich(titleId: Long, draft: MediaDraft): MediaEnrichOutcome {
        if (!omdb.hasKey()) return MediaEnrichOutcome.NO_KEY

        val query = draft.originalTitle?.takeIf { it.isNotBlank() } ?: draft.title
        val found = when (val result = omdb.search(query)) {
            is OmdbResult.Ok -> result.value.items.map { MediaOmdbMatcher.candidateOf(it) }
            is OmdbResult.Err -> return MediaEnrichOutcome.UNAVAILABLE
        }
        if (found.isEmpty()) return MediaEnrichOutcome.NOT_FOUND

        return when (val match = MediaOmdbMatcher.match(draft, found)) {
            is OmdbMatchResult.None -> MediaEnrichOutcome.NOT_FOUND
            is OmdbMatchResult.Unique -> {
                val work = when (val result = omdb.details(match.candidate.imdbId)) {
                    is OmdbResult.Ok -> result.value
                    is OmdbResult.Err -> return MediaEnrichOutcome.UNAVAILABLE
                }
                media.linkToOmdb(titleId, work)
                MediaEnrichOutcome.FILLED
            }
            is OmdbMatchResult.Ambiguous -> {
                media.setOmdbMatchCandidates(titleId, match.candidates)
                MediaEnrichOutcome.AMBIGUOUS
            }
        }
    }
}
