package com.sk.app.data.db.entity

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "library_import_sessions")
data class LibraryImportSession(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val state: String = "queued",
    val rejected: Int = 0,
    val message: String? = null,
    val resumeAt: Long? = null
)

@Serializable
@Entity(
    tableName = "library_import_items",
    primaryKeys = ["sessionId", "position"],
    foreignKeys = [ForeignKey(entity = LibraryImportSession::class, parentColumns = ["id"],
        childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["sessionId", "state", "position"])]
)
data class LibraryImportItem(
    val sessionId: String,
    val position: Int,
    val input: String,
    val state: String = "queued",
    val matches: String? = null,
    val choice: String? = null,
    val message: String? = null,
    val mediaId: Long? = null,
    val before: String? = null,
    val after: String? = null,
    val watchId: Long? = null
)

@Serializable
@Entity(tableName = "library_preferences_settings")
data class LibraryPreferenceSettings(
    @PrimaryKey val id: Int = 1,
    val assignment: String = "",
    val exportOptions: String = ""
)

@Dao
interface LibraryImportDao {
    @Query("SELECT * FROM library_import_sessions ORDER BY createdAt DESC")
    fun observeSessions(): Flow<List<LibraryImportSession>>
    @Query("SELECT * FROM library_import_sessions ORDER BY createdAt DESC")
    suspend fun sessions(): List<LibraryImportSession>
    @Query("SELECT * FROM library_import_sessions WHERE id = :id")
    suspend fun session(id: String): LibraryImportSession?
    @Query("SELECT * FROM library_import_items WHERE sessionId = :id ORDER BY position")
    fun observeItems(id: String): Flow<List<LibraryImportItem>>
    @Query("SELECT * FROM library_import_items WHERE sessionId = :id ORDER BY position")
    suspend fun items(id: String): List<LibraryImportItem>
    @Query("SELECT * FROM library_import_items WHERE sessionId = :id AND position = :position")
    suspend fun item(id: String, position: Int): LibraryImportItem?
    @Query("SELECT * FROM library_import_items WHERE sessionId = :id AND state = 'queued' ORDER BY position LIMIT 1")
    suspend fun next(id: String): LibraryImportItem?
    @Insert suspend fun insert(session: LibraryImportSession)
    @Insert suspend fun insertItems(items: List<LibraryImportItem>)
    @Update suspend fun update(session: LibraryImportSession)
    @Update suspend fun update(item: LibraryImportItem)
    @Query("UPDATE library_import_items SET state = 'queued', message = NULL WHERE sessionId = :id AND state = 'failed'")
    suspend fun retry(id: String)
    @Query("SELECT * FROM library_preferences_settings WHERE id = 1")
    fun observeSettings(): Flow<LibraryPreferenceSettings?>
    @Query("SELECT * FROM library_preferences_settings WHERE id = 1")
    suspend fun settings(): LibraryPreferenceSettings?
    @androidx.room.Upsert suspend fun settings(value: LibraryPreferenceSettings)
    @Query("DELETE FROM library_import_sessions") suspend fun clearSessions()
    @Query("DELETE FROM library_preferences_settings") suspend fun clearSettings()
}
