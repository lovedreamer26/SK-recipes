package com.sk.app.domain

import com.sk.app.data.omdb.OmdbSearchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Сопоставление карточки коллекции с произведением в базе кино.
 *
 * Главное правило: совпадение только по названию недостаточно, год отличается
 * больше чем на один — это другое произведение, а несколько совпадений решает
 * пользователь, а не алгоритм.
 */
class MediaOmdbMatcherTest {

    private fun candidate(
        imdbId: String,
        title: String,
        year: Int? = null,
        type: OmdbType = OmdbType.MOVIE
    ) = OmdbMatchCandidate(imdbId = imdbId, title = title, year = year, type = type)

    @Test
    fun точноеНазваниеДаётОднозначноеСовпадение() {
        val draft = MediaDraft(title = "The Matrix", type = MediaType.MOVIE, year = 1999)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt0133093", "The Matrix", 1999))
        )

        assertTrue(result is OmdbMatchResult.Unique)
        assertEquals("tt0133093", (result as OmdbMatchResult.Unique).candidate.imdbId)
    }

    @Test
    fun оригинальноеНазваниеТожеИщется() {
        val draft = MediaDraft(
            title = "Интерстеллар",
            originalTitle = "Interstellar",
            type = MediaType.MOVIE,
            year = 2014
        )

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt0816692", "Interstellar", 2014))
        )

        assertTrue(result is OmdbMatchResult.Unique)
    }

    @Test
    fun еИёСчитаютсяОднимНазванием() {
        val draft = MediaDraft(title = "В бой идут", type = MediaType.MOVIE)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt0120815", "В БОЙ ИДУТ!", 2004))
        )

        assertTrue(result is OmdbMatchResult.Unique)
    }

    @Test
    fun годОтличаетсяНаГодСчитаетсяТемЖе() {
        val draft = MediaDraft(title = "The Matrix", type = MediaType.MOVIE, year = 1999)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt0133093", "The Matrix", 2000))
        )

        assertTrue(result is OmdbMatchResult.Unique)
    }

    @Test
    fun далёкийГодОтсекается() {
        val draft = MediaDraft(title = "The Matrix", type = MediaType.MOVIE, year = 1999)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt1234567", "The Matrix", 2015))
        )

        assertEquals(OmdbMatchResult.None, result)
    }

    @Test
    fun несколькоСовпаденийОстаютсяНаВыборПользователю() {
        val draft = MediaDraft(title = "The Matrix", type = MediaType.MOVIE)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(
                candidate("tt0133093", "The Matrix", 1999),
                candidate("tt5433140", "The Matrix", 2021)
            )
        )

        assertTrue(result is OmdbMatchResult.Ambiguous)
        assertEquals(2, (result as OmdbMatchResult.Ambiguous).candidates.size)
    }

    @Test
    fun типНеСовпадаетСовпаденияНет() {
        val draft = MediaDraft(title = "The Office", type = MediaType.SERIES)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt0386676", "The Office", 2005, OmdbType.MOVIE))
        )

        assertEquals(OmdbMatchResult.None, result)
    }

    @Test
    fun анимеСчитаетсяСериалом() {
        val draft = MediaDraft(title = "Cowboy Bebop", type = MediaType.ANIME)

        val result = MediaOmdbMatcher.match(
            draft,
            listOf(candidate("tt0141952", "Cowboy Bebop", 1998, OmdbType.SERIES))
        )

        assertTrue(result is OmdbMatchResult.Unique)
    }

    @Test
    fun пустойСписокДаётНетСовпадения() {
        val result = MediaOmdbMatcher.match(MediaDraft(title = "Матрица"), emptyList())

        assertEquals(OmdbMatchResult.None, result)
    }

    @Test
    fun результатПоискаПревращаетсяВКандидата() {
        val candidate = MediaOmdbMatcher.candidateOf(
            OmdbSearchItem(
                Title = "The Matrix",
                Year = "1999",
                imdbID = "tt0133093",
                Type = "movie",
                Poster = "https://example.com/p.jpg"
            )
        )

        assertEquals("tt0133093", candidate.imdbId)
        assertEquals("The Matrix", candidate.title)
        assertEquals(1999, candidate.year)
        assertEquals(OmdbType.MOVIE, candidate.type)
        assertEquals("https://example.com/p.jpg", candidate.posterUrl)
    }

    @Test
    fun нормализацияУбираетРегистрПунктуациюИЁ() {
        assertEquals("вбойидут", MediaOmdbMatcher.normalize("  В БОЙ ИДУТ!  "))
        assertEquals("ежик", MediaOmdbMatcher.normalize("Ёжик"))
    }
}
