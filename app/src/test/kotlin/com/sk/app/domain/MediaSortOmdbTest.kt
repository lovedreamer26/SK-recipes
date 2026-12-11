package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Сортировка коллекции по рейтингу IMDb.
 *
 * Рейтинг IMDb — главный внешний рейтинг карточки, поэтому сортировка по нему
 * должна работать и не ломаться на карточках, где рейтинга нет.
 */
class MediaSortOmdbTest {

    private fun title(name: String, imdbRating: Double?, personal: Int? = null) = MediaTitle(
        id = name.hashCode().toLong(),
        title = name,
        imdbRating = imdbRating,
        rating = personal
    )

    @Test
    fun карточкиСортируютсяПоРейтингуImdb() {
        val titles = listOf(
            title("А", 7.2),
            title("Б", 9.1),
            title("В", 8.4)
        )

        val sorted = MediaCollection.apply(titles, MediaFilter(), MediaSort.IMDB_RATING, ascending = false)

        assertEquals(listOf("Б", "В", "А"), sorted.map { it.title })
    }

    @Test
    fun сортировкаПоУбываниюРаботает() {
        val titles = listOf(
            title("А", 7.2),
            title("Б", 9.1)
        )

        val sorted = MediaCollection.apply(titles, MediaFilter(), MediaSort.IMDB_RATING, ascending = false)

        assertEquals(listOf("Б", "А"), sorted.map { it.title })
    }

    @Test
    fun карточкиБезРейтингаНеЛомаютСортировку() {
        val titles = listOf(
            title("А", null),
            title("Б", 9.1)
        )

        val sorted = MediaCollection.apply(titles, MediaFilter(), MediaSort.IMDB_RATING, ascending = false)

        assertEquals(listOf("Б", "А"), sorted.map { it.title })
    }

    @Test
    fun личнаяОценкаИРейтингImdbНеПутаются() {
        val titles = listOf(
            title("А", 9.5, personal = 3),
            title("Б", 5.0, personal = 10)
        )

        val byImdb = MediaCollection.apply(titles, MediaFilter(), MediaSort.IMDB_RATING, ascending = false)
        val byPersonal = MediaCollection.apply(titles, MediaFilter(), MediaSort.RATING, ascending = false)

        assertEquals(listOf("А", "Б"), byImdb.map { it.title })
        assertEquals(listOf("Б", "А"), byPersonal.map { it.title })
    }
}
