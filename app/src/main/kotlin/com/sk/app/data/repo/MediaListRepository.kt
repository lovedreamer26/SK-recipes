package com.sk.app.data.repo

import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.MediaListEntity
import com.sk.app.data.db.entity.MediaListItemEntity
import com.sk.app.domain.MediaList
import com.sk.app.domain.MediaTitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Пользовательские подборки.
 *
 * Подборка — личный набор: название, описание, обложка, состав и порядок
 * карточек. Порядок задаётся вручную и хранится отдельно от коллекции.
 */
class MediaListRepository(db: SkDatabase) {

    private val dao = db.mediaListDao()

    /** Все подборки. */
    fun observeLists(): Flow<List<MediaList>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    /** Одна подборка. */
    fun observeList(id: String): Flow<MediaList?> = dao.observeById(id).map { it?.toDomain() }

    /** Состав подборки. */
    fun observeTitles(listId: String): Flow<List<MediaTitle>> =
        dao.observeTitles(listId).map { list -> list.map { it.toDomain() } }

    /** Состав всех подборок сразу — для главного экрана. */
    fun observeAllItems(): Flow<List<MediaListItemEntity>> = dao.observeAllItems()

    /** Создание подборки. */
    suspend fun create(
        name: String,
        description: String = "",
        coverPath: String? = null,
        now: Long = System.currentTimeMillis()
    ): String {
        val id = UUID.randomUUID().toString()
        val count = dao.count()
        dao.upsert(
            MediaListEntity(
                id = id,
                name = name.trim().ifBlank { "Новая подборка" },
                description = description.trim(),
                coverPath = coverPath,
                createdAt = now,
                updatedAt = now,
                sortOrder = count,
                isFavorite = false
            )
        )
        return id
    }

    /** Изменение подборки. */
    suspend fun update(list: MediaList, now: Long = System.currentTimeMillis()) {
        dao.upsert(
            MediaListEntity(
                id = list.id,
                name = list.name.trim().ifBlank { "Подборка" },
                description = list.description.trim(),
                coverPath = list.coverPath,
                createdAt = list.createdAt,
                updatedAt = now,
                sortOrder = list.sortOrder,
                isFavorite = list.isFavorite
            )
        )
    }

    /** Удаление подборки: её состав удаляется вместе с ней. */
    suspend fun delete(id: String) = dao.delete(id)

    /**
     * Добавление произведения в подборку.
     *
     * @return `true`, если произведение добавлено; `false`, если оно уже было
     * в подборке — повторно ничего не добавляется.
     */
    suspend fun addTitle(listId: String, titleId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val ids = dao.itemIds(listId)
        if (ids.contains(titleId)) return false
        dao.upsertItem(
            MediaListItemEntity(
                listId = listId,
                titleId = titleId,
                sortOrder = ids.size,
                addedAt = now
            )
        )
        touch(listId, now)
        return true
    }

    /** Удаление произведения из подборки. */
    suspend fun removeTitle(listId: String, titleId: Long, now: Long = System.currentTimeMillis()) {
        dao.deleteItem(listId, titleId)
        resequence(listId)
        touch(listId, now)
    }

    /** Перестановка произведения в подборке. */
    suspend fun moveTitle(listId: String, titleId: Long, newIndex: Int, now: Long = System.currentTimeMillis()) {
        val ids = dao.itemIds(listId).toMutableList()
        val current = ids.indexOf(titleId)
        if (current < 0) return
        val target = newIndex.coerceIn(0, ids.lastIndex)
        ids.removeAt(current)
        ids.add(target, titleId)
        ids.forEachIndexed { index, id -> dao.updateItemOrder(listId, id, index) }
        touch(listId, now)
    }

    /** Обложка подборки — постер первого произведения. */
    suspend fun refreshCover(listId: String, now: Long = System.currentTimeMillis()) {
        val first = dao.titles(listId).firstOrNull()
        val list = dao.getById(listId) ?: return
        val cover = first?.posterPath
        if (cover != list.coverPath) {
            dao.upsert(list.copy(coverPath = cover, updatedAt = now))
        }
    }

    /** Обновление времени изменения подборки. */
    private suspend fun touch(listId: String, now: Long) {
        val list = dao.getById(listId) ?: return
        dao.upsert(list.copy(updatedAt = now))
    }

    /** Перенумерация порядка после удаления. */
    private suspend fun resequence(listId: String) {
        dao.itemIds(listId).forEachIndexed { index, id -> dao.updateItemOrder(listId, id, index) }
    }
}

/** Перевод сущности в доменную модель. */
fun MediaListEntity.toDomain(): MediaList = MediaList(
    id = id,
    name = name,
    description = description,
    coverPath = coverPath,
    createdAt = createdAt,
    updatedAt = updatedAt,
    sortOrder = sortOrder,
    isFavorite = isFavorite
)
