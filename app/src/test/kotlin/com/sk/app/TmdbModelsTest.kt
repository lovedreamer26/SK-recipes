package com.sk.app

import com.sk.app.data.tmdb.TmdbMapper
import com.sk.app.data.tmdb.TmdbMultiPage
import com.sk.app.data.tmdb.TmdbPage
import com.sk.app.data.tmdb.TmdbSeasonDetail
import com.sk.app.data.tmdb.TmdbWork
import com.sk.app.domain.MediaType
import com.sk.app.domain.TmdbType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор ответов TMDB.
 *
 * Проверяется на настоящих ответах базы: русские названия, сезоны, роли
 * и коллекции. Ошибки разбора не должны приводить к выдуманным данным.
 */
class TmdbModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test
    fun фильмРазбираетсяПолностью() {
        val body = """
        {
          "id": 550,
          "title": "Бойцовский клуб",
          "original_title": "Fight Club",
          "overview": "Бессонный инженер и клерк создают подпольный бойцовский клуб.",
          "release_date": "1999-10-12",
          "poster_path": "/poster.jpg",
          "backdrop_path": "/backdrop.jpg",
          "runtime": 139,
          "vote_average": 8.4,
          "vote_count": 27500,
          "original_language": "en",
          "genres": [{"id": 18, "name": "Драма"}],
          "belongs_to_collection": {"id": 2344, "name": "Коллекция", "poster_path": "/c.jpg"},
          "credits": {
            "cast": [
              {"id": 819, "name": "Брэд Питт", "character": "Тайлер Дерден", "order": 0},
              {"id": 287, "name": "Эдвард Нортон", "character": "Нарратор", "order": 1}
            ],
            "crew": [
              {"id": 7467, "name": "Дэвид Финчер", "job": "Director", "department": "Directing"},
              {"id": 7468, "name": "Кто-то", "job": "Writer", "department": "Writing"}
            ]
          }
        }
        """.trimIndent()

        val work = TmdbMapper.work(json.decodeFromString<TmdbWork>(body), TmdbType.MOVIE)

        assertEquals(550, work.tmdbId)
        assertEquals("Бойцовский клуб", work.title)
        assertEquals("Fight Club", work.originalTitle)
        assertEquals(1999, work.year)
        assertEquals(139, work.runtime)
        assertEquals(8.4, work.voteAverage!!, 0.001)
        assertEquals(27500, work.voteCount)
        assertEquals(listOf("Драма"), work.genres)
        assertEquals("Дэвид Финчер", work.director)
        assertEquals(2, work.cast.size)
        assertEquals("Тайлер Дерден", work.cast.first().character)
        assertEquals(2344, work.collectionId)
        assertEquals(MediaType.MOVIE, work.mediaType)
        assertEquals("2 ч 19 мин", work.durationLabel)
    }

    @Test
    fun сериалРазбираетСезоны() {
        val body = """
        {
          "id": 1399,
          "name": "Игра престолов",
          "original_name": "Game of Thrones",
          "first_air_date": "2011-04-17",
          "number_of_seasons": 8,
          "number_of_episodes": 73,
          "status": "Завершён",
          "original_language": "en",
          "seasons": [
            {"season_number": 0, "name": "Спецвыпуски", "episode_count": 10},
            {"season_number": 1, "name": "1 сезон", "episode_count": 10, "air_date": "2011-04-17", "poster_path": "/s1.jpg"}
          ]
        }
        """.trimIndent()

        val work = TmdbMapper.work(json.decodeFromString<TmdbWork>(body), TmdbType.TV)

        assertEquals("Игра престолов", work.title)
        assertEquals(2011, work.year)
        assertEquals(8, work.totalSeasons)
        assertEquals(73, work.totalEpisodes)
        assertEquals("Завершён", work.tmdbStatus)
        // Сезон 0 — это спецвыпуски, в список сезонов он не попадает.
        assertEquals(1, work.seasons.size)
        assertEquals(1, work.seasons.first().number)
        assertEquals(10, work.seasons.first().episodeCount)
        assertEquals(MediaType.SERIES, work.mediaType)
    }

    @Test
    fun анимеОпределяетсяПоЯзыкуОригинала() {
        val body = """
        {
          "id": 20958,
          "name": "Ходячий замок",
          "original_name": " soltour no ya",
          "first_air_date": "2006-01-03",
          "original_language": "ja",
          "genres": [{"id": 16, "name": "Анимация"}]
        }
        """.trimIndent()

        val work = TmdbMapper.work(json.decodeFromString<TmdbWork>(body), TmdbType.TV)

        assertEquals(MediaType.ANIME, work.mediaType)
    }

    @Test
    fun мультфильмОпределяетсяПоЖанру() {
        val body = """
        {
          "id": 508,
          "title": "История игрушек",
          "release_date": "1995-11-22",
          "original_language": "en",
          "genres": [{"id": 16, "name": "Анимация"}]
        }
        """.trimIndent()

        val work = TmdbMapper.work(json.decodeFromString<TmdbWork>(body), TmdbType.MOVIE)

        assertEquals(MediaType.CARTOON, work.mediaType)
    }

    @Test
    fun поискРазбираетСмешанныйСписок() {
        val body = """
        {
          "page": 1,
          "total_pages": 3,
          "total_results": 42,
          "results": [
            {"id": 1, "media_type": "movie", "title": "Фильм", "genre_ids": [28, 12]},
            {"id": 2, "media_type": "tv", "name": "Сериал", "genre_ids": [18]}
          ]
        }
        """.trimIndent()

        val page = json.decodeFromString<TmdbMultiPage>(body)

        assertEquals(2, page.results.size)
        assertEquals(3, page.totalPages)
        val first = TmdbMapper.work(page.results[0], TmdbType.MOVIE)
        val second = TmdbMapper.work(page.results[1], TmdbType.TV)
        assertEquals("Фильм", first.title)
        assertEquals(listOf("Боевик", "Приключения"), first.genres)
        assertEquals("Сериал", second.title)
        assertEquals(listOf("Драма"), second.genres)
    }

    @Test
    fun страницаРезультатовРазбирается() {
        val body = """{"page":1,"total_pages":1,"total_results":1,"results":[{"id":7,"title":"Семь"}]}"""
        val page = json.decodeFromString<TmdbPage<TmdbWork>>(body)
        assertEquals(1, page.results.size)
        assertEquals(7, page.results.first().id)
    }

    @Test
    fun сезонСодержитСерии() {
        val body = """
        {
          "season_number": 1,
          "name": "1 сезон",
          "episodes": [
            {"episode_number": 1, "name": "Зима приходит", "overview": "Ночь длинна.", "still_path": "/e1.jpg", "air_date": "2011-04-17", "runtime": 62},
            {"episode_number": 2, "name": "Ночь принадлежит короне", "runtime": 56}
          ]
        }
        """.trimIndent()

        val detail = json.decodeFromString<TmdbSeasonDetail>(body)
        val episodes = TmdbMapper.episodes(detail)

        assertEquals(2, episodes.size)
        assertEquals(1, episodes.first().seasonNumber)
        assertEquals("Зима приходит", episodes.first().name)
        assertEquals(62, episodes.first().runtime)
        assertEquals("/e1.jpg", episodes.first().stillPath)
    }

    @Test
    fun неизвестныеПоляНеЛомаютРазбор() {
        val body = """{"id": 9, "title": "Что-то", "что-то-новое": {"a": 1}, "vote_average": 7.0}"""
        val work = json.decodeFromString<TmdbWork>(body)
        assertEquals(9, work.id)
        assertEquals(7.0, work.voteAverage!!, 0.001)
        assertNull(work.poster_path)
    }

    @Test
    fun пустойОтветНеПриводитКОшибке() {
        val body = """{}"""
        val work = json.decodeFromString<TmdbWork>(body)
        assertEquals(0, work.id)
        assertEquals("", work.displayTitle)
        assertNotNull(TmdbMapper.work(work, TmdbType.MOVIE))
        assertTrue(TmdbMapper.genres(work).isEmpty())
    }
}
