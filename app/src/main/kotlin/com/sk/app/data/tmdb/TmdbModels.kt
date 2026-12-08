package com.sk.app.data.tmdb

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Модели ответов TMDB.
 *
 * Разбор написан вручную под реальный формат v3: поля, которых нет в ответе,
 * остаются пустыми, лишние поля игнорируются. Единый тип `TmdbWork` описывает
 * и фильм, и сериал, и элемент поисковой выдачи: у списков часть полей
 * приходит пустой, у карточек — полной.
 */
@Serializable
data class TmdbWork(
    val id: Int = 0,
    val title: String = "",
    @SerialName("original_title") val originalTitle: String? = null,
    val name: String = "",
    @SerialName("original_name") val originalName: String? = null,
    val overview: String = "",
    @SerialName("release_date") val releaseDate: String = "",
    @SerialName("first_air_date") val firstAirDate: String = "",
    @SerialName("last_air_date") val lastAirDate: String = "",
    val poster_path: String? = null,
    val backdrop_path: String? = null,
    val genres: List<TmdbGenre> = emptyList(),
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("vote_count") val voteCount: Int? = null,
    val popularity: Double? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    @SerialName("belongs_to_collection") val belongsToCollection: TmdbCollectionRef? = null,
    @SerialName("number_of_seasons") val numberOfSeasons: Int? = null,
    @SerialName("number_of_episodes") val numberOfEpisodes: Int? = null,
    val seasons: List<TmdbSeason> = emptyList(),
    val status: String? = null,
    val tagline: String? = null,
    val credits: TmdbCredits? = null
) {
    /** Название: у сериалов поле `name`, у фильмов — `title`. */
    val displayTitle: String
        get() = title.ifBlank { name }

    /** Оригинальное название с учётом обоих вариантов. */
    val displayOriginalTitle: String?
        get() = (originalTitle ?: originalName)?.takeIf { it.isNotBlank() }

    /** Год выпуска: сначала премьера сериала, потом год фильма. */
    val year: Int?
        get() = releaseDate.takeIf { it.isNotBlank() }?.take(4)?.toIntOrNull()
            ?: firstAirDate.takeIf { it.isNotBlank() }?.take(4)?.toIntOrNull()

    /** Продолжительность в минутах: у сериала берётся из длины эпизода. */
    val duration: Int?
        get() = runtime ?: episodeRunTime.firstOrNull()
}

/** Жанр с переводом названия. */
@Serializable
data class TmdbGenre(
    val id: Int = 0,
    val name: String = ""
)

/** Краткая ссылка на коллекцию (кинофраншизу). */
@Serializable
data class TmdbCollectionRef(
    val id: Int = 0,
    val name: String = "",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null
)

/** Полная коллекция — кинофраншиза. */
@Serializable
data class TmdbCollection(
    val id: Int = 0,
    val name: String = "",
    val overview: String = "",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val parts: List<TmdbWork> = emptyList()
)

/** Титры и роли. */
@Serializable
data class TmdbCredits(
    val cast: List<TmdbCastMember> = emptyList(),
    val crew: List<TmdbCrewMember> = emptyList()
)

@Serializable
data class TmdbCastMember(
    val id: Int = 0,
    val name: String = "",
    val character: String = "",
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("order") val order: Int = 0
)

@Serializable
data class TmdbCrewMember(
    val id: Int = 0,
    val name: String = "",
    val job: String = "",
    val department: String = ""
)

/** Сезон сериала — краткая карточка из списка сезонов. */
@Serializable
data class TmdbSeason(
    @SerialName("season_number") val seasonNumber: Int = 0,
    val name: String = "",
    val overview: String = "",
    @SerialName("episode_count") val episodeCount: Int? = null,
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null
)

/** Сезон с эпизодами — ответ `/tv/{id}/season/{n}`. */
@Serializable
data class TmdbSeasonDetail(
    @SerialName("season_number") val seasonNumber: Int = 0,
    val name: String = "",
    val overview: String = "",
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    val episodes: List<TmdbEpisode> = emptyList()
)

/** Эпизод. */
@Serializable
data class TmdbEpisode(
    @SerialName("episode_number") val episodeNumber: Int = 0,
    val name: String = "",
    val overview: String = "",
    @SerialName("still_path") val stillPath: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    val runtime: Int? = null,
    @SerialName("vote_average") val voteAverage: Double? = null
)

/** Страница результатов — общая для поиска, трендов и подборок. */
@Serializable
data class TmdbPage<T>(
    val page: Int = 1,
    val results: List<T> = emptyList(),
    @SerialName("total_pages") val totalPages: Int = 1,
    @SerialName("total_results") val totalResults: Int = 0
)

/** Ответ поиска по нескольким типам сразу. */
@Serializable
data class TmdbMultiPage(
    val page: Int = 1,
    val results: List<TmdbWork> = emptyList(),
    @SerialName("total_pages") val totalPages: Int = 1,
    @SerialName("total_results") val totalResults: Int = 0
)

/** Ответ поиска коллекций — кинофраншиз. */
@Serializable
data class TmdbCollectionPage(
    val page: Int = 1,
    val results: List<TmdbCollectionRef> = emptyList(),
    @SerialName("total_pages") val totalPages: Int = 1,
    @SerialName("total_results") val totalResults: Int = 0
)

/** Список жанров. */
@Serializable
data class TmdbGenreList(
    val genres: List<TmdbGenre> = emptyList()
)
