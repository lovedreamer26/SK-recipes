package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sk.app.data.db.entity.TmdbCacheEntity

/** Кэш ответов TMDB — чтобы витрины и карточки открывались без сети. */
@Dao
interface TmdbCacheDao {

    @Query("SELECT * FROM `tmdb_cache` WHERE `cacheKey` = :cacheKey")
    suspend fun get(cacheKey: String): TmdbCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: TmdbCacheEntity)

    @Query("DELETE FROM `tmdb_cache` WHERE `fetchedAt` < :before")
    suspend fun trim(before: Long)

    @Query("SELECT COUNT(*) FROM `tmdb_cache`")
    suspend fun count(): Int
}
