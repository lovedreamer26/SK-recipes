package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Промт подбора произведений.
 *
 * Проверяется, что в промт попадают пожелания пользователя, история
 * просмотров и список уже имеющихся произведений, а техническая схема
 * предлагается только на втором шаге.
 */
class MediaPromptTest {

    private fun context() = MediaPrompt.Context(
        existingTitles = listOf("Довод"),
        watched = listOf("Интерстеллар (2014) — оценка 10/10"),
        planned = listOf("Престиж"),
        watching = listOf("Тьма")
    )

    @Test
    fun промтСодержитПожелания() {
        val prompt = MediaPrompt.buildPrompt(
            MediaPrompt.Request(
                types = listOf(MediaType.MOVIE, MediaType.SERIES),
                genres = listOf("фантастика"),
                excludedGenres = listOf("хоррор"),
                count = 7,
                period = "последние 5 лет",
                wishes = "хочется коротких историй"
            ),
            context()
        )

        assertTrue(prompt.contains("Нужно рекомендаций: 7"))
        assertTrue(prompt.contains("фильм"))
        assertTrue(prompt.contains("сериал"))
        assertTrue(prompt.contains("фантастика"))
        assertTrue(prompt.contains("хоррор"))
        assertTrue(prompt.contains("последние 5 лет"))
        assertTrue(prompt.contains("коротких историй"))
    }

    @Test
    fun промтУчитываетИсториюПросмотров() {
        val prompt = MediaPrompt.buildPrompt(
            MediaPrompt.Request(useHistory = true),
            context()
        )

        assertTrue(prompt.contains("ИСТОРИЯ ПРОСМОТРОВ"))
        assertTrue(prompt.contains("Интерстеллар (2014) — оценка 10/10"))
    }

    @Test
    fun промтНеПоказываетИсториюЕслиОнаВыключена() {
        val prompt = MediaPrompt.buildPrompt(
            MediaPrompt.Request(useHistory = false),
            context()
        )

        assertFalse(prompt.contains("ИСТОРИЯ ПРОСМОТРОВ"))
        assertTrue(prompt.contains("об истории пользователя не известно"))
    }

    @Test
    fun промтПеречисляетУжеИмеющиесяПроизведения() {
        val prompt = MediaPrompt.buildPrompt(MediaPrompt.Request(), context())

        assertTrue(prompt.contains("УЖЕ ЕСТЬ В КОЛЛЕКЦИИ"))
        assertTrue(prompt.contains("- Довод"))
    }

    @Test
    fun промтНеПоказываетТехническуюСхемуНаПервомШаге() {
        val prompt = MediaPrompt.buildPrompt(MediaPrompt.Request(), context())

        assertFalse(prompt.contains("\"schema_version\""))
        assertFalse(prompt.contains("СХЕМА JSON"))
    }

    @Test
    fun промтВторогоШагаСодержитСхемуИВыбранныеПроизведения() {
        val prompt = MediaPrompt.buildImportPrompt(listOf("Интерстеллар", "Престиж"))

        assertTrue(prompt.contains("\"schema_version\": 1"))
        assertTrue(prompt.contains("Интерстеллар"))
        assertTrue(prompt.contains("Престиж"))
    }

    @Test
    fun вПромтеЕстьСлужебныйЗаголовок() {
        val prompt = MediaPrompt.buildPrompt(MediaPrompt.Request(), context())

        assertTrue(prompt.contains(MediaPrompt.MARKER))
        assertTrue(MediaJson.isOwnPrompt(prompt, null))
    }

    @Test
    fun всеНастройкиНеобязательны() {
        val prompt = MediaPrompt.buildPrompt(MediaPrompt.Request(), MediaPrompt.Context())

        assertTrue(prompt.isNotEmpty())
        assertTrue(prompt.contains("Нужно рекомендаций: 10"))
    }

    @Test
    fun количествоРекомендацийОграниченоРазумнымПределом() {
        val prompt = MediaPrompt.buildPrompt(
            MediaPrompt.Request(count = 500),
            MediaPrompt.Context()
        )

        assertTrue(prompt.contains("Нужно рекомендаций: 50"))
    }

    @Test
    fun версияСхемыСовпадаетСОбъявленной() {
        assertEquals(1, MediaJson.SCHEMA_VERSION)
        assertEquals(1, MediaPrompt.SCHEMA_VERSION)
    }
}
