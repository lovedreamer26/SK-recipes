package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.sk.app.data.db.entity.MediaEpisodeEntity
import kotlinx.coroutines.flow.Flow

/** Отметки о просмотренных эпизодах. */
@Dao
interface MediaEpisodeDao {

    @Query("SELECT * FROM `media_episodes` WHERE `titleId` = :titleId")
    fun observeForTitle(titleId: Long): Flow<List<MediaEpisodeEntity>>

    @Query("SELECT * FROM `media_episodes` WHERE `titleId` = :titleId")
    suspend fun getForTitle(titleId: Long): List<MediaEpisodeEntity>

    @Query("SELECT COUNT(*) FROM `media_episodes` WHERE `titleId` = :titleId")
    suspend fun countForTitle(titleId: Long): Int

    /** Все отметки разом — для резервной копии. */
    @Query("SELECT * FROM `media_episodes` ORDER BY `titleId` ASC, `seasonNumber` ASC, `episodeNumber` ASC")
    suspend fun all(): List<MediaEpisodeEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MediaEpisodeEntity)

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<MediaEpisodeEntity>)

    @Query(
        "DELETE FROM `media_episodes` WHERE `titleId` = :titleId " +
            "AND `seasonNumber` = :seasonNumber AND `episodeNumber` = :episodeNumber"
    )
    suspend fun deleteOne(titleId: Long, seasonNumber: Int, episodeNumber: Int)

    @Query(
        "DELETE FROM `media_episodes` WHERE `titleId` = :titleId AND `seasonNumber` = :seasonNumber"
    )
    suspend fun deleteSeason(titleId: Long, seasonNumber: Int)

    @Query("DELETE FROM `media_episodes` WHERE `titleId` = :titleId")
    suspend fun deleteForTitle(titleId: Long)

    /** Удаление всех отметок. */
    @Query("DELETE FROM `media_episodes`")
    suspend fun deleteAll()
}
