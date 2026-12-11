package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "media_diary_profiles",
    foreignKeys = [ForeignKey(entity = MediaTitleEntity::class, parentColumns = ["id"],
        childColumns = ["mediaId"], onDelete = ForeignKey.CASCADE)]
)
data class MediaDiaryProfile(
    @PrimaryKey val mediaId: Long,
    val priority: Int = 0,
    val note: String = "",
    val links: List<String> = emptyList()
)

@Entity(
    tableName = "watch_history",
    foreignKeys = [ForeignKey(entity = MediaTitleEntity::class, parentColumns = ["id"],
        childColumns = ["mediaId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("mediaId")]
)
data class WatchHistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: Long,
    val watchedAt: Long?,
    val isRewatch: Boolean,
    val rating: Int? = null,
    val durationMinutes: Int? = null,
    val impressions: List<String> = emptyList(),
    val review: String = "",
    val rewatchPreference: String? = null
)

@Dao
interface MediaDiaryDao {
    @Query("SELECT * FROM media_diary_profiles") fun observeProfiles(): Flow<List<MediaDiaryProfile>>
    @Query("SELECT * FROM media_diary_profiles") suspend fun profiles(): List<MediaDiaryProfile>
    @Query("SELECT * FROM media_diary_profiles WHERE mediaId = :id") suspend fun profile(id: Long): MediaDiaryProfile?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putProfile(profile: MediaDiaryProfile)
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC, id DESC") fun observeHistory(): Flow<List<WatchHistoryEntry>>
    @Query("SELECT * FROM watch_history ORDER BY id") suspend fun history(): List<WatchHistoryEntry>
    @Query("SELECT * FROM watch_history WHERE mediaId = :id ORDER BY watchedAt DESC, id DESC")
    suspend fun forMedia(id: Long): List<WatchHistoryEntry>
    @Insert suspend fun insert(entry: WatchHistoryEntry): Long
    @Update suspend fun update(entry: WatchHistoryEntry)
    @Query("DELETE FROM watch_history WHERE id = :id") suspend fun delete(id: Long)
}
