package com.sk.app

import com.sk.app.domain.MediaListProgressCalculator
import com.sk.app.domain.MediaMatchCandidate
import com.sk.app.domain.MediaMatchCodec
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import com.sk.app.domain.TmdbType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Данные нового раздела «Что посмотреть?»: кандидаты совпадения, статусы
 * и прогресс подборок.
 */
class WatchDomainTest {

    @Test
    fun кандидатыСохраняютсяИЧитаются() {
        val candidates = listOf(
            MediaMatchCandidate(1, TmdbType.MOVIE, "Гранд Будапешт", "The Grand Budapest Hotel", 2014, "/p.jpg")
        )

        val encoded = MediaMatchCodec.encode(candidates)
        val decoded = MediaMatchCodec.decode(encoded)

        assertEquals(1, decoded.size)
        assertEquals(1, decoded.first().tmdbId)
        assertEquals(TmdbType.MOVIE, decoded.first().tmdbType)
        assertEquals("Гранд Будапешт", decoded.first().title)
        assertEquals(2014, decoded.first().year)
    }

    @Test
    fun пустойСписокКандидатовНеСохраняется() {
        assertEquals(null, MediaMatchCodec.encode(emptyList()))
        assertTrue(MediaMatchCodec.decode(null).isEmpty())
        assertTrue(MediaMatchCodec.decode("").isEmpty())
    }

    @Test
    fun повреждённаяСтрокаНеЛомаетКарточку() {
        assertTrue(MediaMatchCodec.decode("не json вовсе").isEmpty())
    }

    @Test
    fun новыеСтатусыРаспознаются() {
        assertEquals(MediaStatus.DEFERRED, MediaStatus.byCode("deferred"))
        assertEquals(MediaStatus.DROPPED, MediaStatus.byCode("dropped"))
        assertEquals(MediaStatus.PLANNED, MediaStatus.byCode("что-то другое"))
        assertEquals("Отложено", MediaStatus.DEFERRED.title)
        assertEquals("Брошено", MediaStatus.DROPPED.title)
    }

    @Test
    fun прогрессПодборкиСчитается() {
        val titles = listOf(
            title(1, MediaStatus.WATCHED),
            title(2, MediaStatus.WATCHED),
            title(3, MediaStatus.PLANNED),
            title(4, MediaStatus.WATCHING)
        )

        val progress = MediaListProgressCalculator.compute(titles)

        assertEquals(4, progress.total)
        assertEquals(2, progress.watched)
        assertEquals(1, progress.planned)
        assertEquals(1, progress.watching)
        assertEquals(50, progress.percent)
        assertEquals("2 из 4 просмотрено", progress.label)
    }

    @Test
    fun пустаяПодборкаНеДелитНаНоль() {
        val progress = MediaListProgressCalculator.compute(emptyList())
        assertEquals(0, progress.percent)
        assertEquals("пусто", progress.label)
    }

    private fun title(id: Long, status: MediaStatus) = MediaTitle(
        id = id,
        title = "Произведение $id",
        type = MediaType.MOVIE,
        status = status
    )
}
