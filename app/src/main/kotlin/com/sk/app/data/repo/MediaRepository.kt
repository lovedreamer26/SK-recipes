package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.entity.WatchHistoryEntry
import com.sk.app.data.db.entity.MediaDiaryProfile
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.MediaEpisodeEntity
import com.sk.app.data.db.entity.MediaTitleEntity
import com.sk.app.data.PhotoStorage
import com.sk.app.data.tmdb.TmdbClient
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaMatchCandidate
import com.sk.app.domain.MediaMatchCodec
import com.sk.app.domain.MediaStats
import com.sk.app.domain.MediaStatsCalculator
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import com.sk.app.domain.MediaWork
import com.sk.app.domain.OmdbMatchCandidate
import com.sk.app.domain.OmdbMatchCodec
import com.sk.app.domain.OmdbType
import com.sk.app.domain.OmdbWork
import com.sk.app.domain.TmdbType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Данные карточки тайтла для сохранения. */
data class MediaTitleInput(
    val id: Long? = null,
    val title: String,
    val originalTitle: String? = null,
    val type: MediaType = MediaType.OTHER,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String = "",
    val reason: String = "",
    val status: MediaStatus = MediaStatus.PLANNED,
    val rating: Int? = null,
    val comment: String = "",
    val currentSeason: Int? = null,
    val currentEpisode: Int? = null,
    val totalEpisodes: Int? = null,
    val posterPath: String? = null,
    val isFavorite: Boolean = false,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val tmdbId: Int? = null,
    val tmdbType: TmdbType? = null,
    val backdropPath: String? = null,
    val tmdbPosterPath: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val runtime: Int? = null,
    val originalLanguage: String? = null,
    val tmdbStatus: String? = null,
    val collectionId: Int? = null,
    val collectionName: String? = null,
    val matchCandidates: List<MediaMatchCandidate> = emptyList(),
    val imdbId: String? = null,
    val imdbRating: Double? = null,
    val imdbVotes: String? = null,
    val metascore: String? = null,
    val rottenTomatoes: String? = null,
    val rated: String? = null,
    val released: String? = null,
    val director: String? = null,
    val actors: String? = null,
    val imdbUrl: String? = null,
    val omdbPosterUrl: String? = null,
    val omdbType: OmdbType? = null,
    val omdbCandidates: List<OmdbMatchCandidate> = emptyList()
)

/** Итог импорта рекомендаций. */
data class MediaImportOutcome(
    val created: Int = 0,
    val skipped: Int = 0,
    val errors: List<String> = emptyList()
)

/**
 * Коллекция произведений «Что посмотреть?».
 *
 * Хранение локальное: база Room без внешних сервисов. Связь с TMDB — по
 * идентификатору, который хранится рядом с карточкой; личные оценки,
 * комментарии и статусы при сверке с TMDB не перезаписываются.
 */
