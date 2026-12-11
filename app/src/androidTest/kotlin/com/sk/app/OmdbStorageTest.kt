package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.OmdbCacheEntity
import com.sk.app.data.omdb.OmdbClient
import com.sk.app.data.omdb.OmdbResult
import com.sk.app.data.omdb.OmdbSettingsStore
import com.sk.app.data.repo.*
import com.sk.app.domain.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OmdbStorageTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val work = OmdbWork(imdbId = "tt0133093", title = "The Matrix", type = OmdbType.MOVIE, imdbRating = 8.7)

    @Test fun posterAddedFromMainThreadIsSavedAndBackedUp() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java).build()
        val bitmap = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        val bytes = java.io.ByteArrayOutputStream().also {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        bitmap.recycle()
        val storage = PhotoStorage(context)
        val archive = File(context.cacheDir, "omdb-poster-thread.skbackup")
        var poster: File? = null
        try {
            val media = MediaRepository(db, storage) {
                assertNotEquals(android.os.Looper.getMainLooper().thread, Thread.currentThread())
                bytes
            }
            val id = withContext(Dispatchers.Main) {
                media.createFromOmdb(work.copy(posterUrl = "https://example.test/poster.png"))
            }
            poster = File(media.get(id)!!.posterPath!!)
            assertTrue(poster.isFile)
            assertNotNull(android.graphics.BitmapFactory.decodeFile(poster.absolutePath))
            val backup = BackupRepository(context, db, storage)
            assertTrue(backup.exportTo(archive) is BackupResult.Success)
            media.delete(id)
            poster.delete()
            assertTrue(backup.importFrom(archive) is BackupResult.Success)
            assertTrue(File(media.allTitles().single().posterPath!!).exists())
        } finally {
            poster?.delete()
            archive.delete()
            db.close()
        }
    }

    @Test fun duplicateAddsAndPersonalChangesPreserveMetadata() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java).build()
        try {
            val media = MediaRepository(db, PhotoStorage(context))
            coroutineScope { (1..5).map { async { media.createFromOmdb(work) } }.awaitAll() }
            assertEquals(1, media.allTitles().size)
            val old = db.mediaDao().getAll().single()
            db.mediaDao().update(old.copy(tmdbId = 603, runtime = 136, omdbSyncedAt = 123L, comment = "старый отзыв"))
            media.updatePersonal(old.id, 9, "новый отзыв")
            val saved = db.mediaDao().getAll().single()
            assertEquals(603, saved.tmdbId)
            assertEquals(136, saved.runtime)
            assertEquals(123L, saved.omdbSyncedAt)
            assertEquals("tt0133093", saved.imdbId)
            assertEquals("новый отзыв", saved.comment)
            media.setStatus(old.id, MediaStatus.WATCHED)
            assertEquals(MediaStatus.WATCHED, media.get(old.id)!!.status)
            val backup = BackupRepository(context, db, PhotoStorage(context))
            val archive = File(context.cacheDir, "omdb-roundtrip.skbackup")
            try {
                assertTrue(backup.exportTo(archive) is BackupResult.Success)
                media.delete(old.id)
                assertTrue(backup.importFrom(archive) is BackupResult.Success)
                val restored = media.allTitles().single()
                assertEquals("tt0133093", restored.imdbId)
                assertEquals(8.7, restored.imdbRating!!, 0.001)
                assertEquals(9, restored.rating)
                assertEquals("новый отзыв", restored.comment)
                assertEquals(MediaStatus.WATCHED, restored.status)
            } finally { archive.delete() }
        } finally { db.close() }
    }

    @Test fun cachedCardsWorkOfflineAndMalformedPayloadsFail() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java).build()
        val settings = OmdbSettingsStore(context)
        val oldKey = settings.settings.first().apiKey
        try {
            settings.setApiKey("local-cache-test")
            val client = OmdbClient({ "local-cache-test" }, 0, "http://127.0.0.1:1/")
            val repo = OmdbRepository(db, client, settings)
            val payload = """{"Response":"True","Title":"The Matrix","imdbID":"tt0133093","imdbRating":"8.7"}"""
            val cache = db.omdbCacheDao()
            cache.put(OmdbCacheEntity("detail|tt0133093", "detail", payload, System.currentTimeMillis()))
            assertEquals("The Matrix", (repo.details("tt0133093") as OmdbResult.Ok).value.title)
            cache.put(OmdbCacheEntity("detail|tt0133093", "detail", payload, 0))
            assertEquals("The Matrix", (repo.details("tt0133093") as OmdbResult.Ok).value.title)
            cache.put(OmdbCacheEntity("detail|tt0133093", "detail", "{}", System.currentTimeMillis()))
            assertTrue(repo.details("tt0133093") is OmdbResult.Err)
            repo.clearCache()
            assertNull(cache.get("detail|tt0133093"))
        } finally {
            settings.setApiKey(oldKey)
            db.close()
        }
    }
}
