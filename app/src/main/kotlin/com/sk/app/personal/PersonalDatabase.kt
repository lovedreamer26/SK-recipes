package com.sk.app.personal

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalDao {
    @Query("SELECT * FROM personal_entries WHERE section = :section ORDER BY pinned DESC, sortOrder, updatedAt DESC")
    fun observe(section: String): Flow<List<PersonalEntry>>
    @Query("SELECT * FROM personal_entries") suspend fun entries(): List<PersonalEntry>
    @Query("SELECT * FROM personal_entries WHERE id = :id") suspend fun entry(id: String): PersonalEntry?
    @Query("SELECT * FROM personal_attachments") suspend fun attachments(): List<PersonalAttachment>
    @Query("SELECT a.* FROM personal_attachments a INNER JOIN personal_entries e ON e.id = a.entryId WHERE e.section = :section")
    fun observeAttachments(section: String): Flow<List<PersonalAttachment>>
    @Query("SELECT * FROM personal_attachments WHERE id = :id") suspend fun attachment(id: String): PersonalAttachment?
    @Upsert suspend fun upsert(entry: PersonalEntry)
    @Upsert suspend fun upsertAttachment(attachment: PersonalAttachment)
    @Query("DELETE FROM personal_entries WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM personal_attachments WHERE id = :id") suspend fun deleteAttachment(id: String)
    @Query("DELETE FROM personal_entries") suspend fun clear()
}

/** Separate Room file: the finance change feed and main DB migrations never touch it. */
@Database(entities = [PersonalEntry::class, PersonalAttachment::class], version = 1, exportSchema = true)
abstract class PersonalDatabase : RoomDatabase() {
    abstract fun personalDao(): PersonalDao
    companion object {
        fun build(context: Context): PersonalDatabase = Room.databaseBuilder(context.applicationContext,
            PersonalDatabase::class.java, "personal-space.db").build()
    }
}
