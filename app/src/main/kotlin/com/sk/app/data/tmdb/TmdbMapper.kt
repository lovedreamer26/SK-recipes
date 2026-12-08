package com.sk.app.data.tmdb

import com.sk.app.domain.MediaEpisode
import com.sk.app.domain.MediaPerson
import com.sk.app.domain.MediaSeason
import com.sk.app.domain.MediaType
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType

/**
 * Перевод ответов TMDB в доменные модели приложения.
 *
 * Названия жанров у TMDB приходят уже переведёнными, но в поисковой выдаче
 * вместо них приходят только идентификаторы — для них есть своя таблица.
 */
object TmdbMapper {

    /** Русские названия жанров TMDB по идентификаторам. */
    val GENRE_NAMES: Map<Int, String> = mapOf(
        28 to "Боевик",
        12 to "Приключения",
        16 to "Анимация",
        35 to "Комедия",
        80 to "Криминал",
        99 to "Документальный",
        18 to "Драма",
        10751 to "Семейный",
        14 to "Фэнтези",
        36 to "История",
        27 to "Ужасы",
        10402 to "Музыка",
        9648 to "Детектив",
        10749 to "Мелодрама",
        878 to "Фантастика",
        10770 to "Телефильм",
        53 to "Триллер",
        10752 to "Военный",
        37 to "Вестерн"
    )

    /**
     * Тип произведения для коллекции.
     *
     * TMDB различает только фильмы и сериалы, поэтому «Аниме» и «Мультфильм»
     * определяются по жанру «Анимация» и языку оригинала.
     */
    fun mediaType(work: TmdbWork, tmdbType: TmdbType): MediaType {
        val animation = work.genres.any { it.name.equals("Анимация", ignoreCase = true) } ||
            work.genreIds.contains(16)
        val japanese = work.originalLanguage.equals("ja", ignoreCase = true)
        return when (tmdbType) {
            TmdbType.TV -> when {
                japanese -> MediaType.ANIME
                animation -> MediaType.ANIMATED_SERIES
                else -> MediaType.SERIES
            }
            TmdbType.MOVIE -> if (animation) MediaType.CARTOON else MediaType.MOVIE
        }
    }

    /** Жанры работы: из ответа или по идентификаторам. */
    fun genres(work: TmdbWork): List<String> {
        val named = work.genres.map { it.name.trim() }.filter { it.isNotEmpty() }
        if (named.isNotEmpty()) return named.distinct()
        return work.genreIds.mapNotNull { GENRE_NAMES[it] }.distinct()
    }

    /** Полная карточка произведения. */
    fun work(work: TmdbWork, tmdbType: TmdbType): MediaWork = MediaWork(
        tmdbId = work.id,
        tmdbType = tmdbType,
        title = work.displayTitle.ifBlank { work.displayOriginalTitle.orEmpty() },
        originalTitle = work.displayOriginalTitle,
        year = work.year,
        overview = work.overview.trim(),
        genres = genres(work),
        runtime = work.duration,
        voteAverage = work.voteAverage,
        voteCount = work.voteCount,
        posterPath = work.poster_path,
        backdropPath = work.backdrop_path,
        collectionId = work.belongsToCollection?.id,
        collectionName = work.belongsToCollection?.name,
        cast = work.credits?.cast.orEmpty()
            .filter { it.name.isNotBlank() }
            .sortedBy { it.order }
            .take(12)
            .map { MediaPerson(it.id, it.name, it.character.takeIf { c -> c.isNotBlank() }, it.profilePath) },
        director = work.credits?.crew?.firstOrNull { it.job.equals("Director", ignoreCase = true) }?.name,
        seasons = work.seasons
            .filter { it.seasonNumber > 0 }
            .map {
                MediaSeason(
                    number = it.seasonNumber,
                    name = it.name,
                    episodeCount = it.episodeCount,
                    airDate = it.airDate,
                    posterPath = it.posterPath,
                    overview = it.overview
                )
            },
        totalSeasons = work.numberOfSeasons,
        totalEpisodes = work.numberOfEpisodes,
        tmdbStatus = work.status?.takeIf { it.isNotBlank() },
        originalLanguage = work.originalLanguage,
        releaseDate = work.releaseDate.takeIf { it.isNotBlank() } ?: work.firstAirDate.takeIf { it.isNotBlank() },
        popularity = work.popularity,
        mediaType = mediaType(work, tmdbType)
    )

    /** Эпизоды сезона. */
    fun episodes(detail: TmdbSeasonDetail): List<MediaEpisode> = detail.episodes
        .sortedBy { it.episodeNumber }
        .map {
            MediaEpisode(
                seasonNumber = detail.seasonNumber,
                episodeNumber = it.episodeNumber,
                name = it.name,
                overview = it.overview,
                stillPath = it.stillPath,
                airDate = it.airDate,
                runtime = it.runtime
            )
        }
}
