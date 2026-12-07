package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Домен коллекции «Что посмотреть?»: дубликаты, фильтры, сортировка,
 * статистика и экспорт.
 */
class MediaTest {

    private fun title(
        name: String,
        original: String? = null,
        type: MediaType = MediaType.MOVIE,
        year: Int? = null,
        genres: List<String> = emptyList(),
        status: MediaStatus = MediaStatus.PLANNED,
        rating: Int? = null,
        comment: String = "",
        season: Int? = null,
        episode: Int? = null,
        total: Int? = null,
        favorite: Boolean = false,
        addedAt: Long = 0,
        finishedAt: Long? = null
    ) = MediaTitle(
        id = name.hashCode().toLong(),
        title = name,
        originalTitle = original,
        type = type,
        year = year,
        genres = genres,
        status = status,
        rating = rating,
        comment = comment,
        currentSeason = season,
        currentEpisode = episode,
        totalEpisodes = total,
        isFavorite = favorite,
        addedAt = addedAt,
        finishedAt = finishedAt
    )

    // ------------------------------------------------------------- дубликаты

    @Test
    fun одинаковоеНазваниеСчитаетсяДубликатом() {
        val existing = listOf(title("Интерстеллар"))

        val found = MediaMatcher.findDuplicate(existing, MediaDraft(title = "интерстеллар"))

        assertNotNull(found)
        assertEquals(MediaDuplicate.Reason.TITLE, found?.reason)
    }

    @Test
    fun одинаковоеОригинальноеНазваниеСчитаетсяДубликатом() {
        val existing = listOf(title("Интерстеллар", original = "Interstellar"))

        val found = MediaMatcher.findDuplicate(
            existing,
            MediaDraft(title = "Звёздные войны", originalTitle = "interstellar")
        )

        assertNotNull(found)
        assertEquals(MediaDuplicate.Reason.ORIGINAL_TITLE, found?.reason)
    }

    @Test
    fun русскоеИОригинальноеНазваниеСвязываются() {
        val existing = listOf(title("Интерстеллар", original = "Interstellar"))

        val found = MediaMatcher.findDuplicate(existing, MediaDraft(title = "Interstellar"))

        assertNotNull(found)
        assertEquals(MediaDuplicate.Reason.CROSS_NAME, found?.reason)
    }

    @Test
    fun ёИеСчитаютсяОднимНазванием() {
        val existing = listOf(title("Ёлка"))

        val found = MediaMatcher.findDuplicate(existing, MediaDraft(title = "Елка"))

        assertNotNull(found)
    }

    @Test
    fun одинаковоеНазваниеСДругимГодомВсёРавноДубликат() {
        val existing = listOf(title("Довод", type = MediaType.MOVIE, year = 2019))

        val found = MediaMatcher.findDuplicate(
            existing,
            MediaDraft(title = "Довод", type = MediaType.SERIES, year = 2020)
        )

        // Решение пользователя: пропустить, дополнить или добавить отдельно.
        assertNotNull(found)
        assertEquals(MediaDuplicate.Reason.TITLE, found?.reason)
    }

    @Test
    fun другойГодИТипНеДубликат() {
        val existing = listOf(title("Довод", type = MediaType.MOVIE, year = 2019))

        val found = MediaMatcher.findDuplicate(
            existing,
            MediaDraft(title = "Престиж", type = MediaType.SERIES, year = 2020)
        )

        assertNull(found)
    }

    @Test
    fun разныеНазванияНеДубликат() {
        val existing = listOf(title("Довод", year = 2019))

        val found = MediaMatcher.findDuplicate(existing, MediaDraft(title = "Престиж", year = 2006))

        assertNull(found)
    }

    // ----------------------------------------------------- фильтры и сортировка

    @Test
    fun поискИдётПоОбоимНазваниям() {
        val titles = listOf(
            title("Интерстеллар", original = "Interstellar"),
            title("Престиж")
        )

        val byRussian = MediaCollection.apply(
            titles,
            MediaFilter(query = "интерстеллар"),
            MediaSort.NAME
        )
        val byOriginal = MediaCollection.apply(
            titles,
            MediaFilter(query = "interstellar"),
            MediaSort.NAME
        )

        assertEquals(1, byRussian.size)
        assertEquals(1, byOriginal.size)
        assertEquals("Интерстеллар", byOriginal.first().title)
    }

    @Test
    fun фильтрПоТипуЖанруГодуИОценке() {
        val titles = listOf(
            title("А", type = MediaType.MOVIE, year = 2010, genres = listOf("драма"), rating = 8),
            title("Б", type = MediaType.SERIES, year = 2020, genres = listOf("комедия"), rating = 5)
        )

        assertEquals(
            1,
            MediaCollection.apply(titles, MediaFilter(types = setOf(MediaType.MOVIE)), MediaSort.NAME).size
        )
        assertEquals(
            1,
            MediaCollection.apply(titles, MediaFilter(genres = setOf("комедия")), MediaSort.NAME).size
        )
        assertEquals(
            1,
            MediaCollection.apply(titles, MediaFilter(yearFrom = 2015), MediaSort.NAME).size
        )
        assertEquals(
            1,
            MediaCollection.apply(titles, MediaFilter(minRating = 7), MediaSort.NAME).size
        )
    }

    @Test
    fun фильтрТолькоИзбранное() {
        val titles = listOf(title("А", favorite = true), title("Б"))

        val filtered = MediaCollection.apply(titles, MediaFilter(favoriteOnly = true), MediaSort.NAME)

        assertEquals(1, filtered.size)
        assertEquals("А", filtered.first().title)
    }

