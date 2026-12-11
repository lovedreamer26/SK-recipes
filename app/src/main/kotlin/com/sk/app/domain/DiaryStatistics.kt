package com.sk.app.domain

import com.sk.app.data.db.entity.WatchHistoryEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DiaryPeriod(val start: LocalDate? = null, val end: LocalDate? = null) {
    fun contains(date: LocalDate?): Boolean = if (date == null) start == null && end == null
        else (start == null || date >= start) && (end == null || date <= end)
}

data class DiaryGenre(val count: Int, val rating: Double?)

data class DiaryStatistics(
    val movies: Int,
    val series: Int,
    val total: Int,
    val rewatches: Int,
    val minutes: Long?,
    val rating: Double?,
    val genres: Map<String, DiaryGenre>,
    val ratings: Map<Int, Int>,
    val impressions: Map<String, Int>,
    val activity: Map<String, Int>,
    val best: List<MediaTitle>
)

fun Long.watchDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

fun calculateDiary(
    titles: List<MediaTitle>,
    history: List<WatchHistoryEntry>,
    period: DiaryPeriod,
    zone: ZoneId = ZoneId.systemDefault()
): DiaryStatistics {
    val index = titles.associateBy { it.id }
    val events = history.filter { it.mediaId in index && period.contains(it.watchedAt?.watchDate(zone)) }
    val unique = events.mapNotNull { index[it.mediaId] }.distinctBy { it.id }
    val lastDates = events.groupBy { it.mediaId }.mapValues { (_, rows) -> rows.mapNotNull { it.watchedAt }.maxOrNull() }
    fun mean(values: List<Int>) = values.takeIf { it.isNotEmpty() }?.average()
    val ratings = unique.mapNotNull { it.rating?.takeIf { rating -> rating in 1..10 } }
    val genres = unique.flatMap { title ->
        title.genres.map(GenreLocale::russian).filter(String::isNotBlank).distinct().map { it to title }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, rows) ->
        DiaryGenre(rows.size, mean(rows.mapNotNull { it.rating }))
    }
    val pattern = when {
        period.start == null || period.end == null -> "uuuu"
        period.start.plusDays(31) >= period.end -> "dd.MM"
        else -> "uuuu-MM"
    }
    val format = DateTimeFormatter.ofPattern(pattern)
    val activity = events.mapNotNull { it.watchedAt?.watchDate(zone) }.sorted()
        .groupingBy { it.format(format) }.eachCount()
    val knownTime = events.filter { index[it.mediaId]?.type == MediaType.MOVIE }
        .mapNotNull { it.durationMinutes?.takeIf { minutes -> minutes > 0 } }
    return DiaryStatistics(
        unique.count { it.type in setOf(MediaType.MOVIE, MediaType.CARTOON) },
        unique.count { it.type in setOf(MediaType.SERIES, MediaType.ANIME, MediaType.ANIMATED_SERIES) },
        events.size, events.count { it.isRewatch }, knownTime.takeIf { it.isNotEmpty() }?.sumOf { it.toLong() },
        mean(ratings), genres, ratings.groupingBy { it }.eachCount(),
        events.flatMap { it.impressions.distinct() }.groupingBy { it }.eachCount(), activity,
        unique.filter { it.rating != null }.sortedWith(compareByDescending<MediaTitle> { it.rating }
            .thenByDescending { lastDates[it.id] }).take(10)
    )
}
