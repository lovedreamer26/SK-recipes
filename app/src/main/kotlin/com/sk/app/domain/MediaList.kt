package com.sk.app.domain

/** Пользовательская подборка произведений. */
data class MediaList(
    val id: String,
    val name: String,
    val description: String = "",
    /** Обложка: путь к файлу или адрес изображения TMDB. */
    val coverPath: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0,
    val isFavorite: Boolean = false
)

/** Кинофраншиза — коллекция TMDB. */
data class MediaFranchise(
    val id: Int,
    val name: String,
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val addedAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0
)

/** Прогресс подборки: сколько просмотрено из сколького. */
data class MediaListProgress(
    val total: Int = 0,
    val watched: Int = 0,
    val planned: Int = 0,
    val watching: Int = 0
) {
    /** Доля просмотренного в процентах. */
    val percent: Int get() = if (total == 0) 0 else (watched * 100 / total)

    /** Подпись для карточки подборки. */
    val label: String
        get() = when {
            total == 0 -> "пусто"
            watched == 0 -> "$total — запланировано"
            else -> "$watched из $total просмотрено"
        }
}

/** Расчёт прогресса подборки по её составу. */
object MediaListProgressCalculator {

    fun compute(titles: List<MediaTitle>): MediaListProgress = MediaListProgress(
        total = titles.size,
        watched = titles.count { it.status == MediaStatus.WATCHED },
        planned = titles.count { it.status == MediaStatus.PLANNED },
        watching = titles.count { it.status == MediaStatus.WATCHING }
    )
}