class MediaRepository(
    private val db: SkDatabase,
    private val photoStorage: PhotoStorage,
    private val downloadPoster: (String) -> ByteArray? = photoStorage::downloadImage
) {

    private val omdbCreationMutex = Mutex()
    private val dao = db.mediaDao()
    private val episodeDao = db.mediaEpisodeDao()

    /** Все тайтлы — поток обновляется при каждом изменении. */
    fun observeTitles(): Flow<List<MediaTitle>> = combine(dao.observeAll(), diary.observeProfiles()) { list, profiles ->
        val priorities = profiles.associate { it.mediaId to it.priority }
        list.map { it.toDomain().copy(watchPriority = priorities[it.id] ?: 0) }
    }

    /** Все тайтлы разом — для промтов, экспорта и статистики. */
    suspend fun allTitles(): List<MediaTitle> = dao.getAll().map { it.toDomain() }

    /** Один тайтл. */
    suspend fun get(id: Long): MediaTitle? = dao.getById(id)?.toDomain()

    /** Один тайтл потоком: карточка обновляется сама после правки. */
    fun observe(id: Long): Flow<MediaTitle?> = dao.observeById(id).map { it?.toDomain() }

    /** Тайтлы с указанными статусами — для витрин главного экрана. */
    suspend fun byStatuses(statuses: List<MediaStatus>, limit: Int = 50): List<MediaTitle> =
        dao.recentByStatuses(statuses.map { it.code }, limit).map { it.toDomain() }

    /** Тайтлы с указанными статусами — потоком. */
    fun observeByStatuses(statuses: List<MediaStatus>): Flow<List<MediaTitle>> =
        dao.observeByStatuses(statuses.map { it.code }).map { list -> list.map { it.toDomain() } }

    suspend fun renameTitle(id: Long, title: String) {
        val name = title.trim()
        if (name.isNotEmpty()) dao.renameTitle(id, name, System.currentTimeMillis())
    }

    /** Изменение отзыва сохраняет все прежние внешние и личные данные карточки. */
    suspend fun updatePersonal(id: Long, rating: Int?, comment: String, now: Long = System.currentTimeMillis()) {
        val current = dao.getById(id) ?: return
        dao.update(current.copy(rating = rating?.takeIf { it in 1..10 }, comment = comment.trim(), updatedAt = now))
    }

    val diary = db.mediaDiaryDao()
    private val completion = MutableStateFlow<WatchHistoryEntry?>(null)
    val pendingWatch = completion.asStateFlow()

    fun dismissWatch(eventId: Long) {
        if (completion.value?.id == eventId) completion.value = null
    }

    private suspend fun showWatch(eventId: Long, mediaId: Long) {
        completion.value = diary.forMedia(mediaId).firstOrNull { it.id == eventId }
    }

    suspend fun saveWatchImpressions(entry: WatchHistoryEntry, updatePersonalRating: Boolean = false) {
        db.withTransaction {
            if (diary.forMedia(entry.mediaId).none { it.id == entry.id }) return@withTransaction
            diary.update(entry)
            if (updatePersonalRating) {
                val title = dao.getById(entry.mediaId) ?: return@withTransaction
                dao.update(title.copy(rating = entry.rating, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun updateDiary(id: Long, change: (MediaDiaryProfile) -> MediaDiaryProfile) {
        db.withTransaction {
            if (dao.getById(id) != null) {
                diary.putProfile(change(diary.profile(id) ?: MediaDiaryProfile(id)))
            }
        }
    }

    private suspend fun recordWatch(title: MediaTitleEntity, date: Long?, repeat: Boolean): Long =
        diary.insert(WatchHistoryEntry(
            mediaId = title.id, watchedAt = date, isRewatch = repeat,
            rating = title.rating, review = if (repeat) "" else title.comment,
            durationMinutes = title.runtime?.takeIf { it > 0 && title.type == MediaType.MOVIE.code }
        ))

    suspend fun addRewatch(id: Long, date: Long = System.currentTimeMillis()): Long? {
        val event = db.withTransaction {
            val title = dao.getById(id) ?: return@withTransaction null
            val repeat = diary.forMedia(id).isNotEmpty()
            if (title.status != MediaStatus.WATCHED.code) {
                dao.update(title.copy(status = MediaStatus.WATCHED.code, finishedAt = date, updatedAt = date))
            }
            recordWatch(title, date, repeat)
        }
        if (event != null) showWatch(event, id)
        return event
    }

    /** Создание или изменение карточки. */
    suspend fun save(input: MediaTitleInput, now: Long = System.currentTimeMillis(), promptOnWatch: Boolean = false): Long {
        val (id, event) = db.withTransaction {
            val title = input.title.trim()
            require(title.isNotEmpty()) { "Укажите название произведения" }
            val existing = input.id?.let { dao.getById(it) }
            val entity = MediaTitleEntity(
                id = existing?.id ?: 0,
                title = title,
                originalTitle = input.originalTitle?.trim()?.takeIf { it.isNotEmpty() },
                type = input.type.code,
                year = input.year,
                genres = input.genres.map { it.trim() }.filter { it.isNotEmpty() },
                description = input.description.trim(),
                reason = input.reason.trim(),
                status = input.status.code,
                rating = input.rating?.takeIf { it in 1..10 },
                comment = input.comment.trim(),
                currentSeason = input.currentSeason,
                currentEpisode = input.currentEpisode,
                totalEpisodes = input.totalEpisodes,
                posterPath = input.posterPath,
                isFavorite = input.isFavorite,
                addedAt = existing?.addedAt ?: now,
                startedAt = input.startedAt,
                finishedAt = input.finishedAt ?: if (input.status == MediaStatus.WATCHED) {
                    if (existing?.status == MediaStatus.WATCHED.code) existing.finishedAt else now
                } else null,
                updatedAt = now,
                tmdbId = input.tmdbId ?: existing?.tmdbId,
                tmdbType = input.tmdbType?.code ?: existing?.tmdbType,
                backdropPath = input.backdropPath ?: existing?.backdropPath,
                tmdbPosterPath = input.tmdbPosterPath ?: existing?.tmdbPosterPath,
                voteAverage = input.voteAverage ?: existing?.voteAverage,
                voteCount = input.voteCount ?: existing?.voteCount,
                runtime = input.runtime ?: existing?.runtime,
                originalLanguage = input.originalLanguage ?: existing?.originalLanguage,
                tmdbStatus = input.tmdbStatus ?: existing?.tmdbStatus,
                collectionId = input.collectionId ?: existing?.collectionId,
                collectionName = input.collectionName ?: existing?.collectionName,
                lastSyncedAt = if (input.tmdbId != null) now else existing?.lastSyncedAt,
                matchCandidates = MediaMatchCodec.encode(input.matchCandidates) ?: existing?.matchCandidates,
                imdbId = input.imdbId?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.imdbId,
                imdbRating = input.imdbRating ?: existing?.imdbRating,
                imdbVotes = input.imdbVotes ?: existing?.imdbVotes,
                metascore = input.metascore ?: existing?.metascore,
                rottenTomatoes = input.rottenTomatoes ?: existing?.rottenTomatoes,
                rated = input.rated ?: existing?.rated,
                released = input.released ?: existing?.released,
                director = input.director ?: existing?.director,
                actors = input.actors ?: existing?.actors,
                imdbUrl = input.imdbUrl ?: existing?.imdbUrl,
                omdbPosterUrl = input.omdbPosterUrl ?: existing?.omdbPosterUrl,
                omdbType = input.omdbType?.code ?: existing?.omdbType,
                omdbSyncedAt = if (input.imdbId != null) now else existing?.omdbSyncedAt,
                omdbCandidates = OmdbMatchCodec.encode(input.omdbCandidates) ?: existing?.omdbCandidates,
                preferenceTier = existing?.preferenceTier,
                mediaCategory = existing?.mediaCategory,
                importedRewatchCount = existing?.importedRewatchCount
            )
            val id = if (existing == null) {
                dao.insert(entity)
            } else {
                dao.update(entity)
                entity.id
            }
            val event = if (input.status == MediaStatus.WATCHED && existing?.status != MediaStatus.WATCHED.code) {
                recordWatch(entity.copy(id = id), entity.finishedAt, diary.forMedia(id).isNotEmpty())
            } else null
            id to event
        }
        if (promptOnWatch && event != null) showWatch(event, id)
        return id
    }

    /**
     * Перенос между статусами.
     *
     * Оценка, комментарий, постер и прогресс просмотра при этом сохраняются:
     * меняется только сам статус и связанные с ним даты.
     */
    suspend fun setStatus(id: Long, status: MediaStatus, now: Long = System.currentTimeMillis()): Long? {
        val event = db.withTransaction {
            val current = dao.getById(id) ?: return@withTransaction null
            if (current.status == status.code) return@withTransaction null
            val startedAt = when (status) {
                MediaStatus.WATCHED -> current.startedAt ?: now
                MediaStatus.WATCHING -> current.startedAt ?: now
                MediaStatus.PLANNED, MediaStatus.DEFERRED, MediaStatus.DROPPED -> null
            }
            val finishedAt = when (status) {
                MediaStatus.WATCHED -> now
                else -> null
            }
            dao.update(
                current.copy(
                    status = status.code,
                    startedAt = startedAt,
                    finishedAt = finishedAt,
                    updatedAt = now
                )
            )
            if (status == MediaStatus.WATCHED) recordWatch(current, now, diary.forMedia(id).isNotEmpty()) else null
        }
        if (event != null) showWatch(event, id)
        return event
    }

    /** Отметка «избранное» — независимо от статуса просмотра. */
    suspend fun setFavorite(id: Long, value: Boolean, now: Long = System.currentTimeMillis()) {
        val current = dao.getById(id) ?: return
        dao.update(current.copy(isFavorite = value, updatedAt = now))
    }

    /** Удаление тайтла вместе с его постером. */
    suspend fun delete(id: Long) {
        val current = dao.getById(id) ?: return
        dao.delete(id)
        photoStorage.delete(current.posterPath)
    }

    /** Статистика коллекции. */
    suspend fun statistics(): MediaStats = MediaStatsCalculator.compute(allTitles())

    /**
     * Дополнение существующей карточки данными из рекомендации.
     *
     * Личные оценка, комментарий, прогресс просмотра и постер не трогаются:
     * заполняются только пустые поля.
     */
    suspend fun mergeInto(
        existing: MediaTitle,
        draft: MediaDraft,
        now: Long = System.currentTimeMillis()
    ): Long = save(
        MediaTitleInput(
            id = existing.id,
            title = existing.title,
            originalTitle = existing.originalTitle ?: draft.originalTitle,
            type = if (existing.type == MediaType.OTHER) draft.type else existing.type,
            year = existing.year ?: draft.year,
            genres = if (existing.genres.isEmpty()) draft.genres else existing.genres,
            description = existing.description.ifBlank { draft.description },
            reason = existing.reason.ifBlank { draft.reason },
            status = existing.status,
            rating = existing.rating,
            comment = existing.comment,
            currentSeason = existing.currentSeason,
            currentEpisode = existing.currentEpisode,
            totalEpisodes = existing.totalEpisodes,
            posterPath = existing.posterPath,
            isFavorite = existing.isFavorite,
            startedAt = existing.startedAt,
            finishedAt = existing.finishedAt,
            tmdbId = existing.tmdbId,
            tmdbType = existing.tmdbType,
            backdropPath = existing.backdropPath,
            voteAverage = existing.voteAverage,
            voteCount = existing.voteCount,
            runtime = existing.runtime,
            originalLanguage = existing.originalLanguage,
            tmdbStatus = existing.tmdbStatus,
            collectionId = existing.collectionId,
            collectionName = existing.collectionName,
            matchCandidates = existing.matchCandidates
        ),
        now = now
    )

    /**
     * Импорт заготовок — например, рекомендаций ChatGPT.
     *
     * @param status статус, в который попадают импортированные произведения.
     */
    suspend fun importDrafts(
        drafts: List<MediaDraft>,
        status: MediaStatus = MediaStatus.PLANNED,
        now: Long = System.currentTimeMillis()
    ): MediaImportOutcome {
        var created = 0
        val errors = mutableListOf<String>()
        drafts.forEach { draft ->
            runCatching {
                save(
                    MediaTitleInput(
                        title = draft.title,
                        originalTitle = draft.originalTitle,
                        type = draft.type,
                        year = draft.year,
                        genres = draft.genres,
                        description = draft.description,
                        reason = draft.reason,
                        status = status,
                        rating = draft.rating
                    ),
                    now = now
                )
            }.onSuccess { created++ }
                .onFailure { errors += "«${draft.title}»: ${it.message ?: "не удалось сохранить"}" }
        }
        return MediaImportOutcome(created = created, errors = errors)
    }

    /**
     * Создание карточки по данным TMDB.
     *
     * Если карточка с таким идентификатором TMDB уже есть — она обновляется,
     * а новая не создаётся: дубликатов не появляется.
     */
    suspend fun createFromWork(
        work: MediaWork,
        status: MediaStatus = MediaStatus.PLANNED,
        now: Long = System.currentTimeMillis()
    ): Long {
        val existing = dao.findByTmdb(work.tmdbId, work.tmdbType.code)
        if (existing != null) {
            linkToWork(existing.id, work, now = now)
            return existing.id
        }
        val id = save(work.toInput(status = status), now = now)
        val poster = fetchPoster(work, id)
        if (poster != null) {
            val current = dao.getById(id) ?: return id
            dao.update(current.copy(posterPath = poster, updatedAt = now))
        }
        return id
    }

    /**
     * Сверка карточки с TMDB.
     *
     * Личные оценка, комментарий, статус, избранное и отметки о просмотре
     * не перезаписываются: обновляются только данные из базы.
     */
    suspend fun linkToWork(id: Long, work: MediaWork, now: Long = System.currentTimeMillis()): Long {
        val current = dao.getById(id) ?: return id
        val poster = if (current.posterPath.isNullOrBlank()) fetchPoster(work, id) else null
        dao.update(
            current.copy(
                title = work.title.ifBlank { current.title },
                originalTitle = work.originalTitle ?: current.originalTitle,
                type = if (current.type == MediaType.OTHER.code) work.mediaType.code else current.type,
                year = work.year ?: current.year,
                genres = if (current.genres.isEmpty()) work.genres else current.genres,
                description = current.description.ifBlank { work.overview },
                posterPath = poster ?: current.posterPath,
                tmdbPosterPath = work.posterPath ?: current.tmdbPosterPath,
                backdropPath = work.backdropPath ?: current.backdropPath,
                tmdbId = work.tmdbId,
                tmdbType = work.tmdbType.code,
                voteAverage = work.voteAverage ?: current.voteAverage,
                voteCount = work.voteCount ?: current.voteCount,
                runtime = work.runtime ?: current.runtime,
                originalLanguage = work.originalLanguage ?: current.originalLanguage,
                tmdbStatus = work.tmdbStatus ?: current.tmdbStatus,
                collectionId = work.collectionId ?: current.collectionId,
                collectionName = work.collectionName ?: current.collectionName,
                totalEpisodes = current.totalEpisodes ?: work.totalEpisodes,
                lastSyncedAt = now,
                matchCandidates = null,
                updatedAt = now
            )
        )
        return id
    }

    /**
     * Скачивание постера TMDB в приватный каталог.
     *
     * Картинка хранится рядом с карточкой: постер виден без сети и попадает
     * в резервную копию.
     */
    private suspend fun fetchPoster(work: MediaWork, titleId: Long): String? {
        val url = TmdbClient.posterUrl(work.posterPath, "w342") ?: return null
        val bytes = photoStorage.downloadImage(url) ?: return null
        return photoStorage.savePosterBytes(bytes, titleId)
    }

    /** Карточка, уже связанная с произведением TMDB. */
    suspend fun findByTmdb(tmdbId: Int, tmdbType: TmdbType): MediaTitle? =
        dao.findByTmdb(tmdbId, tmdbType.code)?.toDomain()

    /**
     * Создание карточки по данным OMDb.
     *
     * Если карточка с таким IMDb ID уже есть — она обновляется, а новая не
     * создаётся: дубликатов не появляется.
     */
    suspend fun createFromOmdb(
        work: OmdbWork,
        status: MediaStatus = MediaStatus.PLANNED,
        now: Long = System.currentTimeMillis()
    ): Long = omdbCreationMutex.withLock {
        val existing = dao.findByImdb(work.imdbId)
        if (existing != null) {
            linkToOmdb(existing.id, work, now = now)
            return@withLock existing.id
        }
        val id = save(work.toInput(status = status), now = now, promptOnWatch = true)
        val poster = fetchOmdbPoster(work, id)
        if (poster != null) {
            val current = dao.getById(id) ?: return@withLock id
            dao.update(current.copy(posterPath = poster, updatedAt = now))
        }
        id
    }

    /**
     * Сверка карточки с OMDb.
     *
     * Личные оценка, комментарий, статус, избранное и отметки о просмотре
     * не перезаписываются: обновляются только данные из базы.
     */
    suspend fun linkToOmdb(id: Long, work: OmdbWork, now: Long = System.currentTimeMillis()): Long {
        val current = dao.getById(id) ?: return id
        val poster = if (current.posterPath.isNullOrBlank()) fetchOmdbPoster(work, id) else null
        dao.update(
            current.copy(
                title = current.title.ifBlank { work.title },
                originalTitle = current.originalTitle ?: work.title.takeIf { it != current.title },
                type = if (current.type == MediaType.OTHER.code) work.type.code else current.type,
                year = work.year ?: current.year,
                genres = if (current.genres.isEmpty()) work.genres else current.genres,
                description = current.description.ifBlank { work.plot },
                posterPath = poster ?: current.posterPath,
                omdbPosterUrl = work.posterUrl ?: current.omdbPosterUrl,
                imdbId = work.imdbId,
                omdbType = work.type.code,
                imdbRating = work.imdbRating ?: current.imdbRating,
                imdbVotes = work.imdbVotes ?: current.imdbVotes,
                metascore = work.metascore ?: current.metascore,
                rottenTomatoes = work.rottenTomatoes ?: current.rottenTomatoes,
                rated = work.rated ?: current.rated,
                released = work.released ?: current.released,
                runtime = work.runtimeMinutes ?: current.runtime,
                director = work.director ?: current.director,
                actors = work.actors ?: current.actors,
                imdbUrl = work.imdbUrl ?: current.imdbUrl,
                totalEpisodes = current.totalEpisodes ?: work.totalEpisodes,
                omdbSyncedAt = now,
                omdbCandidates = null,
                updatedAt = now
            )
        )
        return id
    }

    /** Карточка, уже связанная с произведением IMDb. */
    suspend fun findByImdb(imdbId: String): MediaTitle? =
        dao.findByImdb(imdbId.trim())?.toDomain()

    /**
     * Скачивание постера OMDb в приватный каталог.
     *
     * Картинка хранится рядом с карточкой: постер виден без сети.
     */
    private suspend fun fetchOmdbPoster(work: OmdbWork, titleId: Long): String? =
        withContext(Dispatchers.IO) {
            val url = work.posterUrl ?: return@withContext null
            val bytes = downloadPoster(url) ?: return@withContext null
            photoStorage.savePosterBytes(bytes, titleId)
        }

    /**
     * Сохранение кандидатов неоднозначного совпадения.
     *
     * Кандидаты показываются в карточке: пользователь сам выбирает, какое
     * именно произведение имелось в виду.
     */
    suspend fun setMatchCandidates(
        id: Long,
        candidates: List<MediaMatchCandidate>,
        now: Long = System.currentTimeMillis()
    ) {
        val current = dao.getById(id) ?: return
        dao.update(current.copy(matchCandidates = MediaMatchCodec.encode(candidates), updatedAt = now))
    }

    /** Привязка карточки к конкретному произведению TMDB по выбору пользователя. */
    suspend fun applyMatchCandidate(id: Long, candidate: MediaMatchCandidate, now: Long = System.currentTimeMillis()) {
        val work = MediaWork(
            tmdbId = candidate.tmdbId,
            tmdbType = candidate.tmdbType,
            title = candidate.title,
            originalTitle = candidate.originalTitle,
            year = candidate.year,
            posterPath = candidate.posterPath
        )
        linkToWork(id, work, now = now)
    }

    /**
     * Сохранение кандидатов неоднозначного совпадения с базой кино.
     *
     * Кандидаты показываются в карточке: пользователь сам выбирает, какое
     * произведение имелось в виду.
     */
    suspend fun setOmdbMatchCandidates(
        id: Long,
        candidates: List<OmdbMatchCandidate>,
        now: Long = System.currentTimeMillis()
    ) {
        val current = dao.getById(id) ?: return
        dao.update(current.copy(omdbCandidates = OmdbMatchCodec.encode(candidates), updatedAt = now))
    }

    /** Привязка карточки к конкретному произведению IMDb по выбору пользователя. */
    suspend fun applyOmdbMatchCandidate(
        id: Long,
        candidate: OmdbMatchCandidate,
        now: Long = System.currentTimeMillis()
    ) {
        val work = OmdbWork(
            imdbId = candidate.imdbId,
            title = candidate.title,
            year = candidate.year,
            type = candidate.type,
            posterUrl = candidate.posterUrl,
            imdbUrl = com.sk.app.domain.ImdbIds.link(candidate.imdbId)
        )
        linkToOmdb(id, work, now = now)
    }

    // ------------------------------------------------------------- эпизоды

    /** Отметки о просмотренных эпизодах — потоком. */
    fun observeWatchedEpisodes(titleId: Long): Flow<List<MediaEpisodeEntity>> =
        episodeDao.observeForTitle(titleId)

    /** Отметки о просмотренных эпизодах. */
    suspend fun watchedEpisodes(titleId: Long): List<MediaEpisodeEntity> =
        episodeDao.getForTitle(titleId)

    /** Отметка одного эпизода. */
    suspend fun setEpisodeWatched(
        titleId: Long,
        seasonNumber: Int,
        episodeNumber: Int,
        watched: Boolean,
        now: Long = System.currentTimeMillis()
    ) {
        if (watched) {
            episodeDao.insert(MediaEpisodeEntity(titleId, seasonNumber, episodeNumber, now))
        } else {
            episodeDao.deleteOne(titleId, seasonNumber, episodeNumber)
        }
        val total = episodeDao.countForTitle(titleId)
        val entity = dao.getById(titleId) ?: return
        val progress = if (total > 0) {
            entity.copy(
                currentSeason = entity.currentSeason,
                currentEpisode = entity.currentEpisode,
                totalEpisodes = entity.totalEpisodes ?: total,
                updatedAt = now
            )
        } else {
            entity.copy(updatedAt = now)
        }
        dao.update(progress)
    }

    /** Отметка всего сезона. */
    suspend fun setSeasonWatched(
        titleId: Long,
        seasonNumber: Int,
        episodeCount: Int,
        watched: Boolean,
        now: Long = System.currentTimeMillis()
    ) {
        if (watched) {
            val items = (1..episodeCount.coerceAtLeast(0)).map {
                MediaEpisodeEntity(titleId, seasonNumber, it, now)
            }
            if (items.isNotEmpty()) episodeDao.insertAll(items)
        } else {
            episodeDao.deleteSeason(titleId, seasonNumber)
        }
        val total = episodeDao.countForTitle(titleId)
        val entity = dao.getById(titleId) ?: return
        dao.update(entity.copy(totalEpisodes = entity.totalEpisodes ?: total, updatedAt = now))
    }

    /** Снятие всех отметок сериала. */
    suspend fun clearEpisodes(titleId: Long, now: Long = System.currentTimeMillis()) {
        episodeDao.deleteForTitle(titleId)
        val entity = dao.getById(titleId) ?: return
        dao.update(entity.copy(currentSeason = null, currentEpisode = null, updatedAt = now))
    }
}

/**
 * Данные OMDb в форму ввода карточки.
 *
 * Тип OMDb переносится в тип коллекции: `movie` — фильм, `series` — сериал.
 * Аниме, мультфильмы и мультсериалы в базе лежат среди фильмов и сериалов,
 * поэтому отдельная классификация для них не заводится.
 */
fun OmdbWork.toInput(status: MediaStatus = MediaStatus.PLANNED): MediaTitleInput = MediaTitleInput(
    title = titleRu ?: title,
    originalTitle = title,
    type = if (type == OmdbType.SERIES) MediaType.SERIES else MediaType.MOVIE,
    year = year,
    genres = genres,
    description = plot,
    status = status,
    totalEpisodes = totalEpisodes,
    runtime = runtimeMinutes,
    imdbId = imdbId,
    imdbRating = imdbRating,
    imdbVotes = imdbVotes,
    metascore = metascore,
    rottenTomatoes = rottenTomatoes,
    rated = rated,
    released = released,
    director = director,
    actors = actors,
    imdbUrl = imdbUrl,
    omdbPosterUrl = posterUrl,
    omdbType = type
)

/** Данные TMDB в форму ввода карточки. */
fun MediaWork.toInput(status: MediaStatus = MediaStatus.PLANNED): MediaTitleInput = MediaTitleInput(    title = title,
    originalTitle = originalTitle,
    type = mediaType,
    year = year,
    genres = genres,
    description = overview,
    status = status,
    posterPath = null,
    tmdbId = tmdbId,
    tmdbType = tmdbType,
    backdropPath = backdropPath,
    tmdbPosterPath = posterPath,
    voteAverage = voteAverage,
    voteCount = voteCount,
    runtime = runtime,
    originalLanguage = originalLanguage,
    tmdbStatus = tmdbStatus,
    collectionId = collectionId,
    collectionName = collectionName
)

/** Перевод сущности в доменную модель. */
fun MediaTitleEntity.toDomain(): MediaTitle = MediaTitle(
    id = id,
    title = title,
    originalTitle = originalTitle,
    type = MediaType.byCode(type),
    year = year,
    genres = genres,
    description = description,
    status = MediaStatus.byCode(status),
    rating = rating,
    comment = comment,
    currentSeason = currentSeason,
    currentEpisode = currentEpisode,
    totalEpisodes = totalEpisodes,
    posterPath = posterPath,
    isFavorite = isFavorite,
    addedAt = addedAt,
    startedAt = startedAt,
    finishedAt = finishedAt,
    updatedAt = updatedAt,
    tmdbId = tmdbId,
    tmdbType = tmdbType?.let { TmdbType.byCode(it) },
    backdropPath = backdropPath,
    tmdbPosterPath = tmdbPosterPath,
    voteAverage = voteAverage,
    voteCount = voteCount,
    runtime = runtime,
    originalLanguage = originalLanguage,
    tmdbStatus = tmdbStatus,
    collectionId = collectionId,
    collectionName = collectionName,
    lastSyncedAt = lastSyncedAt,
    matchCandidates = MediaMatchCodec.decode(matchCandidates),
    imdbId = imdbId,
    imdbRating = imdbRating,
    imdbVotes = imdbVotes,
    metascore = metascore,
    rottenTomatoes = rottenTomatoes,
    rated = rated,
    released = released,
    director = director,
    actors = actors,
    imdbUrl = imdbUrl,
    omdbPosterUrl = omdbPosterUrl,
    omdbType = omdbType?.let { OmdbType.byCode(it) },
    omdbSyncedAt = omdbSyncedAt,
    omdbCandidates = OmdbMatchCodec.decode(omdbCandidates),
    preferenceTier = com.sk.app.domain.PreferenceTier.parse(preferenceTier),
    mediaCategory = com.sk.app.domain.MediaCategory.parse(mediaCategory),
    importedRewatchCount = importedRewatchCount
)
