package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.MediaTitleEntity
import kotlinx.coroutines.flow.Flow

/** Доступ к коллекции произведений. */
@Dao
interface MediaDao {

    @Query("SELECT * FROM `media_titles` ORDER BY `addedAt` DESC")
    fun observeAll(): Flow<List<MediaTitleEntity>>

    @Query("SELECT * FROM `media_titles` WHERE `id` = :id")
    suspend fun getById(id: Long): MediaTitleEntity?

    /** Один тайтл потоком: карточка сама обновляется после правки. */
    @Query("SELECT * FROM `media_titles` WHERE `id` = :id")
    fun observeById(id: Long): Flow<MediaTitleEntity?>

    @Query("SELECT * FROM `media_titles` ORDER BY `addedAt` DESC")
    suspend fun getAll(): List<MediaTitleEntity>

    @Insert
    suspend fun insert(entity: MediaTitleEntity): Long

    @Update
    suspend fun update(entity: MediaTitleEntity)

    @Query("DELETE FROM `media_titles` WHERE `id` = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM `media_titles`")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM `media_titles`")
    suspend fun count(): Int
}
