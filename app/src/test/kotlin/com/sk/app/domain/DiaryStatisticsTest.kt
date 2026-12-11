package com.sk.app.domain

import com.sk.app.data.db.entity.WatchHistoryEntry
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DiaryStatisticsTest {
    @Test fun rangesDistinguishTitlesEventsAndUnknownDates() {
        val titles = listOf(MediaTitle(id = 1, title = "Фильм", type = MediaType.MOVIE, rating = 8, genres = listOf("Action")),
            MediaTitle(id = 2, title = "Сериал", type = MediaType.SERIES, genres = listOf("Action")))
        val date = LocalDate.of(2026, 12, 11)
        val epoch = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val rows = listOf(
            WatchHistoryEntry(mediaId = 1, watchedAt = epoch, isRewatch = false, durationMinutes = 90, impressions = listOf("Атмосферный")),
            WatchHistoryEntry(mediaId = 1, watchedAt = epoch, isRewatch = true, durationMinutes = 90, impressions = listOf("Атмосферный")),
            WatchHistoryEntry(mediaId = 2, watchedAt = null, isRewatch = false, durationMinutes = 99999)
        )
        val all = calculateDiary(titles, rows, DiaryPeriod(), ZoneOffset.UTC)
        assertEquals(1, all.movies)
        assertEquals(1, all.series)
        assertEquals(3, all.total)
        assertEquals(1, all.rewatches)
        assertEquals(180L, all.minutes)
        assertEquals(8.0, all.rating)
        assertEquals(DiaryGenre(2, 8.0), all.genres["Боевик"])
        assertEquals(mapOf("Атмосферный" to 2), all.impressions)
        assertEquals(2, calculateDiary(titles, rows, DiaryPeriod(date, date), ZoneOffset.UTC).total)
    }

    @Test fun shareLinksMatchOnlyTheRealPlatform() {
        assertEquals(12, MoviePlatforms.all.size)
        val url = MoviePlatforms.url("Die Hard https://www.imdb.com/title/tt0095016/?a=b")!!
        assertEquals("Die Hard", MoviePlatforms.sharedTitle("Die Hard $url"))
        assertEquals("tt0095016", MoviePlatforms.imdbId(url))
        assertNull(MoviePlatforms.url("https://imdb.com.example.org/title/tt0095016/"))
        assertNull(MoviePlatforms.url("https://imdb.com@attacker.example/title/tt0095016/"))
    }
}
