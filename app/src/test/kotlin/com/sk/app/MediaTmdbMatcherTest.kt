package com.sk.app

import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaMatchResult
import com.sk.app.domain.MediaTmdbMatcher
import com.sk.app.domain.MediaType
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Сопоставление произведения с базой TMDB при импорте рекомендаций.
 *
 * Однозначное совпадение заполняет карточку, неоднозначное — предлагает
 * выбор, отсутствие — оставляет карточку локальной.
 */
class MediaTmdbMatcherTest {

    private fun work(
        id: Int,
        title: String,
        originalTitle: String? = null,
        year: Int? = null,
        type: TmdbType = TmdbType.MOVIE
    ) = MediaWork(
        tmdbId = id,
        tmdbType = type,
        title = title,
        originalTitle = originalTitle,
        year = year,
        mediaType = if (type == TmdbType.TV) MediaType.SERIES else MediaType.MOVIE
    )

    @Test
    fun однозначноеСовпадениеОпределяется() {
        val draft = MediaDraft(title = "Интерстеллар", type = MediaType.MOVIE, year = 2014)
        val found = listOf(
            work(157336, "Интерстеллар", "Interstellar", 2014),
            work(1, "Дюна", "Dune", 2021)
        )

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.Unique)
        assertEquals(157336, (result as MediaMatchResult.Unique).work.tmdbId)
    }

    @Test
    fun совпадениеПоОригинальномуНазванию() {
        val draft = MediaDraft(title = "Начало", type = MediaType.MOVIE, year = 2010)
        val found = listOf(work(27205, "Начало", "Inception", 2010))

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.Unique)
    }

    @Test
    fun несколькоСовпаденийТребуютВыбора() {
        val draft = MediaDraft(title = "Гранд Будапешт", type = MediaType.MOVIE, year = 2014)
        val found = listOf(
            work(1, "Гранд Будапешт", "The Grand Budapest Hotel", 2014),
            work(2, "Гранд Будапешт", "Grand Budapest", 2014)
        )

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.Ambiguous)
        assertEquals(2, (result as MediaMatchResult.Ambiguous).candidates.size)
    }

    @Test
    fun произведенияДругогоГодаОтбрасываются() {
        val draft = MediaDraft(title = "Гранд Будапешт", type = MediaType.MOVIE, year = 2014)
        val found = listOf(work(2, "Гранд Будапешт", "Grand Budapest", 1990))

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.None)
    }

    @Test
    fun сериалНеСовпадаетСФильмом() {
        val draft = MediaDraft(title = "Время", type = MediaType.SERIES, year = 2020)
        val found = listOf(work(3, "Время", "Time", 2020, TmdbType.MOVIE))

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.None)
    }

    @Test
    fun пустоеНазваниеНеСовпадает() {
        val draft = MediaDraft(title = "   ")
        val found = listOf(work(1, "Что-то"))

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.None)
    }

    @Test
    fun регистрИЁНеВлияютНаСовпадение() {
        val draft = MediaDraft(title = "Ель", type = MediaType.MOVIE)
        val found = listOf(work(1, "Ёль", "Elf", 2003))

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.Unique)
    }

    @Test
    fun типДругоеНеОграничиваетСовпадение() {
        val draft = MediaDraft(title = "Амели", type = MediaType.OTHER)
        val found = listOf(work(1, "Амели", "Amélie", 2001))

        val result = MediaTmdbMatcher.match(draft, found)

        assertTrue(result is MediaMatchResult.Unique)
    }
}
