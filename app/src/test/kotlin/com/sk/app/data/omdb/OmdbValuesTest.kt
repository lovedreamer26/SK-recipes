package com.sk.app.data.omdb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Разбор значений OMDb.
 *
 * «N/A» у OMDb означает «данных нет». Такие значения должны превращаться в
 * null, чтобы в карточке не появлялось «N/A» вместо честного «Нет данных».
 */
class OmdbValuesTest {

    @Test
    fun пустыеЗначенияИNAСтановятсяNull() {
        assertNull(OmdbValues.text("N/A"))
        assertNull(OmdbValues.text("n/a"))
        assertNull(OmdbValues.text(""))
        assertNull(OmdbValues.text("   "))
        assertNull(OmdbValues.text(null))
    }

    @Test
    fun обычныйТекстСохраняется() {
        assertEquals("PG-13", OmdbValues.text(" PG-13 "))
        assertEquals("18 Jul 2008", OmdbValues.text("18 Jul 2008"))
    }

    @Test
    fun числаРазбираются() {
        assertEquals(8.5, OmdbValues.number("8.5")!!, 0.0001)
        assertEquals(1234.0, OmdbValues.number("1,234")!!, 0.0001)
        assertNull(OmdbValues.number("N/A"))
        assertNull(OmdbValues.number("abc"))
    }

    @Test
    fun целыеЧислаРазбираются() {
        assertEquals(1234, OmdbValues.int("1,234"))
        assertEquals(3, OmdbValues.int("3"))
        assertNull(OmdbValues.int("N/A"))
    }

    @Test
    fun годУСериаловБерётсяИзДиапазона() {
        assertEquals(2005, OmdbValues.year("2005-2012"))
        assertEquals(1999, OmdbValues.year("1999"))
        assertNull(OmdbValues.year("N/A"))
    }

    @Test
    fun продолжительностьРазбираетсяВМинуты() {
        assertEquals(152, OmdbValues.runtimeMinutes("152 min"))
        assertEquals(45, OmdbValues.runtimeMinutes("45 min"))
        assertNull(OmdbValues.runtimeMinutes("N/A"))
    }

    @Test
    fun жанрыДробятсяПоЗапятой() {
        assertEquals(
            listOf("Action", "Crime", "Drama"),
            OmdbValues.genres("Action, Crime, Drama")
        )
        assertEquals(emptyList<String>(), OmdbValues.genres("N/A"))
        assertEquals(emptyList<String>(), OmdbValues.genres(null))
    }

    @Test
    fun рейтингАгрегатораИщетсяПоНазваниюИсточника() {
        val ratings = listOf(
            OmdbRating(Source = "Rotten Tomatoes", Value = "94%"),
            OmdbRating(Source = "Metascore", Value = "84")
        )

        assertEquals("94%", OmdbValues.ratingValue(ratings, "Rotten Tomatoes"))
        assertEquals("84", OmdbValues.ratingValue(ratings, "Metascore"))
        assertNull(OmdbValues.ratingValue(ratings, "IMDb"))
        assertNull(OmdbValues.ratingValue(null, "Rotten Tomatoes"))
    }

    @Test
    fun рейтингАгрегатораNAСчитаетсяОтсутствиемДанных() {
        val ratings = listOf(OmdbRating(Source = "Rotten Tomatoes", Value = "N/A"))

        assertNull(OmdbValues.ratingValue(ratings, "Rotten Tomatoes"))
    }
}
