package com.sk.app.data.backup

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Резервная копия коллекции: данные базы кино не теряются.
 *
 * В копию попадают IMDb ID, рейтинги и ссылка на страницу IMDb: без них
 * восстановленная коллекция пришлось бы заново сверять с базой кино, а это
 * расходует лимит запросов.
 */
class BackupOmdbTest {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private val title = BackupMediaTitle(
        title = "Интерстеллар",
        originalTitle = "Interstellar",
        type = "movie",
        year = 2014,
        status = "watched",
        rating = 10,
        imdbId = "tt0816692",
        imdbRating = 8.7,
        imdbVotes = "2,104,321",
        metascore = "74",
        rottenTomatoes = "73%",
        rated = "PG-13",
        released = "07 Nov 2014",
        director = "Christopher Nolan",
        actors = "Matthew McConaughey, Anne Hathaway",
        imdbUrl = "https://www.imdb.com/title/tt0816692/",
        omdbPosterUrl = "https://example.com/poster.jpg",
        omdbType = "movie",
        omdbSyncedAt = 1_700_000_000_000L,
        omdbCandidates = null
    )

    @Test
    fun данныеБазыКиноПишутсяВКопию() {
        val encoded = json.encodeToString(BackupPayload.serializer(), BackupPayload(mediaTitles = listOf(title)))

        assertTrue(encoded.contains("tt0816692"))
        assertTrue(encoded.contains("8.7"))
        assertTrue(encoded.contains("73%"))
        assertTrue(encoded.contains("Christopher Nolan"))
        assertTrue(encoded.contains("https://www.imdb.com/title/tt0816692/"))
    }

    @Test
    fun данныеБазыКиноВосстанавливаютсяИзКопии() {
        val encoded = json.encodeToString(BackupPayload.serializer(), BackupPayload(mediaTitles = listOf(title)))

        val decoded = json.decodeFromString(BackupPayload.serializer(), encoded)
        val restored = decoded.mediaTitles.single()

        assertEquals("tt0816692", restored.imdbId)
        assertEquals(8.7, restored.imdbRating!!, 0.0001)
        assertEquals("2,104,321", restored.imdbVotes)
        assertEquals("74", restored.metascore)
        assertEquals("73%", restored.rottenTomatoes)
        assertEquals("PG-13", restored.rated)
        assertEquals("07 Nov 2014", restored.released)
        assertEquals("Christopher Nolan", restored.director)
        assertEquals("Matthew McConaughey, Anne Hathaway", restored.actors)
        assertEquals("https://www.imdb.com/title/tt0816692/", restored.imdbUrl)
        assertEquals("https://example.com/poster.jpg", restored.omdbPosterUrl)
        assertEquals("movie", restored.omdbType)
        assertEquals(1_700_000_000_000L, restored.omdbSyncedAt)
    }

    @Test
    fun стараяКопияБезДанныхБазыКиноЧитается() {
        val old = """{"format_version":1,"mediaTitles":[{"title":"Матрица","type":"movie","status":"planned"}]}"""

        val decoded = json.decodeFromString(BackupPayload.serializer(), old)
        val restored = decoded.mediaTitles.single()

        assertEquals("Матрица", restored.title)
        assertNull(restored.imdbId)
        assertNull(restored.imdbRating)
    }

    @Test
    fun ключБазыКиноВКопиюНеПопадает() {
        val encoded = json.encodeToString(BackupPayload.serializer(), BackupPayload(mediaTitles = listOf(title)))

        assertTrue(!encoded.contains("apikey"))
        assertTrue(!encoded.contains("apiKey"))
    }
}
