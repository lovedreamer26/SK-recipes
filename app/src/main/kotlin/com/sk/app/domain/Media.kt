package com.sk.app.domain

import java.util.Locale

/**
 * Тип произведения в коллекции «Что посмотреть?».
 *
 * Коды совпадают со значениями в JSON-схеме импорта `sk-media`.
 */
enum class MediaType(val code: String, val title: String) {
    MOVIE("movie", "Фильм"),
    SERIES("series", "Сериал"),
    ANIME("anime", "Аниме"),
    CARTOON("cartoon", "Мультфильм"),
    ANIMATED_SERIES("animated_series", "Мультсериал"),
    OTHER("other", "Другое");

    companion object {
        /** Неизвестный или отсутствующий код трактуется как «Другое». */
        fun byCode(code: String?): MediaType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: OTHER
    }
}

/**
 * Статус просмотра. Тайтл находится ровно в одном статусе, поэтому
 * перенос между статусами — это обычное изменение одного поля.
 */
enum class MediaStatus(val code: String, val title: String) {
    WATCHED("watched", "Посмотрел"),
    PLANNED("planned", "Хочу посмотреть"),
    WATCHING("watching", "В процессе"),
    DEFERRED("deferred", "Отложено"),
    DROPPED("dropped", "Брошено");

    companion object {
        fun byCode(code: String?): MediaStatus =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: PLANNED
    }
}

/** Сортировка коллекции. */
enum class MediaSort(val title: String) {
    NAME("По названию"),
    ADDED("По дате добавления"),
    FINISHED("По дате завершения"),
    RATING("По личной оценке"),
    IMDB_RATING("По рейтингу IMDb"),
    YEAR("По году выпуска"),
    PRIORITY("По приоритету")
}

/** Тайтл коллекции — доменная модель, независимая от базы данных. */
data class MediaTitle(
    val id: Long = 0,
    val title: String,
    val originalTitle: String? = null,
    val type: MediaType = MediaType.OTHER,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String = "",
    /** Почему произведение рекомендовано — из ответа ChatGPT. */
    val reason: String = "",
    val status: MediaStatus = MediaStatus.PLANNED,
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
    /** Идентификатор TMDB, если карточка связана с базой. */
    val tmdbId: Int? = null,
    /** Тип произведения в TMDB. */
    val tmdbType: TmdbType? = null,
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
    /** Статус произведения по данным TMDB. */
    val tmdbStatus: String? = null,
    /** Кинофраншиза: идентификатор коллекции TMDB. */
    val collectionId: Int? = null,
    /** Кинофраншиза: название коллекции TMDB. */
    val collectionName: String? = null,
    /** Когда карточка последний раз сверялась с TMDB. */
    val lastSyncedAt: Long? = null,
    /** Кандидаты TMDB при неоднозначном совпадении. */
    val matchCandidates: List<MediaMatchCandidate> = emptyList(),
    /** Идентификатор IMDb — основной внешний идентификатор произведения. */
    val imdbId: String? = null,
    /** Рейтинг IMDb — главный рейтинг карточки. */
    val imdbRating: Double? = null,
    /** Число голосов IMDb. */
    val imdbVotes: String? = null,
    /** Оценка Metacritic. */
    val metascore: String? = null,
    /** Оценка Rotten Tomatoes. */
    val rottenTomatoes: String? = null,
    /** Возрастной рейтинг. */
    val rated: String? = null,
    /** Дата выхода. */
    val released: String? = null,
    /** Режиссёр. */
    val director: String? = null,
    /** Актёрский состав одной строкой. */
    val actors: String? = null,
    /** Ссылка на страницу IMDb. */
    val imdbUrl: String? = null,
    /** Адрес постера в OMDb. */
    val omdbPosterUrl: String? = null,
    /** Тип произведения в OMDb: movie | series. */
    val omdbType: OmdbType? = null,
    /** Когда карточка последний раз сверялась с OMDb. */
    val omdbSyncedAt: Long? = null,
    /** Кандидаты OMDb при неоднозначном совпадении. */
    val watchPriority: Int = 0,
    val omdbCandidates: List<OmdbMatchCandidate> = emptyList(),
    val preferenceTier: PreferenceTier? = null,
    val mediaCategory: MediaCategory? = null,
    val importedRewatchCount: Int? = null
) {
    /** Связана ли карточка с базой TMDB. */
    val hasTmdb: Boolean get() = tmdbId != null

    /** Связана ли карточка с базой кино OMDb. */
    val hasOmdb: Boolean get() = imdbId != null
    val category: MediaCategory get() = mediaCategory ?: MediaCategory.from(type)

    /** Подпись внешнего рейтинга. */
    val externalRatingLabel: String?
        get() {
            val average = voteAverage ?: return null
            val base = String.format(Locale.ROOT, "%.1f", average)
            return if (voteCount != null && voteCount > 0) "$base · $voteCount оценок" else base
        }
    /** Короткая подпись прогресса: «сезон 2, серия 4». */
    val progressLabel: String
        get() {
            val season = currentSeason
            val episode = currentEpisode
            val total = totalEpisodes
            return when {
                season != null && episode != null && total != null -> "сезон $season, серия $episode из $total"
                season != null && episode != null -> "сезон $season, серия $episode"
                episode != null && total != null -> "серия $episode из $total"
                episode != null -> "серия $episode"
                else -> ""
            }
        }

    /** Есть ли незавершённый прогресс просмотра. */
    val hasProgress: Boolean
        get() = currentSeason != null || currentEpisode != null
}