    @Test
    fun сортировкаПоОценкеГодуИДате() {
        val titles = listOf(
            title("А", rating = 5, year = 2001, addedAt = 10),
            title("Б", rating = 9, year = 2020, addedAt = 20)
        )

        assertEquals(
            "А",
            MediaCollection.apply(titles, MediaFilter(), MediaSort.RATING).first().title
        )
        assertEquals(
            "Б",
            MediaCollection.apply(titles, MediaFilter(), MediaSort.RATING, ascending = false).first().title
        )
        assertEquals(
            "А",
            MediaCollection.apply(titles, MediaFilter(), MediaSort.YEAR).first().title
        )
        assertEquals(
            "Б",
            MediaCollection.apply(titles, MediaFilter(), MediaSort.ADDED, ascending = false).first().title
        )
    }

    @Test
    fun списокЖанровБезПовторов() {
        val titles = listOf(
            title("А", genres = listOf("Драма", "драма")),
            title("Б", genres = listOf("Триллер"))
        )

        assertEquals(listOf("Драма", "Триллер"), MediaCollection.allGenres(titles))
    }

    // ---------------------------------------------------------- прогресс и статус

    @Test
    fun прогрессПросмотраФормируется() {
        val withAll = title("А", season = 2, episode = 4, total = 10)
        val withPart = title("Б", season = 2, episode = 4)
        val withEpisodes = title("В", episode = 3, total = 12)
        val without = title("Г")

        assertEquals("сезон 2, серия 4 из 10", withAll.progressLabel)
        assertEquals("сезон 2, серия 4", withPart.progressLabel)
        assertEquals("серия 3 из 12", withEpisodes.progressLabel)
        assertEquals("", without.progressLabel)
    }

    @Test
    fun уТайтлаОдинСтатус() {
        val value = title("А")

        assertEquals(MediaStatus.PLANNED, value.status)
        assertFalse(value.hasProgress)
    }

    // -------------------------------------------------------------- статистика

    @Test
    fun статистикаСчитаетсяПоКоллекции() {
        val titles = listOf(
            title("А", type = MediaType.MOVIE, status = MediaStatus.WATCHED, rating = 10, genres = listOf("драма"), finishedAt = 1767225600000),
            title("Б", type = MediaType.SERIES, status = MediaStatus.WATCHED, rating = 8, genres = listOf("драма"), finishedAt = 1764547200000),
            title("В", type = MediaType.ANIME, status = MediaStatus.PLANNED, genres = listOf("аниме")),
            title("Г", status = MediaStatus.WATCHING, favorite = true)
        )

        val stats = MediaStatsCalculator.compute(titles)

        assertEquals(4, stats.total)
        assertEquals(2, stats.watched)
        assertEquals(1, stats.planned)
        assertEquals(1, stats.watching)
        assertEquals(1, stats.favorite)
        assertEquals(1, stats.watchedMovies)
        assertEquals(1, stats.watchedSeries)
        assertEquals(0, stats.watchedAnime)
        assertEquals(9.0, stats.averageRating!!, 0.001)
        assertEquals("драма", stats.topGenres.first().first)
        assertEquals(2, stats.topGenres.first().second)
        assertEquals(2, stats.completedByMonth.size)
    }

    @Test
    fun средняяОценкаПустаяБезОценок() {
        val stats = MediaStatsCalculator.compute(listOf(title("А")))

        assertNull(stats.averageRating)
    }

    // ----------------------------------------------------------------- экспорт

    @Test
    fun списокЭкспортируетсяЧитаемымТекстом() {
        val titles = listOf(
            title(
                "Интерстеллар",
                status = MediaStatus.WATCHED,
                rating = 10,
                comment = "понравилась атмосфера, музыка и космическая тематика"
            ),
            title("Престиж", status = MediaStatus.PLANNED),
            title("Тьма", status = MediaStatus.WATCHING, season = 2, episode = 4)
        )

        val text = MediaExport.renderList(titles, MediaExport.Options())

        assertTrue(text.contains("**Посмотрел:**"))
        assertTrue(text.contains("Интерстеллар — 10/10."))
        assertTrue(text.contains("Комментарий: понравилась атмосфера"))
        assertTrue(text.contains("**Хочу посмотреть:**"))
        assertTrue(text.contains("Престиж."))
        assertTrue(text.contains("**В процессе:**"))
        assertTrue(text.contains("Тьма — сезон 2, серия 4."))
    }

    @Test
    fun экспортУважаетВыбранныеРазделы() {
        val titles = listOf(
            title("А", status = MediaStatus.WATCHED, rating = 9, comment = "ок"),
            title("Б", status = MediaStatus.PLANNED)
        )

        val text = MediaExport.renderList(
            titles,
            MediaExport.Options(
                includeWatched = false,
                includePlanned = true,
                includeWatching = false,
                includeRatings = false,
                includeComments = false
            )
        )

        assertFalse(text.contains("А"))
        assertTrue(text.contains("Б"))
        assertFalse(text.contains("9/10"))
    }

    @Test
    fun промтДляChatGPTСодержитКоллекцию() {
        val titles = listOf(title("Интерстеллар", status = MediaStatus.WATCHED, rating = 10))

        val prompt = MediaExport.buildPrompt(titles, MediaExport.Options())

        assertTrue(prompt.contains("Интерстеллар"))
        assertTrue(prompt.contains("Что мне посмотреть"))
    }
}
