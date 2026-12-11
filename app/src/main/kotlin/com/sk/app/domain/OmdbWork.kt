package com.sk.app.domain

/**
 * Тип произведения по данным OMDb.
 *
 * OMDb различает только два типа — фильм и сериал. Аниме, мультфильмы и
 * мультсериалы в базе лежат среди фильмов и сериалов, поэтому отдельной
 * классификации для них нет и не выдумывается.
 */
enum class OmdbType(val code: String, val title: String) {
    MOVIE("movie", "Фильм"),
    SERIES("series", "Сериал");

    companion object {
        /** Неизвестный код трактуется как фильм — так чаще ошибаются в разметке. */
        fun byCode(code: String?): OmdbType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: MOVIE
    }
}

/**
 * Произведение из базы OMDb.
 *
 * Это внешние данные: личные оценки и комментарии пользователя хранятся
 * отдельно, в карточке коллекции. Всё, чего нет в ответе OMDb, остаётся null,
 * а не выдумывается.
 */
data class OmdbWork(
    /** Идентификатор IMDb — основной внешний идентификатор произведения. */
    val imdbId: String,
    val title: String,
    val year: Int? = null,
    val type: OmdbType = OmdbType.MOVIE,
    /** Рейтинг IMDb, например 9.0. */
    val imdbRating: Double? = null,
    /** Число голосов IMDb: в OMDb приходит строкой с запятыми. */
    val imdbVotes: String? = null,
    /** Оценка Metacritic, например "84". */
    val metascore: String? = null,
    /** Оценка Rotten Tomatoes, например "94%". */
    val rottenTomatoes: String? = null,
    /** Возрастной рейтинг, например "PG-13". */
    val rated: String? = null,
    /** Дата выхода в исходном виде, например "18 Jul 2008". */
    val released: String? = null,
    /** Продолжительность в минутах. */
    val runtimeMinutes: Int? = null,
    /** Продолжительность в исходном виде, например "152 min". */
    val runtimeText: String? = null,
    val genres: List<String> = emptyList(),
    val director: String? = null,
    /** Актёрский состав одной строкой, как отдаёт OMDb. */
    val actors: String? = null,
    /** Сюжет — полный текст, если запрошен `plot=full`. */
    val plot: String = "",
    /** Адрес постера в OMDb. */
    val posterUrl: String? = null,
    /** Ссылка на страницу IMDb. */
    val imdbUrl: String? = null,
    /** Число сезонов — только для сериалов. */
    val totalSeasons: Int? = null,
    /** Число серий — только для сериалов. */
    val totalEpisodes: Int? = null,
    val titleRu: String? = null,
    val summaryRu: String? = null
) {
    /** Есть ли рейтинг IMDb — главный рейтинг карточки. */
    val hasImdbRating: Boolean get() = imdbRating != null
}
