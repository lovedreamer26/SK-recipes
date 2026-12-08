package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sk.app.data.db.entity.MediaFranchiseEntity
import com.sk.app.data.db.entity.MediaFranchiseItemEntity
import com.sk.app.data.db.entity.MediaTitleEntity
import kotlinx.coroutines.flow.Flow

/** Кинофраншизы и их состав. */
@Dao
interface MediaFranchiseDao {

    @Query("SELECT * FROM `media_franchises` ORDER BY `sortOrder` ASC, `name` ASC")
    fun observeAll(): Flow<List<MediaFranchiseEntity>>

    @Query("SELECT * FROM `media_franchises` WHERE `id` = :id")
    fun observeById(id: Int): Flow<MediaFranchiseEntity?>

    @Query("SELECT * FROM `media_franchises` WHERE `id` = :id")
    suspend fun getById(id: Int): MediaFranchiseEntity?

    @Query("SELECT COUNT(*) FROM `media_franchises`")
    suspend fun count(): Int

    /** Все франшизы разом — для резервной копии. */
    @Query("SELECT * FROM `media_franchises` ORDER BY `sortOrder` ASC, `name` ASC")
    suspend fun franchises(): List<MediaFranchiseEntity>

    /** Состав всех франшиз разом — для резервной копии. */
    @Query("SELECT * FROM `media_franchise_items` ORDER BY `franchiseId` ASC, `sortOrder` ASC")
    suspend fun allItems(): List<MediaFranchiseItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MediaFranchiseEntity)

    @Query("DELETE FROM `media_franchises` WHERE `id` = :id")
    suspend fun delete(id: Int)

    /** Удаление всех франшиз. */
    @Query("DELETE FROM `media_franchises`")
    suspend fun deleteAll()

    /** Удаление состава всех франшиз. */
    @Query("DELETE FROM `media_franchise_items`")
    suspend fun deleteAllItems()

    @Query("SELECT * FROM `media_franchise_items` WHERE `franchiseId` = :franchiseId ORDER BY `sortOrder` ASC")
    fun observeItems(franchiseId: Int): Flow<List<MediaFranchiseItemEntity>>

    @Query("SELECT `titleId` FROM `media_franchise_items` WHERE `franchiseId` = :franchiseId ORDER BY `sortOrder` ASC")
    suspend fun itemIds(franchiseId: Int): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(entity: MediaFranchiseItemEntity)

    @Query("DELETE FROM `media_franchise_items` WHERE `franchiseId` = :franchiseId AND `titleId` = :titleId")
    suspend fun deleteItem(franchiseId: Int, titleId: Long)

    /** Состав франшизы — вместе с карточками. */
    @Query(
        "SELECT t.* FROM `media_titles` t " +
            "INNER JOIN `media_franchise_items` i ON i.`titleId` = t.`id` " +
            "WHERE i.`franchiseId` = :franchiseId ORDER BY i.`sortOrder` ASC"
    )
    fun observeTitles(franchiseId: Int): Flow<List<MediaTitleEntity>>

    /** Франшиза, в которой состоит произведение. */
    @Query("SELECT `franchiseId` FROM `media_franchise_items` WHERE `titleId` = :titleId LIMIT 1")
    suspend fun franchiseIdForTitle(titleId: Long): Int?
}
