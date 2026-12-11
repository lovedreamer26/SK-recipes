package com.sk.app.data.omdb

import com.sk.app.domain.MediaNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class WikidataSearchTest {
    @Test fun lookupFiltersBooksAndKeepsFilmAliases() = runBlocking {
        val client = WikidataClient { params ->
            val response = if (params["action"] == "wbsearchentities") {
                """{"search":[{"id":"Q1"},{"id":"Q2"}]}"""
            } else {
                """{"entities":{
                "Q1":{"labels":{"ru":{"value":"Зелёная миля"},"en":{"value":"The Green Mile"}},
                    "aliases":{"ru":[{"value":"Зеленая миля"}]},
                    "claims":{"P31":[{"mainsnak":{"datavalue":{"value":{"id":"Q11424"}}}}],
                    "P345":[{"mainsnak":{"datavalue":{"value":"tt0120689"}}}]}},
                "Q2":{"labels":{"ru":{"value":"Зелёная миля"}},"claims":{
                    "P31":[{"mainsnak":{"datavalue":{"value":{"id":"Q571"}}}}]}}
                }}"""
            }
            Json.parseToJsonElement(response).jsonObject
        }
        val movie = client.search("зеленая миля").single()
        assertEquals("tt0120689", movie.imdbId)
        assertEquals("The Green Mile", movie.titleOriginal)
        assertEquals(100, WikidataClient.score("зеленая миля", movie))
    }

    @Test fun liveSearchQuality() = runBlocking {
        val key = System.getenv("SK_OMDB_TEST_KEY").orEmpty()
        assumeTrue(System.getenv("SK_WIKI_QUALITY") == "1" && key.isNotBlank())
        val omdb = OmdbClient({ key })
        val wiki = WikidataClient()
        val cases = requireNotNull(javaClass.getResourceAsStream("/wikidata-quality.txt"))
            .bufferedReader(Charsets.UTF_8).readLines().filter(String::isNotBlank)
        var correct = 0
        for (row in cases) {
            val (query, expected) = row.split('|')
            val ids = expected.split(',')
            try {
                val candidates = if (query.any { it in 'А'..'я' || it in "Ёё" }) {
                    wiki.search(MediaNormalizer.normalize(query))
                } else {
                    emptyList()
                }
                val all = if (candidates.isNotEmpty()) candidates.mapNotNull { it.imdbId } else {
                    (omdb.search(query) as? OmdbResult.Ok)?.value?.items.orEmpty().map { it.imdbID }
                }
                val matches = all.intersect(ids.toSet())
                val verified = matches.filter { id -> omdb.details(id) is OmdbResult.Ok }
                if (verified.size == ids.size) correct++
                println("QUALITY|$query|${verified.joinToString(",")}|${ids.size}|${candidates.count { it.imdbId == null }}|${all.firstOrNull().orEmpty()}")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                println("QUALITY|$query||${ids.size}|0|network-error")
            }
        }
        assertTrue("Correct queries: $correct/${cases.size}", correct * 100 >= 90 * cases.size)
    }
}
