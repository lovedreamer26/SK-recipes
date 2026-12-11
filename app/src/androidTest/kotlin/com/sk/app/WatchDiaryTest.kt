package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.MediaRepository
import com.sk.app.data.repo.MediaTitleInput
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WatchDiaryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun migrationKeepsDatedAndUndatedWatches() {
        val testName = "watch-diary-migration"
        context.deleteDatabase(testName)
        val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),
            SkDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory())
        try {
            helper.createDatabase(testName, 12).use { db ->
                val sql = """INSERT INTO media_titles
                    (id,title,type,genres,description,reason,status,comment,isFavorite,addedAt,updatedAt,finishedAt,rating,runtime)
                    VALUES (?, ?, 'movie','[]','','','watched','Старый отзыв',0,1,1,?,8,120)"""
                db.execSQL(sql, arrayOf(1, "С датой", 123456L))
                db.execSQL(sql, arrayOf(2, "Без даты", null))
            }
            helper.runMigrationsAndValidate(testName, 13, true, SkDatabase.MIGRATION_12_13).use { db ->
                db.query("SELECT watchedAt,rating,durationMinutes,review FROM watch_history ORDER BY mediaId").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(123456L, it.getLong(0))
                    assertEquals(8, it.getInt(1))
                    assertEquals(120, it.getInt(2))
                    assertEquals("Старый отзыв", it.getString(3))
                    assertTrue(it.moveToNext())
                    assertTrue(it.isNull(0))
                    assertFalse(it.moveToNext())
                }
            }
        } finally { context.deleteDatabase(testName) }
    }

    @Test fun idempotentCompletionRewatchAndBackup() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java).build()
        val file = File.createTempFile("watch-diary", ".skbackup", context.cacheDir)
        try {
            val photos = PhotoStorage(context)
            val media = MediaRepository(db, photos)
            val backup = BackupRepository(context, db, photos)
            val id = media.save(MediaTitleInput(title = "Интерстеллар", type = MediaType.MOVIE,
                rating = 9, runtime = 169, comment = "Старый комментарий"))
            media.updateDiary(id) { it.copy(priority = 1, note = "Посоветовали", links = listOf("https://www.imdb.com/title/tt0816692/")) }
            (1..5).map { async { media.setStatus(id, MediaStatus.WATCHED, 123456L) } }.awaitAll()
            val first = media.diary.forMedia(id).single()
            assertFalse(first.isRewatch)
            assertEquals(123456L, first.watchedAt)
            media.addRewatch(id, 234567L)
            val second = media.diary.forMedia(id).first()
            assertTrue(second.isRewatch)
            media.saveWatchImpressions(second.copy(rating = 10, impressions = listOf("Атмосферный"), review = "Повтор",
                rewatchPreference = "Да"))
            assertTrue(backup.exportTo(file) is BackupResult.Success)
            media.delete(id)
            assertTrue(backup.importFrom(file) is BackupResult.Success)
            val restored = media.allTitles().single()
            val history = media.diary.forMedia(restored.id)
            assertEquals(2, history.size)
            assertEquals(169, history.last().durationMinutes)
            assertEquals(listOf("Атмосферный"), history.first().impressions)
            assertEquals(10, history.first().rating)
            assertEquals("Старый комментарий", restored.comment)
            assertEquals(1, media.diary.profile(restored.id)?.priority)
            assertEquals("Посоветовали", media.diary.profile(restored.id)?.note)
            assertEquals(1, media.diary.profile(restored.id)?.links?.size)
        } finally {
            file.delete()
            db.close()
        }
    }
}
