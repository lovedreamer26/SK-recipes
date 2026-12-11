package com.sk.app.data.omdb

import com.sk.app.domain.OmdbType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Клиент OMDb: разбор ответов и параметры запросов.
 *
 * Проверяется главное: приложение отличает «неверный ключ», «исчерпан лимит»
 * и «ничего не найдено» — и никогда не показывает «N/A» или выдуманные данные.
 * Запросы в тест не уходят: сеть не используется.
 */
class OmdbClientTest {

    private fun client(key: String? = "test-key") = OmdbClient(
        keyProvider = { key },
        minIntervalMs = 0L,
        baseUrl = "http://127.0.0.1:1/"
    )

    @Test
    fun безКлючаЗапросНеВыполняется() = runBlocking {
        val result = client(key = null).requestRaw(OmdbClient.searchParams("matrix"))

        assertTrue(result is OmdbResult.Err)
        assertEquals(OmdbErrorKind.NO_KEY, (result as OmdbResult.Err).kind)
    }

    @Test
    fun неверныйКлючРаспознаётся() {
        val error = client().errorOf("""{"Response":"False","Error":"Incorrect API key!"}""")

        assertEquals(OmdbErrorKind.INVALID_KEY, error?.kind)
    }

    @Test
    fun отсутствиеКлючаВОтветеРаспознаётся() {
        val error = client().errorOf("""{"Response":"False","Error":"No API key provided."}""")

        assertEquals(OmdbErrorKind.NO_KEY, error?.kind)
    }

    @Test
    fun исчерпанныйЛимитРаспознаётся() {
        val error = client().errorOf("""{"Response":"False","Error":"Too many requests. Please wait and try again."}""")

        assertEquals(OmdbErrorKind.RATE_LIMIT, error?.kind)
    }

    @Test
    fun ненайденноеПроизведениеРаспознаётся() {
        assertEquals(
            OmdbErrorKind.NOT_FOUND,
            client().errorOf("""{"Response":"False","Error":"Movie not found!"}""")?.kind
        )
        assertEquals(
            OmdbErrorKind.NOT_FOUND,
            client().errorOf("""{"Response":"False","Error":"Series not found!"}""")?.kind
        )
    }

    @Test
    fun прочаяОшибкаСервераНеВыдумывается() {
        val error = client().errorOf("""{"Response":"False","Error":"Something went wrong."}""")

        assertEquals(OmdbErrorKind.SERVER, error?.kind)
        assertTrue(error!!.message.contains("Something went wrong"))
    }

    @Test
    fun успешныйОтветОшибкойНеСчитается() {
        assertEquals(null, client().errorOf("""{"Response":"True","Title":"The Matrix"}"""))
    }

    @Test
    fun параметрыПоискаСобираютсяПравильно() {
        val params = OmdbClient.searchParams("  The Matrix  ", page = 2, type = OmdbType.MOVIE, year = 1999)

        assertEquals("The Matrix", params["s"])
        assertEquals("2", params["page"])
        assertEquals("movie", params["type"])
        assertEquals("1999", params["y"])
    }

    @Test
    fun параметрыКарточкиСодержатПолныйСюжет() {
        val params = OmdbClient.detailParams("tt0133093")

        assertEquals("tt0133093", params["i"])
        assertEquals("full", params["plot"])
    }

    @Test
    fun ключНеПопадаетВТекстОшибки() = runBlocking {
        val result = client(key = "SECRET-KEY-123").requestRaw(OmdbClient.searchParams("matrix"))

        assertTrue(result is OmdbResult.Err)
        val message = (result as OmdbResult.Err).message
        assertTrue(!message.contains("SECRET-KEY-123"))
    }
}
