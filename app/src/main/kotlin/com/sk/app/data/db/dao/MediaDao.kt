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

    @Query("UPDATE media_titles SET originalTitle = COALESCE(originalTitle, title), title = :title, updatedAt = :now WHERE id = :id")
    suspend fun renameTitle(id: Long, title: String, now: Long)

    @Update
    suspend fun update(entity: MediaTitleEntity)

    @Query("DELETE FROM `media_titles` WHERE `id` = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE media_titles SET preferenceTier = :tier, updatedAt = :now WHERE id IN (:ids) AND preferenceTier IS NOT :tier")
    suspend fun setTiers(ids: List<Long>, tier: String?, now: Long)

    @Query("DELETE FROM `media_titles`")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM `media_titles`")
    suspend fun count(): Int

    /** Карточка, уже связанная с произведением TMDB. */
    @Query("SELECT * FROM `media_titles` WHERE `tmdbId` = :tmdbId AND `tmdbType` = :tmdbType LIMIT 1")
    suspend fun findByTmdb(tmdbId: Int, tmdbType: String): MediaTitleEntity?

    /** Карточка, уже связанная с произведением IMDb. */
    @Query("SELECT * FROM `media_titles` WHERE `imdbId` = :imdbId LIMIT 1")
    suspend fun findByImdb(imdbId: String): MediaTitleEntity?

    /** Карточки с указанными статусами — для витрин главного экрана. */
    @Query("SELECT * FROM `media_titles` WHERE `status` IN (:statuses) ORDER BY `updatedAt` DESC LIMIT :limit")
    suspend fun recentByStatuses(statuses: List<String>, limit: Int): List<MediaTitleEntity>

    /** Карточки с указанными статусами — потоком. */
    @Query("SELECT * FROM `media_titles` WHERE `status` IN (:statuses) ORDER BY `updatedAt` DESC")
    fun observeByStatuses(statuses: List<String>): Flow<List<MediaTitleEntity>>
}
