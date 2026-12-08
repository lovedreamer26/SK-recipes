package com.sk.app.data.repo

import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.MediaFranchiseEntity
import com.sk.app.data.db.entity.MediaFranchiseItemEntity
import com.sk.app.domain.MediaFranchise
import com.sk.app.domain.MediaTitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Кинофраншизы.
 *
 * Франшиза — это коллекция TMDB: несколько произведений одного цикла.
 * Сохраняется локально, чтобы части франшизы можно было собрать вместе,
 * даже если часть из них ещё не добавлена в коллекцию.
 */
class MediaFranchiseRepository(db: SkDatabase) {

    private val dao = db.mediaFranchiseDao()

    /** Все кинофраншизы. */
    fun observeAll(): Flow<List<MediaFranchise>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    /** Одна франшиза. */
    fun observeById(id: Int): Flow<MediaFranchise?> = dao.observeById(id).map { it?.toDomain() }

    /** Состав франшизы. */
    fun observeTitles(franchiseId: Int): Flow<List<MediaTitle>> =
        dao.observeTitles(franchiseId).map { list -> list.map { it.toDomain() } }

    /** Сохранение франшизы. */
    suspend fun save(franchise: MediaFranchise, now: Long = System.currentTimeMillis()) {
        val existing = dao.getById(franchise.id)
        dao.upsert(
            MediaFranchiseEntity(
                id = franchise.id,
                name = franchise.name.trim().ifBlank { "Франшиза" },
                overview = franchise.overview.trim(),
                posterPath = franchise.posterPath,
                backdropPath = franchise.backdropPath,
                addedAt = existing?.addedAt ?: franchise.addedAt.takeIf { it > 0 } ?: now,
                updatedAt = now,
                sortOrder = existing?.sortOrder ?: dao.count()
            )
        )
    }

    /** Удаление франшизы: её состав удаляется вместе с ней. */
    suspend fun delete(id: Int) = dao.delete(id)

    /** Добавление произведения во франшизу. */
    suspend fun addTitle(franchiseId: Int, titleId: Long) {
        val ids = dao.itemIds(franchiseId)
        if (ids.contains(titleId)) return
        dao.upsertItem(
            MediaFranchiseItemEntity(
                franchiseId = franchiseId,
                titleId = titleId,
                sortOrder = ids.size
            )
        )
    }

    /** Удаление произведения из франшизы. */
    suspend fun removeTitle(franchiseId: Int, titleId: Long) = dao.deleteItem(franchiseId, titleId)

    /** Франшиза, в которой уже состоит произведение. */
    suspend fun findByTitle(titleId: Long): Int? = dao.franchiseIdForTitle(titleId)
}

/** Перевод сущности в доменную модель. */
fun MediaFranchiseEntity.toDomain(): MediaFranchise = MediaFranchise(
    id = id,
    name = name,
    overview = overview,
    posterPath = posterPath,
    backdropPath = backdropPath,
    addedAt = addedAt,
    updatedAt = updatedAt,
    sortOrder = sortOrder
)