/** Заготовка тайтла — то, что приходит из импорта или создаётся вручную. */
data class MediaDraft(
    val title: String,
    val originalTitle: String? = null,
    val type: MediaType = MediaType.OTHER,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String = "",
    val reason: String = "",
    val rating: Int? = null,
    val status: MediaStatus = MediaStatus.PLANNED
)

/** Нормализация названий — та же логика, что у продуктов. */
object MediaNormalizer {

    /** Регистр, «ё»/«е», лишние пробелы и пунктуация. */
    fun normalize(text: String): String = text
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace('Ё', 'Е')
        .replace("[^\\p{L}\\p{Nd}]".toRegex(), " ")
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ")
}

/** Совпадение с уже имеющимся тайтлом. */
data class MediaDuplicate(
    val existing: MediaTitle,
    val reason: Reason
) {
    enum class Reason(val title: String) {
        TITLE("Такое название уже есть в коллекции"),
        ORIGINAL_TITLE("Такое оригинальное название уже есть"),
        CROSS_NAME("Название совпадает с оригинальным названием другого тайтла"),
        YEAR_AND_TYPE("Уже есть произведение того же года и типа")
    }
}

/**
 * Поиск дубликатов.
 *
 * Русское и оригинальное названия одного произведения могут отличаться,
 * поэтому сверяются оба, а также связка «год + тип» для случаев,
 * когда одно из названий совпадает лишь приблизительно.
 */
object MediaMatcher {

    /** Ищет вероятный дубликат среди имеющихся тайтлов. */
    fun findDuplicate(existing: List<MediaTitle>, candidate: MediaDraft): MediaDuplicate? {
        if (candidate.title.isBlank()) return null
        val titleKey = MediaNormalizer.normalize(candidate.title)
        val originalKey = candidate.originalTitle?.let { MediaNormalizer.normalize(it) }
            ?.takeIf { it.isNotBlank() }

        existing.forEach { item ->
            val itemTitle = MediaNormalizer.normalize(item.title)
            val itemOriginal = item.originalTitle?.let { MediaNormalizer.normalize(it) }
                ?.takeIf { it.isNotBlank() }

            if (titleKey.isNotEmpty() && titleKey == itemTitle) {
                return MediaDuplicate(item, MediaDuplicate.Reason.TITLE)
            }
            if (originalKey != null && originalKey == itemOriginal) {
                return MediaDuplicate(item, MediaDuplicate.Reason.ORIGINAL_TITLE)
            }
            // Русское название одного произведения = оригинальное название другого.
            if (titleKey.isNotEmpty() && titleKey == itemOriginal) {
                return MediaDuplicate(item, MediaDuplicate.Reason.CROSS_NAME)
            }
            if (originalKey != null && originalKey == itemTitle) {
                return MediaDuplicate(item, MediaDuplicate.Reason.CROSS_NAME)
            }
            // Один год и один тип — вероятный дубль, если названия похожи.
            if (candidate.year != null && candidate.year == item.year &&
                candidate.type == item.type && similarTitles(titleKey, itemTitle)
            ) {
                return MediaDuplicate(item, MediaDuplicate.Reason.YEAR_AND_TYPE)
            }
        }
        return null
    }

    /** Совпадение всех значимых слов названия. */
    private fun similarTitles(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val ta = a.split(' ').filter { it.length > 1 }.toSet()
        val tb = b.split(' ').filter { it.length > 1 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val overlap = ta.intersect(tb).size
        return overlap > 0 && overlap * 2 >= minOf(ta.size, tb.size)
    }
}

/** Фильтры коллекции. */
data class MediaFilter(
    val query: String = "",
    val types: Set<MediaType> = emptySet(),
    val genres: Set<String> = emptySet(),
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val minRating: Int? = null,
    val favoriteOnly: Boolean = false
)

/**
 * Отбор и сортировка коллекции.
 *
 * Списки небольшие, поэтому фильтрация выполняется в памяти — так же,
 * как это сделано для рецептов и продуктов.
 */
object MediaCollection {

    /** Все жанры коллекции — по алфавиту, без повторов. */
    fun allGenres(titles: List<MediaTitle>): List<String> = titles
        .flatMap { it.genres }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .sortedBy { it.lowercase(Locale.ROOT) }

    /** Все годы выпуска — по убыванию. */
    fun allYears(titles: List<MediaTitle>): List<Int> = titles
        .mapNotNull { it.year }
        .distinct()
        .sortedDescending()

