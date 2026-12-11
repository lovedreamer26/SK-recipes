package com.sk.app.data.omdb

import com.sk.app.domain.ImdbIds
import com.sk.app.domain.MediaNormalizer
import com.sk.app.domain.OmdbType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

@Serializable
internal data class WikiTitle(
    val wikidataId: String,
    val imdbId: String?,
    val titleRu: String?,
    val titleOriginal: String?,
    val aliasesRu: List<String>,
    val year: Int?,
    val type: OmdbType,
    val descriptionRu: String?
)

internal class WikidataClient(
    private val requestOverride: (suspend (Map<String, String>) -> JsonObject)? = null
) {
    private val gate = Mutex()
    private var nextRequest = 0L

    suspend fun search(query: String): List<WikiTitle> {
        val parameters = mapOf("action" to "wbsearchentities", "search" to query,
            "language" to "ru", "uselang" to "ru", "type" to "item", "limit" to "50")
        fun ids(response: JsonObject): List<String> = (response["search"] as? JsonArray
            ?: throw IOException("Missing Wikidata search results")).mapNotNull { it.jsonObject.string("id") }
        val found = ids(request(parameters))
        val words = query.split(' ')
        val russianWords = words.filter { word ->
            word.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
        }
        val expanded = if (found.isEmpty() && russianWords.isNotEmpty() && russianWords.size < words.size) {
            ids(request(parameters + ("search" to russianWords.joinToString(" "))))
        } else found
        return entities(expanded).sortedByDescending { score(query, it) }
    }

    /** CirrusSearch can find the exact external ID; claims still verify the match. */
    suspend fun byImdb(id: String): WikiTitle? {
        if (!ImdbIds.isValid(id)) return null
        val response = request(mapOf("action" to "query", "list" to "search", "srnamespace" to "0",
            "srsearch" to "haswbstatement:P345=$id", "srlimit" to "5"))
        val hits = response.obj("query")?.get("search")?.jsonArray.orEmpty()
        return entities(hits.mapNotNull { it.jsonObject.string("title") }).firstOrNull { it.imdbId == id }
    }

    private suspend fun entities(ids: List<String>): List<WikiTitle> {
        val valid = ids.filter { it.matches(Regex("Q[0-9]+")) }.distinct()
        if (valid.isEmpty()) return emptyList()
        val response = request(mapOf("action" to "wbgetentities", "ids" to valid.joinToString("|"),
            "props" to "labels|aliases|descriptions|claims", "languages" to "ru|en"))
        val rows = response.obj("entities") ?: throw IOException("Missing Wikidata entities")
        return valid.mapNotNull { id -> rows.obj(id)?.let { decode(id, it) } }
    }

    private suspend fun request(params: Map<String, String>): JsonObject {
        requestOverride?.let { return it(params) }
        return gate.withLock {
            delay((nextRequest - System.nanoTime() / 1_000_000).coerceAtLeast(0))
            withContext(Dispatchers.IO) {
                val query = (params + mapOf("format" to "json", "maxlag" to "5"))
                    .entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
                val conn = URL("https://www.wikidata.org/w/api.php?$query").openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 7_000
                    conn.readTimeout = 8_000
                    conn.setRequestProperty("User-Agent", "SK-Android/1.9 (https://github.com/lovedreamer26/SK-recipes)")
                    conn.setRequestProperty("Accept", "application/json")
                    val status = conn.responseCode
                    if (status !in 200..299) {
                        if (status == 429 || status == 503) {
                            val retry = conn.getHeaderField("Retry-After")?.toLongOrNull() ?: 10L
                            nextRequest = System.nanoTime() / 1_000_000 + retry.coerceIn(1, 120) * 1000
                        }
                        throw IOException("Wikidata HTTP $status")
                    }
                    val result = conn.inputStream.bufferedReader(Charsets.UTF_8).use {
                        Json.parseToJsonElement(it.readText()).jsonObject
                    }
                    if ("error" in result) {
                        nextRequest = System.nanoTime() / 1_000_000 + 5_000
                        throw IOException("Wikidata request rejected")
                    }
                    result
                } finally {
                    nextRequest = maxOf(nextRequest, System.nanoTime() / 1_000_000 + 350)
                    conn.disconnect()
                }
            }
        }
    }

    companion object {
        private val movies = setOf("Q11424", "Q24869", "Q202866", "Q506240", "Q226730", "Q93204",
            "Q1054574", "Q1361932", "Q29168811", "Q20650540")
        private val series = setOf("Q5398426", "Q15416", "Q1259759", "Q581714", "Q526877",
            "Q63952888", "Q117467246")

        fun decode(id: String, entity: JsonObject): WikiTitle? {
            fun values(property: String): List<JsonElement> {
                val statements = entity.obj("claims")?.get(property) as? JsonArray ?: return emptyList()
                val active = statements.map { it.jsonObject }.filterNot { it.string("rank") == "deprecated" }
                val ranked = active.filter { it.string("rank") == "preferred" }.ifEmpty { active }
                return ranked.mapNotNull { it.obj("mainsnak")?.obj("datavalue")?.get("value") }
            }
            val classes = values("P31").mapNotNull { (it as? JsonObject)?.string("id") }
            val type = when {
                classes.any { it in series } -> OmdbType.SERIES
                classes.any { it in movies } -> OmdbType.MOVIE
                else -> return null
            }
            val imdbIds = values("P345").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .filter(ImdbIds::isValid).map { it.lowercase(Locale.ROOT) }.distinct()
            if (imdbIds.size > 1) return null
            val russian = entity.obj("labels")?.obj("ru")?.string("value")
            val original = values("P1476").mapNotNull { (it as? JsonObject)?.string("text") }
                .firstOrNull() ?: entity.obj("labels")?.obj("en")?.string("value")
            val aliases = (entity.obj("aliases")?.get("ru") as? JsonArray).orEmpty()
                .mapNotNull { it.jsonObject.string("value") }
            val year = (values("P577") + values("P580")).mapNotNull {
                (it as? JsonObject)?.string("time")?.let { date ->
                    Regex("^\\+([0-9]{4})-").find(date)?.groupValues?.get(1)?.toIntOrNull()
                }
            }.minOrNull()
            return WikiTitle(id, imdbIds.singleOrNull(), russian, original, aliases, year, type,
                entity.obj("descriptions")?.obj("ru")?.string("value"))
        }

        fun score(query: String, item: WikiTitle): Int {
            val needle = MediaNormalizer.normalize(query)
            val names = (listOfNotNull(item.titleRu, item.titleOriginal) + item.aliasesRu)
                .map(MediaNormalizer::normalize)
            val mixedMatch = needle.split(' ').all { word -> names.any { word in it.split(' ') } }
            return names.maxOfOrNull {
                when {
                    it == needle -> 100
                    it.startsWith("$needle ") -> 80
                    it.contains(needle) -> 60
                    mixedMatch -> 40
                    else -> 0
                }
            } ?: 0
        }
    }
}

private fun JsonObject.obj(key: String) = this[key] as? JsonObject
private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
