package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.*
import com.sk.app.data.omdb.OmdbErrorKind
import com.sk.app.data.omdb.OmdbResult
import com.sk.app.data.omdb.OmdbSearchPage
import com.sk.app.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.UUID

@Serializable
internal data class LibraryMatch(
    val title: String, val original: String? = null, val year: Int? = null,
    val type: String? = null, val imdb: String? = null, val localId: Long? = null,
    val poster: String? = null, val genres: List<String> = emptyList(),
    val localTier: String? = null, val localStatus: String? = null
)

@Serializable
private data class LibraryBefore(
    val status: String, val rating: Int?, val comment: String, val tier: String?,
    val category: String?, val season: Int?, val finishedAt: Long?, val repeats: Int?, val updatedAt: Long
) {
    constructor(title: MediaTitleEntity) : this(title.status, title.rating, title.comment,
        title.preferenceTier, title.mediaCategory, title.currentSeason, title.finishedAt, title.importedRewatchCount, title.updatedAt)
}

class LibraryImportRepository internal constructor(
    private val db: SkDatabase,
    private val search: suspend (String, OmdbType?, Int?) -> OmdbResult<OmdbSearchPage>,
    private val details: suspend (String) -> OmdbResult<OmdbWork>,
    private val requestSpacingMs: Long = 250
) {
    constructor(db: SkDatabase, catalog: LocalizedMovieSearch) : this(db,
        { query, type, year -> catalog.search(query, 1, type, year) }, { catalog.details(it) })
    private val sessions = db.libraryImportDao()
    private val titles = db.mediaDao()
    private val diary = db.mediaDiaryDao()
    private val worker = Mutex()
    private val commits = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    val history = sessions.observeSessions()
    val settings = sessions.observeSettings()
    fun items(id: String) = sessions.observeItems(id)
    internal fun input(item: LibraryImportItem) = json.decodeFromString<LibraryEntry>(item.input)
    internal fun choices(item: LibraryImportItem) =
        item.matches?.let { json.decodeFromString<List<LibraryMatch>>(it) }.orEmpty()
    internal fun selected(item: LibraryImportItem) =
        item.choice?.let { json.decodeFromString<LibraryMatch>(it) }

    suspend fun create(name: String, document: LibraryDocument): String {
        require(document.entries.isNotEmpty())
        val id = UUID.randomUUID().toString()
        db.withTransaction {
            sessions.insert(LibraryImportSession(id, name.trim().ifEmpty { document.name ?: "Импорт медиатеки" },
                System.currentTimeMillis(), rejected = document.rejected))
            sessions.insertItems(document.entries.mapIndexed { index, entry ->
                LibraryImportItem(id, index, json.encodeToString(LibraryEntry.serializer(), entry))
            })
        }
        return id
    }

    suspend fun changeState(id: String, state: String) = db.withTransaction {
        val session = sessions.session(id) ?: return@withTransaction
        if (session.state in setOf("undone", "applied", "cancelled")) return@withTransaction
        if (state == "queued" && (session.resumeAt ?: 0) > System.currentTimeMillis()) return@withTransaction
        sessions.update(session.copy(state = state, message = null, resumeAt = null))
    }

    suspend fun retry(id: String) = db.withTransaction {
        val session = sessions.session(id) ?: return@withTransaction
        if (session.state in setOf("undone", "applied", "cancelled") ||
            (session.resumeAt ?: 0) > System.currentTimeMillis()) return@withTransaction
        sessions.retry(id)
        sessions.update(session.copy(state = "queued", message = null, resumeAt = null))
    }

    internal suspend fun runQueued() = worker.withLock {
        val index = TitleIndex(titles.getAll())
        for (session in sessions.sessions().asReversed()) {
            if (session.state != "queued") continue
            while (sessions.session(session.id)?.state == "queued") {
                val item = sessions.next(session.id)
                if (item == null) {
                    db.withTransaction {
                        val active = sessions.session(session.id)
                        if (active?.state == "queued") sessions.update(active.copy(state = "review"))
                    }
                    break
                }
                val entry = input(item)
                val resolution = resolve(entry, index)
                db.withTransaction {
                    val active = sessions.session(session.id)
                    if (active?.state == "queued" && sessions.item(session.id, item.position)?.state == "queued") {
                        sessions.update(item.copy(state = resolution.state,
                            matches = json.encodeToString(resolution.matches), choice = resolution.selected?.let {
                                json.encodeToString(LibraryMatch.serializer(), it)
                            }, message = resolution.message))
                        if (resolution.stop) {
                            sessions.update(active.copy(state = "paused", message = resolution.message,
                                resumeAt = resolution.resumeAt))
                        }
                    }
                }
                if (resolution.usedCatalog) delay(requestSpacingMs)
            }
        }
    }

    private data class Resolution(
        val state: String, val matches: List<LibraryMatch> = emptyList(),
        val selected: LibraryMatch? = null, val message: String? = null, val stop: Boolean = false,
        val resumeAt: Long? = null, val usedCatalog: Boolean = false
    )

    private suspend fun resolve(entry: LibraryEntry, index: TitleIndex): Resolution {
        val local = index.find(entry)
        if (entry.recommendation && local.any { it.status == "watched" }) return Resolution("skipped", message = "Уже просмотрено")
        if (local.isNotEmpty()) {
            val matches = local.map { it.match() }
            val single = local.singleOrNull()
            return Resolution(if (single != null) "existing" else "ambiguous", matches,
                single?.match(), if (single != null) "Есть в медиатеке" else null)
        }
        val imdb = entry.imdbId
        if (imdb != null) {
            return when (val result = details(imdb)) {
                is OmdbResult.Err -> result.resolution()
                is OmdbResult.Ok -> Resolution("ready", selected = result.value.let { work ->
                    LibraryMatch(work.titleRu ?: work.title, work.title, work.year, work.type.code, work.imdbId,
                        poster = work.posterUrl, genres = work.genres)
                }, usedCatalog = true)
            }
        }
        val type = when (entry.effectiveType) {
            MediaType.MOVIE, MediaType.CARTOON -> OmdbType.MOVIE
            MediaType.SERIES, MediaType.ANIMATED_SERIES -> OmdbType.SERIES
            else -> null
        }
        val result = search(entry.originalTitle ?: entry.title, type, entry.year)
        if (result is OmdbResult.Err) return result.resolution()
        val matches = (result as OmdbResult.Ok).value.items.filter { it.imdbID.isNotBlank() }.map {
            LibraryMatch(it.titleRu ?: it.Title, it.Title, it.Year.take(4).toIntOrNull(), it.Type, it.imdbID,
                poster = it.Poster?.takeIf { url -> url.startsWith("https://") })
        }.distinctBy { it.imdb }
        val single = matches.singleOrNull()?.takeIf {
            setOf(it.title, it.original).any { value -> normalize(value) in entry.names() }
        }
        return Resolution(when {
            single != null -> "ready"
            matches.isEmpty() -> "missing"
            else -> "ambiguous"
        }, matches, single, usedCatalog = true)
    }

    private fun OmdbResult.Err.resolution() = when (kind) {
        OmdbErrorKind.RATE_LIMIT -> Resolution("queued", message = "Лимит OMDb. Продолжение доступно через сутки.",
            stop = true, resumeAt = System.currentTimeMillis() + 86_400_000, usedCatalog = true)
        OmdbErrorKind.NETWORK -> Resolution("queued", message = "Поиск недоступен. Продолжите после восстановления сети.",
            stop = true, usedCatalog = true)
        OmdbErrorKind.NO_KEY, OmdbErrorKind.NOT_FOUND ->
            Resolution("missing", message = message, usedCatalog = true)
        else -> Resolution("failed", message = message, usedCatalog = true)
    }

    internal suspend fun choose(item: LibraryImportItem, match: LibraryMatch?) = db.withTransaction {
        val current = sessions.item(item.sessionId, item.position) ?: return@withTransaction
        if (current.state == "queued" && sessions.session(current.sessionId)?.state != "paused") return@withTransaction
        if (current.state !in setOf("missing", "ambiguous", "existing", "failed", "ready", "queued")) return@withTransaction
        sessions.update(current.copy(state = if (match?.localId != null) "existing" else "ready",
            choice = match?.let { json.encodeToString(LibraryMatch.serializer(), it) }, message = null))
    }

    suspend fun editQuery(item: LibraryImportItem, query: String): Boolean {
        val edited = LibraryInput.parse(query).entries.singleOrNull() ?: return false
        return db.withTransaction {
            val current = sessions.item(item.sessionId, item.position) ?: return@withTransaction false
            val session = sessions.session(item.sessionId) ?: return@withTransaction false
            if (session.state !in setOf("review", "paused") || current.state in setOf("added", "changed")) return@withTransaction false
            val entry = input(current)
            val updated = entry.copy(title = edited.title, originalTitle = edited.originalTitle,
                imdbId = edited.imdbId, year = edited.year ?: entry.year, source = entry.source ?: entry.title)
            sessions.update(current.copy(input = json.encodeToString(LibraryEntry.serializer(), updated),
                state = "queued", choice = null, matches = null, message = null))
            if ((session.resumeAt ?: 0) <= System.currentTimeMillis()) {
                sessions.update(session.copy(state = "queued", message = null, resumeAt = null))
            }
            true
        }
    }

    suspend fun skip(item: LibraryImportItem) = db.withTransaction {
        val current = sessions.item(item.sessionId, item.position) ?: return@withTransaction
        if (current.state in setOf("missing", "ambiguous", "existing", "failed", "ready")) {
            sessions.update(current.copy(state = "skipped"))
        }
    }

    suspend fun applyReady(id: String): Int = commits.withLock {
        val index = TitleIndex(titles.getAll())
        var applied = 0
        for (item in sessions.items(id).filter { it.state == "ready" }) {
            val changed = apply(item, index = index)
            if (changed != null) {
                index.add(changed)
                applied++
            }
        }
        applied
    }

    internal suspend fun applyExisting(item: LibraryImportItem, replaceTier: Boolean, changeStatus: Boolean) =
        commits.withLock { apply(item, replaceTier, changeStatus, explicit = true) }

    private suspend fun apply(
        item: LibraryImportItem, replaceTier: Boolean = false, changeStatus: Boolean = false,
        explicit: Boolean = false, index: TitleIndex? = null
    ): MediaTitleEntity? = db.withTransaction {
        val session = sessions.session(item.sessionId) ?: return@withTransaction null
        val current = sessions.item(item.sessionId, item.position) ?: return@withTransaction null
        if (session.state !in setOf("review", "paused") || current.state !in setOf("ready", "existing")) return@withTransaction null
        if (current.state == "existing" && !explicit) return@withTransaction null
        val entry = input(current)
        val match = selected(current)
        val imdb = match?.imdb ?: entry.imdbId?.takeIf { match != null }
        val found = match?.localId?.let { titles.getById(it) } ?: imdb?.let { titles.findByImdb(it) }
        val identity = entry.copy(title = match?.title ?: entry.title, originalTitle = match?.original ?: entry.originalTitle,
            year = match?.year ?: entry.year, imdbId = imdb ?: entry.imdbId)
        val local = if (found != null) listOf(found) else (index ?: TitleIndex(titles.getAll())).find(identity)
            .mapNotNull { titles.getById(it.id) }
        if (entry.recommendation && local.any { it.status == "watched" }) {
            sessions.update(current.copy(state = "skipped", message = "Уже просмотрено"))
            return@withTransaction null
        }
        if (local.size > 1 || (local.isNotEmpty() && !explicit)) {
            val matches = local.map { it.match() }
            sessions.update(current.copy(state = if (local.size == 1) "existing" else "ambiguous",
                choice = matches.singleOrNull()?.let { json.encodeToString(LibraryMatch.serializer(), it) },
                matches = json.encodeToString(matches), message = "Медиатека уже содержит подходящую карточку"))
            return@withTransaction null
        }
        val existing = local.singleOrNull()
        if (explicit && existing == null) {
            sessions.update(current.copy(state = "ambiguous", choice = null, message = "Карточка больше недоступна"))
            return@withTransaction null
        }
        val now = System.currentTimeMillis()
        val type = if (entry.effectiveType != MediaType.OTHER) entry.effectiveType else MediaType.byCode(match?.type)
        val status = entry.effectiveStatus
        val tier = PreferenceTier.parse(entry.tier)?.name
        val category = MediaCategory.parse(entry.category)?.name
        val updated = existing?.copy(
            status = if (changeStatus) status.code else existing.status,
            finishedAt = if (changeStatus && status == MediaStatus.WATCHED &&
                existing.status != MediaStatus.WATCHED.code) entry.watchedAt else existing.finishedAt,
            rating = existing.rating ?: entry.personalRating,
            comment = existing.comment.ifBlank { entry.comment.orEmpty() },
            preferenceTier = if (replaceTier && tier != null) tier else existing.preferenceTier ?: tier,
            mediaCategory = existing.mediaCategory ?: category,
            currentSeason = maxOf(existing.currentSeason ?: 0, entry.watchedSeasons ?: 0).takeIf { it > 0 },
            importedRewatchCount = existing.importedRewatchCount ?: entry.rewatchCount
        ) ?: MediaTitleEntity(title = match?.title ?: entry.title, originalTitle = match?.original ?: entry.originalTitle,
            type = type.code, year = match?.year ?: entry.year, genres = match?.genres.orEmpty(), description = "",
            reason = entry.reason.orEmpty(), status = status.code, rating = entry.personalRating, comment = entry.comment.orEmpty(),
            currentSeason = entry.watchedSeasons, currentEpisode = null, totalEpisodes = null, posterPath = null,
            isFavorite = false, addedAt = now, startedAt = null,
            finishedAt = entry.watchedAt.takeIf { status == MediaStatus.WATCHED }, updatedAt = now,
            imdbId = imdb, imdbUrl = imdb?.let { "https://www.imdb.com/title/$it/" }, omdbPosterUrl = match?.poster,
            omdbType = match?.type, preferenceTier = tier, mediaCategory = category, importedRewatchCount = entry.rewatchCount)
        if (updated == existing) {
            sessions.update(current.copy(state = "skipped", message = "Совпадение без изменений"))
            return@withTransaction null
        }
        val saved = if (existing == null) updated.copy(id = titles.insert(updated))
        else updated.copy(updatedAt = now).also { titles.update(it) }
        val watch = if (saved.status == "watched" && existing?.status != "watched" && diary.forMedia(saved.id).isEmpty()) {
            diary.insert(WatchHistoryEntry(mediaId = saved.id, watchedAt = saved.finishedAt, isRewatch = false,
                rating = saved.rating, review = saved.comment))
        } else null
        sessions.update(current.copy(state = if (existing == null) "added" else "changed", mediaId = saved.id,
            before = existing?.let { json.encodeToString(LibraryBefore.serializer(), LibraryBefore(it)) },
            after = fingerprint(saved), watchId = watch))
        saved
    }

    suspend fun conflicts(id: String): Int = sessions.items(id).count { item ->
        val title = item.mediaId?.let { titles.getById(it) }
        item.state in setOf("added", "changed") && (title == null || item.after != fingerprint(title))
    }

    suspend fun undo(id: String): Int = db.withTransaction {
        val session = sessions.session(id) ?: return@withTransaction 0
        if (session.state == "queued" || session.state == "undone") return@withTransaction 0
        var conflicts = 0
        for (item in sessions.items(id).asReversed().filter { it.state in setOf("added", "changed") }) {
            val title = item.mediaId?.let { titles.getById(it) }
            if (title == null || item.after != fingerprint(title)) {
                conflicts++
                sessions.update(item.copy(state = "conflict", message = "Карточка изменилась после импорта"))
                continue
            }
            if (item.before == null) titles.delete(title.id) else {
                val before = json.decodeFromString<LibraryBefore>(item.before)
                item.watchId?.let { diary.delete(it) }
                titles.update(title.copy(status = before.status, rating = before.rating, comment = before.comment,
                    preferenceTier = before.tier, mediaCategory = before.category, currentSeason = before.season,
                    finishedAt = before.finishedAt, importedRewatchCount = before.repeats, updatedAt = before.updatedAt))
            }
            sessions.update(item.copy(state = "undone"))
        }
        sessions.update(session.copy(state = "undone"))
        conflicts
    }

    suspend fun assign(ids: Collection<Long>, tier: PreferenceTier?) = db.withTransaction {
        val now = System.currentTimeMillis()
        ids.distinct().chunked(400).forEach { titles.setTiers(it, tier?.name, now) }
    }

    suspend fun assignAndAdvance(id: Long, tier: PreferenceTier?, progress: String) = db.withTransaction {
        assign(listOf(id), tier)
        saveAssignment(progress)
    }

    suspend fun saveAssignment(value: String) = db.withTransaction {
        val state = sessions.settings() ?: LibraryPreferenceSettings()
        sessions.settings(state.copy(assignment = value))
    }

    suspend fun saveExportOptions(value: String) = db.withTransaction {
        val state = sessions.settings() ?: LibraryPreferenceSettings()
        sessions.settings(state.copy(exportOptions = value))
    }

    private suspend fun fingerprint(title: MediaTitleEntity): String {
        val history = diary.forMedia(title.id).map { it.copy(id = 0, mediaId = 0) }
        val profile = diary.profile(title.id)?.copy(mediaId = 0)
        val episodes = db.mediaEpisodeDao().getForTitle(title.id)
            .map { listOf(it.seasonNumber, it.episodeNumber, it.watchedAt) }
        val lists = db.mediaListDao().listIdsForTitle(title.id)
        val franchise = db.mediaFranchiseDao().franchiseIdForTitle(title.id)
        val value = listOf(title.copy(id = 0, posterPath = title.posterPath?.let { "local" }),
            history, profile, episodes, lists, franchise).joinToString("\u001f")
        return MessageDigest.getInstance("SHA-256").digest(value.encodeToByteArray()).joinToString("") { "%02x".format(it) }
    }

    private class TitleIndex(entries: List<MediaTitleEntity>) {
        private val names = mutableMapOf<String, MutableMap<Long, MediaTitleEntity>>()
        private val ids = mutableMapOf<String, MediaTitleEntity>()
        init { entries.forEach(::add) }

        fun add(title: MediaTitleEntity) {
            title.imdbId?.let { ids[it] = title }
            listOf(title.title, title.originalTitle).map(::normalize).filter(String::isNotBlank).forEach {
                names.getOrPut(it) { mutableMapOf() }[title.id] = title
            }
        }

        fun find(entry: LibraryEntry): List<MediaTitleEntity> {
            entry.imdbId?.let { ids[it]?.let { title -> return listOf(title) } }
            return entry.names().flatMap { names[it]?.values.orEmpty() }.distinctBy { it.id }.filter {
                (entry.year == null || it.year == null || entry.year == it.year) &&
                    (entry.imdbId == null || it.imdbId == null || entry.imdbId == it.imdbId) &&
                    (entry.effectiveType == MediaType.OTHER || it.type == "other" || compatible(entry.effectiveType, it.type))
            }
        }
    }

    private companion object {
        fun normalize(value: String?) = MediaNormalizer.normalize(value.orEmpty())
        fun LibraryEntry.names() = setOf(normalize(title), normalize(originalTitle)).filter(String::isNotBlank)
        fun MediaTitleEntity.match() = LibraryMatch(title, originalTitle, year, type, imdbId, id, omdbPosterUrl,
            localTier = preferenceTier, localStatus = status)
        fun compatible(type: MediaType, code: String) =
            type.code == code || (setOf(type.code, code) in listOf(
                setOf("movie", "cartoon"), setOf("series", "animated_series"), setOf("anime", "series"),
                setOf("anime", "movie")))
    }
}
