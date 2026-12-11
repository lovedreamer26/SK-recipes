package com.sk.app.data.repo

import com.sk.app.data.db.dao.OmdbCacheDao
import com.sk.app.data.db.entity.OmdbCacheEntity
import com.sk.app.data.omdb.*
import com.sk.app.domain.MediaNormalizer
import com.sk.app.domain.OmdbType
import com.sk.app.domain.OmdbWork
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Reuses Room's request cache with a separate namespace and a short negative TTL. */
class LocalizedMovieSearch(
    private val cache: OmdbCacheDao,
    private val omdb: OmdbRepository
) {
    private val wiki = WikidataClient()
    private val json = Json

    suspend fun search(query: String, page: Int, type: OmdbType?, year: Int?): OmdbResult<OmdbSearchPage> {
        val clean = query.trim().replace(Regex("\\s+"), " ")
        if (clean.none { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }) {
            return when (val result = omdb.search(clean, page, type, year)) {
                is OmdbResult.Err -> result
                is OmdbResult.Ok -> OmdbResult.Ok(result.value.copy(items = result.value.items.map { item ->
                    item.copy(titleRu = readTitle(item.imdbID)?.titleRu)
                }))
            }
        }
        val candidates = candidates(clean)
        val results = if (candidates != null) {
            val matches = candidates.filter { (type == null || it.type == type) &&
                (year == null || it.year == year) }
            val identified = matches.filter { it.imdbId != null }
            val resolved = if (identified.isEmpty()) {
                matches.filter { it.titleOriginal != null && it.year != null }.take(2).mapNotNull { candidate ->
                    val original = requireNotNull(candidate.titleOriginal)
                    val year = requireNotNull(candidate.year)
                    val result = omdb.byTitle(original, year, candidate.type)
                    val work = (result as? OmdbResult.Ok)?.value ?: return@mapNotNull null
                    if (work.year != year || work.type != candidate.type ||
                        MediaNormalizer.normalize(work.title) != MediaNormalizer.normalize(original)) return@mapNotNull null
                    candidate.copy(imdbId = work.imdbId).also { putTitle(it) }
                }
            } else identified
            resolved.map { candidate ->
                OmdbSearchItem(
                    Title = candidate.titleOriginal ?: candidate.titleRu.orEmpty(),
                    Year = candidate.year?.toString().orEmpty(), imdbID = requireNotNull(candidate.imdbId),
                    Type = candidate.type.code, titleRu = candidate.titleRu
                )
            }.distinctBy { it.imdbID }
        } else emptyList()
        if (results.isNotEmpty()) return OmdbResult.Ok(OmdbSearchPage(
            results.drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE), results.size, page
        ))
        val direct = omdb.search(clean, page, type, year)
        if (candidates == null || direct !is OmdbResult.Err || direct.kind !in
            setOf(OmdbErrorKind.NOT_FOUND, OmdbErrorKind.SERVER)) return direct
        return OmdbResult.Ok(OmdbSearchPage(emptyList(), 0, page))
    }

    suspend fun details(id: String, forceRefresh: Boolean = false): OmdbResult<OmdbWork> {
        return when (val result = omdb.details(id, forceRefresh)) {
            is OmdbResult.Err -> result
            is OmdbResult.Ok -> {
                val title = localization(id)
                OmdbResult.Ok(result.value.copy(titleRu = title?.titleRu, summaryRu = title?.descriptionRu))
            }
        }
    }

    suspend fun russianTitle(id: String): String? = localization(id)?.titleRu

    private suspend fun localization(id: String): WikiTitle? {
        val key = "wiki-id|$id"
        val entry = cache.get(key)
        if (entry != null && isFresh(entry, entry.payload == "null")) return decodeTitle(entry)
        return try {
            val title = wiki.byImdb(id)
            cache.put(OmdbCacheEntity(key, "wiki-id", json.encodeToString<WikiTitle?>(title), now()))
            title
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            entry?.let(::decodeTitle)
        }
    }

    private suspend fun candidates(query: String): List<WikiTitle>? {
        val key = "wiki-search|${MediaNormalizer.normalize(query)}"
        val entry = cache.get(key)
        val saved = entry?.let { runCatching { json.decodeFromString<List<WikiTitle>>(it.payload) }.getOrNull() }
        if (entry != null && saved != null && isFresh(entry, saved.isEmpty())) return saved
        return try {
            val normalized = MediaNormalizer.normalize(query)
            val found = wiki.search(normalized)
            found.filter { it.imdbId != null }.forEach { putTitle(it) }
            cache.put(OmdbCacheEntity(key, "wiki-search", json.encodeToString(found), now()))
            found
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            saved
        }
    }

    private suspend fun putTitle(title: WikiTitle) {
        cache.put(OmdbCacheEntity("wiki-id|${title.imdbId}", "wiki-id", json.encodeToString(title), now()))
    }

    private suspend fun readTitle(id: String) = cache.get("wiki-id|$id")?.let(::decodeTitle)

    private fun decodeTitle(entry: OmdbCacheEntity): WikiTitle? =
        runCatching { json.decodeFromString<WikiTitle?>(entry.payload) }.getOrNull()

    private fun isFresh(entry: OmdbCacheEntity, negative: Boolean) =
        now() - entry.fetchedAt < if (negative) NEGATIVE_TTL else OmdbRepository.DETAIL_TTL

    private fun now() = System.currentTimeMillis()

    private companion object {
        const val PAGE_SIZE = 10
        const val NEGATIVE_TTL = 30 * 60 * 1000L
    }
}
