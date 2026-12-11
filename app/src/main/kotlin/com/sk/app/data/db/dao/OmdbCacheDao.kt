package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sk.app.data.db.entity.OmdbCacheEntity

/** Кэш ответов OMDb — чтобы карточки и поиск открывались без сети. */
@Dao
interface OmdbCacheDao {

    @Query("SELECT * FROM `omdb_cache` WHERE `cacheKey` = :cacheKey")
    suspend fun get(cacheKey: String): OmdbCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: OmdbCacheEntity)

    @Query("DELETE FROM `omdb_cache` WHERE `fetchedAt` < :before")
    suspend fun trim(before: Long)

    @Query("DELETE FROM `omdb_cache` WHERE kind NOT LIKE 'wiki-%'")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM `omdb_cache`")
    suspend fun count(): Int
}