    /** Применение фильтра и сортировки. */
    fun apply(
        titles: List<MediaTitle>,
        filter: MediaFilter,
        sort: MediaSort,
        ascending: Boolean = true
    ): List<MediaTitle> {
        val needle = MediaNormalizer.normalize(filter.query)
        val filtered = titles.filter { title ->
            val matchesQuery = needle.isEmpty() ||
                MediaNormalizer.normalize(title.title).contains(needle) ||
                title.originalTitle?.let { MediaNormalizer.normalize(it).contains(needle) } == true ||
                title.genres.any { MediaNormalizer.normalize(it).contains(needle) }
            val matchesType = filter.types.isEmpty() || title.type in filter.types
            val matchesGenre = filter.genres.isEmpty() || title.genres.any { genre ->
                filter.genres.any { it.equals(genre, ignoreCase = true) }
            }
            val matchesFrom = filter.yearFrom == null || (title.year != null && title.year >= filter.yearFrom)
            val matchesTo = filter.yearTo == null || (title.year != null && title.year <= filter.yearTo)
            val matchesRating = filter.minRating == null || (title.rating ?: 0) >= filter.minRating
            val matchesFavorite = !filter.favoriteOnly || title.isFavorite
            matchesQuery && matchesType && matchesGenre && matchesFrom && matchesTo &&
                matchesRating && matchesFavorite
        }

        val comparator: Comparator<MediaTitle> = when (sort) {
            MediaSort.PRIORITY -> compareBy { -it.watchPriority }
            MediaSort.NAME -> compareBy { it.title.lowercase(Locale.ROOT) }
            MediaSort.ADDED -> compareBy { it.addedAt }
            MediaSort.FINISHED -> compareBy { it.finishedAt ?: 0L }
            MediaSort.RATING -> compareBy { it.rating ?: 0 }
            MediaSort.IMDB_RATING -> compareBy { it.imdbRating ?: 0.0 }
            MediaSort.YEAR -> compareBy { it.year ?: 0 }
        }
        val directed = if (ascending) comparator else comparator.reversed()
        return filtered.sortedWith(directed)
    }
}

/** Статистика коллекции. */
data class MediaStats(
    val total: Int = 0,
    val watched: Int = 0,
    val planned: Int = 0,
    val watching: Int = 0,
    val favorite: Int = 0,
    val watchedMovies: Int = 0,
    val watchedSeries: Int = 0,
    val watchedAnime: Int = 0,
    val averageRating: Double? = null,
    val topGenres: List<Pair<String, Int>> = emptyList(),
    val completedByMonth: List<Pair<String, Int>> = emptyList(),
    /** Отложенные произведения. */
    val deferred: Int = 0,
    /** Брошенные произведения. */
    val dropped: Int = 0,
    /** Произведения, связанные с базой TMDB. */
    val linked: Int = 0
)

/** Расчёт статистики по локальной базе. */
object MediaStatsCalculator {

    private val MONTHS = listOf(
        "январь", "февраль", "март", "апрель", "май", "июнь",
        "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
    )

    fun compute(titles: List<MediaTitle>, now: Long = System.currentTimeMillis()): MediaStats {
        val watched = titles.filter { it.status == MediaStatus.WATCHED }
        val ratings = watched.mapNotNull { it.rating }
        val average = if (ratings.isEmpty()) null else ratings.sum().toDouble() / ratings.size

        val genres = titles
            .flatMap { it.genres }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it.lowercase(Locale.ROOT) }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(5)
            .map { entry -> entry.key to entry.value }

        val months = watched
            .mapNotNull { it.finishedAt }
            .groupingBy { monthKey(it, now) }
            .eachCount()
            .toSortedMap()
            .map { it.key to it.value }

        return MediaStats(
            total = titles.size,
            watched = watched.size,
            planned = titles.count { it.status == MediaStatus.PLANNED },
            watching = titles.count { it.status == MediaStatus.WATCHING },
            favorite = titles.count { it.isFavorite },
            watchedMovies = watched.count { it.type == MediaType.MOVIE },
            watchedSeries = watched.count { it.type == MediaType.SERIES },
            watchedAnime = watched.count { it.type == MediaType.ANIME },
            averageRating = average,
            topGenres = genres,
            completedByMonth = months,
            deferred = titles.count { it.status == MediaStatus.DEFERRED },
            dropped = titles.count { it.status == MediaStatus.DROPPED },
            linked = titles.count { it.hasTmdb }
        )
    }

    /** Ключ месяца: «2026-12». */
    private fun monthKey(time: Long, now: Long): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = time
        val year = calendar.get(java.util.Calendar.YEAR)
        val month = calendar.get(java.util.Calendar.MONTH)
        return "$year-${(month + 1).toString().padStart(2, '0')}"
    }

    /** Название месяца по ключу «2026-12». */
    fun monthTitle(key: String): String {
        val parts = key.split('-')
        if (parts.size != 2) return key
        val month = parts[1].toIntOrNull() ?: return key
        return "${MONTHS.getOrElse(month - 1) { key }} ${parts[0]}"
    }
}
