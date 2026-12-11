package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Произведение в коллекции «Что посмотреть?».
 *
 * Статус хранится кодом (`watched | planned | watching`) — так же, как
 * в схеме импорта и в резервной копии.
 */
@Entity(
    tableName = "media_titles",
    indices = [
        Index("title"),
        Index("status"),
        Index("year"),
        Index("addedAt"),
        Index("tmdbId"),
        Index("imdbId")
    ]
)
data class MediaTitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Название — единственное обязательное поле. */
    val title: String,
    /** Оригинальное название, если отличается. */
    val originalTitle: String? = null,
    /** movie | series | anime | cartoon | animated_series | other */
    val type: String = "other",
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String = "",
    /** Почему произведение рекомендовано — из ответа ChatGPT. */
    val reason: String = "",
    /** watched | planned | watching | deferred | dropped */
    val status: String = "planned",
    /** Личная оценка от 1 до 10. */
    val rating: Int? = null,
    val comment: String = "",
    val currentSeason: Int? = null,
    val currentEpisode: Int? = null,
    val totalEpisodes: Int? = null,
    val posterPath: String? = null,
    val isFavorite: Boolean = false,
    val addedAt: Long = 0,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val updatedAt: Long = 0,
    /** Идентификатор TMDB: при его наличии карточка связана с базой. */
    val tmdbId: Int? = null,
    /** movie | tv — тип произведения в TMDB. */
    val tmdbType: String? = null,
    /** Фоновое изображение. */
    val backdropPath: String? = null,
    /** Путь постера в базе TMDB: нужен, чтобы скачать картинку заново. */
    val tmdbPosterPath: String? = null,
    /** Внешний рейтинг TMDB. */
    val voteAverage: Double? = null,
    /** Число оценок TMDB. */
    val voteCount: Int? = null,
    /** Продолжительность, минут. */
    val runtime: Int? = null,
    /** Оригинальный язык. */
    val originalLanguage: String? = null,
    /** Статус произведения по данным TMDB («Завершён», «В эфире»). */
    val tmdbStatus: String? = null,
    /** Кинофраншиза: идентификатор коллекции TMDB. */
    val collectionId: Int? = null,
    /** Кинофраншиза: название коллекции TMDB. */
    val collectionName: String? = null,
    /** Когда карточка последний раз сверялась с TMDB. */
    val lastSyncedAt: Long? = null,
    /** Кандидаты TMDB, если при импорте совпадение оказалось неоднозначным. */
    val matchCandidates: String? = null,
    /** Идентификатор IMDb — основной внешний идентификатор произведения. */
    val imdbId: String? = null,
    /** Рейтинг IMDb, например 9.0. */
    val imdbRating: Double? = null,
    /** Число голосов IMDb: в OMDb приходит строкой с запятыми. */
    val imdbVotes: String? = null,
    /** Оценка Metacritic. */
    val metascore: String? = null,
    /** Оценка Rotten Tomatoes. */
    val rottenTomatoes: String? = null,
    /** Возрастной рейтинг, например «PG-13». */
    val rated: String? = null,
    /** Дата выхода в исходном виде. */
    val released: String? = null,
    /** Режиссёр. */
    val director: String? = null,
    /** Актёрский состав одной строкой. */
    val actors: String? = null,
    /** Ссылка на страницу IMDb. */
    val imdbUrl: String? = null,
    /** Адрес постера в OMDb: нужен, чтобы скачать картинку заново. */
    val omdbPosterUrl: String? = null,
    /** Тип произведения в OMDb: movie | series. */
    val omdbType: String? = null,
    /** Когда карточка последний раз сверялась с OMDb. */
    val omdbSyncedAt: Long? = null,
    /** Кандидаты OMDb, если при импорте совпадение оказалось неоднозначным. */
    val omdbCandidates: String? = null,
    val preferenceTier: String? = null,
    val mediaCategory: String? = null,
    val importedRewatchCount: Int? = null
)
