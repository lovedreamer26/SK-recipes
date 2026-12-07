package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор ответа ChatGPT со списком произведений.
 *
 * Схема ответа — отдельная версионируемая (`sk-media`), не смешана с
 * импортом рецептов.
 */
class MediaJsonTest {

    @Test
    fun разбираетОдноПроизведение() {
        val text = """
            {"schema_version": 1, "titles": [
              {"title": "Интерстеллар", "original_title": "Interstellar", "type": "movie",
               "year": 2014, "genres": ["фантастика", "драма"], "description": "Полёт сквозь червоточину."}
            ]}
        """.trimIndent()

        val result = MediaJson.parse(text)

        assertTrue(result is MediaJson.Result.Success)
        val titles = (result as MediaJson.Result.Success).titles
        assertEquals(1, titles.size)
        val title = titles.first()
        assertEquals("Интерстеллар", title.title)
        assertEquals("Interstellar", title.originalTitle)
        assertEquals(MediaType.MOVIE, title.type)
        assertEquals(2014, title.year)
        assertEquals(listOf("фантастика", "драма"), title.genres)
        assertEquals("Полёт сквозь червоточину.", title.description)
    }

    @Test
    fun разбираетНесколькоПроизведений() {
        val text = """
            {"schema_version": 1, "titles": [
              {"title": "Остров проклятых", "type": "movie", "year": 2009},
              {"title": "Престиж", "type": "movie", "year": 2006},
              {"title": "Тьма", "type": "series", "year": 2017}
            ]}
        """.trimIndent()

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(3, result.titles.size)
        assertEquals("Престиж", result.titles[1].title)
        assertEquals(MediaType.SERIES, result.titles[2].type)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun разбираетJsonВБлокеКода() {
        val text = """
            Вот мои рекомендации:

            ```json
            {"schema_version": 1, "titles": [{"title": "Довод", "type": "movie"}]}
            ```

            Если что-то не так — скажите.
        """.trimIndent()

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(1, result.titles.size)
        assertEquals("Довод", result.titles.first().title)
    }

    @Test
    fun разбираетJsonБезБлокаКода() {
        val text = """{"titles": [{"title": "Довод", "type": "movie"}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals("Довод", result.titles.first().title)
    }

    @Test
    fun разбираетJsonСТекстомВокруг() {
        val text = "Список рекомендаций ниже. {" +
            "\"titles\": [{\"title\": \"Довод\", \"type\": \"movie\", \"year\": 2019}]}" +
            " Спасибо за внимание!"

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(1, result.titles.size)
        assertEquals(2019, result.titles.first().year)
    }

    @Test
    fun необязательныеПоляОтсутствуют() {
        val text = """{"titles": [{"title": "Без деталей"}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        val title = result.titles.first()
        assertEquals("Без деталей", title.title)
        assertNull(title.originalTitle)
        assertNull(title.year)
        assertNull(title.rating)
        assertTrue(title.genres.isEmpty())
        assertEquals(MediaType.OTHER, title.type)
    }

    @Test
    fun ошибкаВОднойЗаписиНеОтменяетОстальные() {
        val text = """
            {"titles": [
              {"title": "Хороший фильм", "type": "movie"},
              {"type": "movie", "year": 2000},
              {"title": "Ещё хороший", "type": "series"}
            ]}
        """.trimIndent()

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(2, result.titles.size)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.first().contains("название"))
    }

    @Test
    fun неизвестныйТипСтановитсяДругим() {
        val text = """{"titles": [{"title": "Что-то", "type": "хоррор"}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(MediaType.OTHER, result.titles.first().type)
    }

    @Test
    fun русскоеНазваниеТипаПонимается() {
        val text = """{"titles": [{"title": "Аниме", "type": "аниме"}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(MediaType.ANIME, result.titles.first().type)
    }

    @Test
    fun оценкаВнеДиапазонаНеПринимается() {
        val text = """{"titles": [{"title": "Фильм", "rating": 42}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertNull(result.titles.first().rating)
    }

    @Test
    fun жанрыИзСтрокиРазбираются() {
        val text = """{"titles": [{"title": "Фильм", "genres": "драма, триллер"}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(listOf("драма", "триллер"), result.titles.first().genres)
    }

    @Test
    fun некорректныйОтветДаётПонятнуюОшибку() {
        val result = MediaJson.parse("вот список: Сойтик, Интерстеллар, Престиж")

        assertTrue(result is MediaJson.Result.Failure)
        val message = (result as MediaJson.Result.Failure).message
        assertTrue(message.contains("sk-media"))
    }

    @Test
    fun пустойОтветДаётПонятнуюОшибку() {
        val result = MediaJson.parse("   ")

        assertTrue(result is MediaJson.Result.Failure)
        assertNotNull((result as MediaJson.Result.Failure).message)
    }

    @Test
    fun промтНеПринимаетсяЗаОтвет() {
        val prompt = MediaPrompt.buildPrompt(
            MediaPrompt.Request(count = 5),
            MediaPrompt.Context(existingTitles = listOf("Довод"))
        )

        assertTrue(MediaJson.isOwnPrompt(prompt, null))
        assertFalse(MediaJson.isOwnPrompt("""{"titles": [{"title": "Довод"}]}""", null))
    }

    @Test
    fun произвольныйКодИзОтветаНеВыполняется() {
        // В ответе нет места для команд: разбираются только поля схемы.
        val text = """{"titles": [{"title": "Фильм", "command": "rm -rf /", "__proto__": "x"}]}"""

        val result = MediaJson.parse(text) as MediaJson.Result.Success

        assertEquals(1, result.titles.size)
        assertEquals("Фильм", result.titles.first().title)
    }
}
