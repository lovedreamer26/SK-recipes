package com.sk.app.data.omdb

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Необязательная живая проверка: ключ поступает только через окружение. */
class OmdbLiveTest {
    private lateinit var client: OmdbClient

    @Before fun setup() {
        val key = System.getenv("SK_OMDB_TEST_KEY").orEmpty()
        assumeTrue("Для живой проверки задайте SK_OMDB_TEST_KEY", key.isNotBlank())
        client = OmdbClient({ key })
    }

    @Test fun liveSearchAndDetails() = runBlocking {
        val search = client.search("The Matrix")
        assertTrue("Поиск OMDb должен вернуть результаты", search is OmdbResult.Ok)
        assertTrue((search as OmdbResult.Ok).value.items.any { it.imdbID == "tt0133093" })
        val detail = client.details("tt0133093")
        assertTrue("OMDb должен вернуть карточку", detail is OmdbResult.Ok)
        val work = (detail as OmdbResult.Ok).value
        assertEquals("The Matrix", work.title)
        assertNotNull(work.imdbRating)
        assertFalse(work.plot.isBlank())
        assertNotNull(work.posterUrl)
    }

    @Test fun liveConnectionCheck() = runBlocking {
        assertTrue("Настоящая проверка подключения", client.check() is OmdbResult.Ok)
    }

    @Test fun liveRussianSearchIsHandled() = runBlocking {
        when (val result = client.search("Матрица")) {
            is OmdbResult.Ok -> assertNotNull(result.value.items)
            is OmdbResult.Err -> assertTrue(result.kind in setOf(OmdbErrorKind.NOT_FOUND, OmdbErrorKind.SERVER))
        }
    }
}
