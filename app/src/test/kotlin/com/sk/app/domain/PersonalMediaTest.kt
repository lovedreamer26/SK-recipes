package com.sk.app.domain

import org.junit.Assert.*
import org.junit.Test

class PersonalMediaTest {
    @Test
    fun parsesPlainListsAndTierGroups() {
        val result = LibraryInput.parse("""
            S:
            1. Интерстеллар (2014) — фильм — 10/10 — Любимый фильм
            • https://www.imdb.com/title/tt0877057/
            Наруто — A
            Аватар 2009 — F
        """.trimIndent())

        assertEquals(listOf("S", "S", "A", "F"), result.entries.map { it.tier })
        assertEquals("Интерстеллар", result.entries.first().title)
        assertEquals(2014, result.entries.first().year)
        assertEquals(10, result.entries.first().personalRating)
        assertEquals("Любимый фильм", result.entries.first().comment)
        assertEquals("tt0877057", result.entries[1].imdbId)
        assertEquals(2009, result.entries.last().year)
    }

    @Test
    fun parsesWrappedJsonAndKeepsPartialEntries() {
        val result = LibraryInput.parse("Текст\n```json\n" +
            """{"importName":"Аниме","items":[{"title":"Наруто","type":"series","category":"anime","status":"watched","watchedSeasons":2,"tier":"b","watchedAt":"2021-06-07"},false,null]}""" +
            "\n```")
        val media = result.entries.single()
        assertEquals("Аниме", result.name)
        assertEquals(2, result.rejected)
        assertEquals(MediaType.SERIES, media.effectiveType)
        assertEquals(MediaStatus.WATCHING, media.effectiveStatus)
        assertEquals("ANIME", media.category)
        assertEquals("B", media.tier)
        assertNotNull(media.watchedAt)
    }

    @Test
    fun parsesQuotedCsvWithColumnMapping() {
        val result = LibraryInput.csv("Название;Тир;Заметки\n\"Дюна; часть 2\";A;\"Две\nстроки\"", mapOf(
            "comment" to 2, "tier" to 1, "title" to 0
        ), header = true)
        val media = result.entries.single()
        assertEquals("Дюна; часть 2", media.title)
        assertEquals("Две\nстроки", media.comment)
        assertEquals("A", media.tier)
    }

    @Test
    fun fullPromptContainsAllTieredTitlesAndCompactHasBoundedOutput() {
        val library = (1L..5000L).map { id ->
            MediaTitle(id = id, title = "Произведение $id", type = MediaType.MOVIE,
                status = MediaStatus.WATCHED, preferenceTier = PreferenceTier.entries[(id % 7).toInt()],
                genres = listOf("Драма"))
        }
        val full = PreferencePrompt.build(library, emptyList(), PreferenceExportOptions(full = true))
        val compact = PreferencePrompt.build(library, emptyList(), PreferenceExportOptions())
        assertEquals(5000, full.included)
        assertTrue(full.text.contains("Произведение 5000"))
        assertTrue(compact.included < 250)
        assertTrue(compact.text.length < full.text.length / 5)
    }
}
