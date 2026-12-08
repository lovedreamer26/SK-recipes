package com.sk.app.domain

/**
 * Тип произведения в базе TMDB.
 *
 * TMDB различает только фильмы и сериалы; остальные различия («Аниме»,
 * «Мультфильм») приложение выводит само из жанров и языка оригинала.
 */
enum class TmdbType(val code: String, val title: String) {
    MOVIE("movie", "Фильм"),
    TV("tv", "Сериал");

    companion object {
        fun byCode(code: String?): TmdbType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: MOVIE
    }
}

/**
 * Произведение по данным TMDB.
 *
 * Это «карточка из интернета»: она может быть показана до того, как
 * пользователь добавит произведение в свою коллекцию.
 */
data class MediaWork(
    val tmdbId: Int,
    val tmdbType: TmdbType,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String = "",
    val genres: List<String> = emptyList(),
    val runtime: Int? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val collectionId: Int? = null,
    val collectionName: String? = null,
    val cast: List<MediaPerson> = emptyList(),
    val director: String? = null,
    val seasons: List<MediaSeason> = emptyList(),
    val totalSeasons: Int? = null,
    val totalEpisodes: Int? = null,
    val tmdbStatus: String? = null,
    val originalLanguage: String? = null,
    val releaseDate: String? = null,
    val popularity: Double? = null,
    /** Тип для коллекции — выводится из жанров и языка. */
    val mediaType: MediaType = MediaType.MOVIE
) {
    /** Длительность в минутах для показа в подписи. */
    val durationLabel: String?
        get() = runtime?.let { if (it >= 60) "${it / 60} ч ${it % 60} мин" else "$it мин" }

    /** Подпись рейтинга: «7.8 · 1240 оценок». */
    val ratingLabel: String?
        get() {
            val average = voteAverage ?: return null
            val base = String.format(java.util.Locale.ROOT, "%.1f", average)
            return if (voteCount != null && voteCount > 0) "$base · $voteCount оценок" else base
        }
}

/** Актёр или режиссёр. */
data class MediaPerson(
    val id: Int,
    val name: String,
    /** Роль в фильме. */
    val character: String? = null,
    val profilePath: String? = null
)

/** Сезон сериала. */
data class MediaSeason(
    val number: Int,
    val name: String = "",
    val episodeCount: Int? = null,
    val airDate: String? = null,
    val posterPath: String? = null,
    val overview: String = ""
)

/** Эпизод сериала. */
data class MediaEpisode(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val name: String = "",
    val overview: String = "",
    val stillPath: String? = null,
    val airDate: String? = null,
    val runtime: Int? = null
)

/**
 * Кандидат TMDB для неоднозначного совпадения.
 *
 * Когда при импорте рекомендации в базе находится несколько подходящих
 * произведений, они сохраняются, чтобы пользователь мог выбрать нужное
 * позже — из карточки.
 */
data class MediaMatchCandidate(
    val tmdbId: Int,
    val tmdbType: TmdbType,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val posterPath: String? = null
)
