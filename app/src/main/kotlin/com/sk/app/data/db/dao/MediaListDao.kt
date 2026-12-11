package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sk.app.data.db.entity.MediaListEntity
import com.sk.app.data.db.entity.MediaListItemEntity
import com.sk.app.data.db.entity.MediaTitleEntity
import kotlinx.coroutines.flow.Flow

/** Пользовательские подборки и их состав. */
@Dao
interface MediaListDao {

    @Query("SELECT * FROM `media_lists` ORDER BY `sortOrder` ASC, `name` ASC")
    fun observeAll(): Flow<List<MediaListEntity>>

    @Query("SELECT * FROM `media_lists` WHERE `id` = :id")
    fun observeById(id: String): Flow<MediaListEntity?>

    @Query("SELECT * FROM `media_lists` WHERE `id` = :id")
    suspend fun getById(id: String): MediaListEntity?

    @Query("SELECT COUNT(*) FROM `media_lists`")
    suspend fun count(): Int

    /** Все подборки разом — для резервной копии. */
    @Query("SELECT * FROM `media_lists` ORDER BY `sortOrder` ASC, `name` ASC")
    suspend fun lists(): List<MediaListEntity>

    /** Состав всех подборок разом — для резервной копии. */
    @Query("SELECT * FROM `media_list_items` ORDER BY `listId` ASC, `sortOrder` ASC")
    suspend fun allItems(): List<MediaListItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MediaListEntity)

    @Query("DELETE FROM `media_lists` WHERE `id` = :id")
    suspend fun delete(id: String)

    /** Удаление всех подборок. */
    @Query("DELETE FROM `media_lists`")
    suspend fun deleteAll()

    /** Удаление состава всех подборок. */
    @Query("DELETE FROM `media_list_items`")
    suspend fun deleteAllItems()

    @Query("SELECT * FROM `media_list_items` WHERE `listId` = :listId ORDER BY `sortOrder` ASC, `addedAt` ASC")
    fun observeItems(listId: String): Flow<List<MediaListItemEntity>>

    @Query("SELECT `titleId` FROM `media_list_items` WHERE `listId` = :listId ORDER BY `sortOrder` ASC")
    suspend fun itemIds(listId: String): List<Long>

    @Query("SELECT COUNT(*) FROM `media_list_items` WHERE `titleId` = :titleId")
    suspend fun countItemsForTitle(titleId: Long): Int

    @Query("SELECT listId FROM media_list_items WHERE titleId = :titleId ORDER BY listId")
    suspend fun listIdsForTitle(titleId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(entity: MediaListItemEntity)

    @Query("DELETE FROM `media_list_items` WHERE `listId` = :listId AND `titleId` = :titleId")
    suspend fun deleteItem(listId: String, titleId: Long)

    @Query("UPDATE `media_list_items` SET `sortOrder` = :sortOrder WHERE `listId` = :listId AND `titleId` = :titleId")
    suspend fun updateItemOrder(listId: String, titleId: Long, sortOrder: Int)

    @Query("SELECT * FROM `media_list_items` ORDER BY `listId` ASC, `sortOrder` ASC")
    fun observeAllItems(): Flow<List<MediaListItemEntity>>

    /** Состав подборки — вместе с карточками. */
    @Query(
        "SELECT t.* FROM `media_titles` t " +
            "INNER JOIN `media_list_items` i ON i.`titleId` = t.`id` " +
            "WHERE i.`listId` = :listId ORDER BY i.`sortOrder` ASC, i.`addedAt` ASC"
    )
    fun observeTitles(listId: String): Flow<List<MediaTitleEntity>>

    /** Состав подборки разом. */
    @Query(
        "SELECT t.* FROM `media_titles` t " +
            "INNER JOIN `media_list_items` i ON i.`titleId` = t.`id` " +
            "WHERE i.`listId` = :listId ORDER BY i.`sortOrder` ASC, i.`addedAt` ASC"
    )
    suspend fun titles(listId: String): List<MediaTitleEntity>
}
