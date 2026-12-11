package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Идентификаторы IMDb.
 *
 * IMDb ID — основа защиты от дубликатов, поэтому он должен вытаскиваться из
 * любого написания: из голого идентификатора, из ссылки и из текста со
 * ссылкой внутри.
 */
class ImdbIdsTest {

    @Test
    fun голыйИдентификаторРаспознаётся() {
        assertEquals("tt0111161", ImdbIds.extract("tt0111161"))
        assertEquals("tt0111161", ImdbIds.extract("  tt0111161  "))
        assertEquals("tt0111161", ImdbIds.extract("TT0111161"))
    }

    @Test
    fun ссылкаНаImdbДаётИдентификатор() {
        assertEquals("tt0111161", ImdbIds.extract("https://www.imdb.com/title/tt0111161/"))
        assertEquals("tt0111161", ImdbIds.extract("http://imdb.com/title/tt0111161"))
        assertEquals("tt0111161", ImdbIds.extract("https://www.imdb.com/title/tt0111161/reference/"))
    }

    @Test
    fun идентификаторИщетсяВПроизвольномТексте() {
        assertEquals("tt0111161", ImdbIds.extract("посмотри https://www.imdb.com/title/tt0111161/ — great"))
        assertEquals("tt0111161", ImdbIds.extract("tt0111161"))
    }

    @Test
    fun мусорНеПревращаетсяВИдентификатор() {
        assertNull(ImdbIds.extract(""))
        assertNull(ImdbIds.extract("   "))
        assertNull(ImdbIds.extract(null))
        assertNull(ImdbIds.extract("Матрица"))
        assertNull(ImdbIds.extract("tt12345"))
    }

    @Test
    fun проверкаКорректностиИдентификатора() {
        assertTrue(ImdbIds.isValid("tt0111161"))
        assertTrue(ImdbIds.isValid("tt1234567"))
        assertFalse(ImdbIds.isValid("tt12345"))
        assertFalse(ImdbIds.isValid("imdb0111161"))
        assertFalse(ImdbIds.isValid(""))
        assertFalse(ImdbIds.isValid(null))
    }

    @Test
    fun ссылкаСобираетсяИзИдентификатора() {
        assertEquals("https://www.imdb.com/title/tt0111161/", ImdbIds.link("tt0111161"))
    }
}
