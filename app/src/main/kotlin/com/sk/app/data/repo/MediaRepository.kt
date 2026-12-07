package com.sk.app.data.repo

import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.MediaTitleEntity
import com.sk.app.data.PhotoStorage
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaStats
import com.sk.app.domain.MediaStatsCalculator
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import kotlinx.coroutines.flow.Flow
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
    val finishedAt: Long? = null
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
 * Хранение локальное: одна таблица, без внешних сервисов и без сети.
 */
class MediaRepository(
    private val db: SkDatabase,
    private val photoStorage: PhotoStorage
) {

    private val dao = db.mediaDao()

    /** Все тайтлы — поток обновляется при каждом изменении. */
    fun observeTitles(): Flow<List<MediaTitle>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    /** Все тайтлы разом — для промтов, экспорта и статистики. */
    suspend fun allTitles(): List<MediaTitle> = dao.getAll().map { it.toDomain() }

    /** Один тайтл. */
    suspend fun get(id: Long): MediaTitle? = dao.getById(id)?.toDomain()

    /** Один тайтл потоком: карточка обновляется сама после правки. */
    fun observe(id: Long): Flow<MediaTitle?> = dao.observeById(id).map { it?.toDomain() }

    /** Создание или изменение карточки. */
    suspend fun save(input: MediaTitleInput, now: Long = System.currentTimeMillis()): Long {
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
            finishedAt = input.finishedAt,
            updatedAt = now
        )
        return if (existing == null) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            entity.id
        }
    }

    /**
     * Перенос между статусами.
     *
     * Оценка, комментарий, постер и прогресс просмотра при этом сохраняются:
     * меняется только сам статус и связанные с ним даты.
     */
    suspend fun setStatus(id: Long, status: MediaStatus, now: Long = System.currentTimeMillis()) {
        val current = dao.getById(id) ?: return
        val startedAt = when (status) {
            MediaStatus.WATCHED -> current.startedAt ?: now
            MediaStatus.WATCHING -> current.startedAt ?: now
            MediaStatus.PLANNED -> null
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
            finishedAt = existing.finishedAt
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
}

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
    updatedAt = updatedAt
)
