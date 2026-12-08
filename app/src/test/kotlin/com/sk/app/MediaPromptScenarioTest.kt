package com.sk.app

import com.sk.app.domain.MediaPrompt
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Промт подбора: сценарии, учёт вкуса и запрет повторов.
 *
 * Формат ответа не меняется, поэтому прежние промты и ответы остаются
 * совместимыми: добавлены только сценарий и новые разделы.
 */
class MediaPromptScenarioTest {

    @Test
    fun сценариевДевять() {
        assertEquals(9, MediaPrompt.Scenario.entries.size)
        assertEquals(
            MediaPrompt.Scenario.entries.map { it.title }.distinct().size,
            MediaPrompt.Scenario.entries.size
        )
    }

    @Test
    fun каждыйСценарийИмеетОписание() {
        MediaPrompt.Scenario.entries.forEach { scenario ->
            assertTrue("Пустое описание: ${scenario.title}", scenario.description.isNotBlank())
            assertTrue("Нет названия", scenario.title.isNotBlank())
        }
    }

    @Test
    fun запросСценарияЗаполняетОснову() {
        val request = MediaPrompt.Request.of(MediaPrompt.Scenario.FAMILY)

        assertEquals(MediaPrompt.Scenario.FAMILY, request.scenario)
        assertTrue(request.types.contains(MediaType.MOVIE))
        assertEquals(8, request.count)
        assertTrue(request.wishes.isNotBlank())
    }

    @Test
    fun промтСодержитСценарий() {
        val prompt = MediaPrompt.buildPrompt(
            MediaPrompt.Request.of(MediaPrompt.Scenario.NEW_RELEASE),
            MediaPrompt.Context()
        )

        assertTrue(prompt.contains(MediaPrompt.MARKER))
        assertTrue(prompt.contains("Новое и свежее"))
        assertTrue(prompt.contains("последние два года"))
    }

    @Test
    fun промтУчитываетВкусОценкиКомментарииИзбранное() {
        val context = MediaPrompt.Context(
            existingTitles = listOf("Интерстеллар"),
            watched = listOf("Гравитация (2013) — фантастика — оценка 10/10 — отличный фильм"),
            favorites = listOf("Довод"),
            topGenres = listOf("фантастика", "драма"),
            watchedTitles = listOf("Гравитация")
        )
        val request = MediaPrompt.Request.of(MediaPrompt.Scenario.SAME_GENRES)

        val prompt = MediaPrompt.buildPrompt(request, context)

        assertTrue(prompt.contains("ИСТОРИЯ ПРОСМОТРОВ"))
        assertTrue(prompt.contains("оценка 10/10"))
        assertTrue(prompt.contains("отличный фильм"))
        assertTrue(prompt.contains("ИЗБРАННОЕ"))
        assertTrue(prompt.contains("Довод"))
        assertTrue(prompt.contains("ЛЮБИМЫЕ ЖАНРЫ"))
        assertTrue(prompt.contains("фантастика"))
    }

    @Test
    fun просмотренноеПоУмолчаниюНеПредлагается() {
        val context = MediaPrompt.Context(
            watched = listOf("Гравитация"),
            watchedTitles = listOf("Гравитация")
        )

        val prompt = MediaPrompt.buildPrompt(MediaPrompt.Request(), context)

        assertTrue(prompt.contains("УЖЕ ПОСМОТРЕНО — НЕ ПРЕДЛАГАЙ ЭТИ СНОВА"))
        assertTrue(prompt.contains("Гравитация"))
    }

    @Test
    fun запретПовторовМожноОтключить() {
        val context = MediaPrompt.Context(watchedTitles = listOf("Гравитация"))
        val request = MediaPrompt.Request(excludeWatched = false)

        val prompt = MediaPrompt.buildPrompt(request, context)

        assertFalse(prompt.contains("УЖЕ ПОСМОТРЕНО — НЕ ПРЕДЛАГАЙ ЭТИ СНОВА"))
    }

    @Test
    fun второйПромтНеМеняетФорматОтвета() {
        val prompt = MediaPrompt.buildImportPrompt(listOf("Интерстеллар"))

        assertTrue(prompt.contains(MediaPrompt.MARKER))
        assertTrue(prompt.contains("Интерстеллар"))
        assertTrue(prompt.contains("\"schema_version\": 1"))
        assertTrue(prompt.contains("\"titles\""))
    }

    @Test
    fun контекстСобираетсяИзКоллекции() {
        val titles = listOf(
            MediaTitle(
                id = 1,
                title = "Гравитация",
                type = MediaType.MOVIE,
                status = MediaStatus.WATCHED,
                rating = 10,
                comment = "пересмотрел",
                genres = listOf("фантастика")
            ),
            MediaTitle(id = 2, title = "Довод", status = MediaStatus.PLANNED, isFavorite = true)
        )

        val context = MediaPrompt.Context(
            existingTitles = titles.map { it.title },
            watched = titles.filter { it.status == MediaStatus.WATCHED }.map { it.title },
            planned = titles.filter { it.status == MediaStatus.PLANNED }.map { it.title },
            favorites = titles.filter { it.isFavorite }.map { it.title },
            watchedTitles = titles.filter { it.status == MediaStatus.WATCHED }.map { it.title }
        )

        assertEquals(2, context.existingTitles.size)
        assertEquals(listOf("Гравитация"), context.watched)
        assertEquals(listOf("Довод"), context.planned)
        assertEquals(listOf("Довод"), context.favorites)
        assertEquals(listOf("Гравитация"), context.watchedTitles)
    }
}
