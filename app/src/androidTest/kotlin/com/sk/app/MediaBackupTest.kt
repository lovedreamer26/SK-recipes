package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.backup.BackupManifest
import com.sk.app.data.backup.BackupPayload
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.MediaRepository
import com.sk.app.data.repo.MediaTitleInput
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Резервная копия с коллекцией произведений.
 *
 * Проверяется, что в копию попадают тайтлы и постеры, а копия, сделанная
 * до появления раздела «Досуг», восстанавливается без ошибок.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class MediaBackupTest {

    private lateinit var db: SkDatabase
    private lateinit var media: MediaRepository
    private lateinit var backup: BackupRepository
    private lateinit var context: android.content.Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        media = MediaRepository(db, PhotoStorage(context))
        backup = BackupRepository(context, db, PhotoStorage(context))
        tempDir = File(context.cacheDir, "media_backup_test").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun коллекцияПопадаетВКопию() = runBlocking {
        media.save(
            MediaTitleInput(
                title = "Интерстеллар",
                originalTitle = "Interstellar",
                type = MediaType.MOVIE,
                year = 2014,
                genres = listOf("фантастика"),
                status = MediaStatus.WATCHED,
                rating = 10,
                comment = "мой комментарий"
            )
        )
        media.save(MediaTitleInput(title = "Престиж", status = MediaStatus.PLANNED))

        val payload = backup.buildPayload()

        assertEquals(2, payload.mediaTitles.size)
        val first = payload.mediaTitles.first { it.title == "Интерстеллар" }
        assertEquals("Interstellar", first.originalTitle)
        assertEquals(2014, first.year)
        assertEquals(listOf("фантастика"), first.genres)
        assertEquals(10, first.rating)
        assertEquals("мой комментарий", first.comment)
        assertEquals("watched", first.status)
    }

    @Test
    fun постерПопадаетВАрхивИВосстанавливается() = runBlocking {
        val poster = File(PhotoStorage(context).photoDirectory(), "backup_test_poster.jpg")
        poster.writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        val id = media.save(MediaTitleInput(title = "С постером", posterPath = poster.absolutePath))

        val file = File(tempDir, "with_media.skbackup")
        val result = backup.exportTo(file)
        assertTrue(result is BackupResult.Success)

        // Постер лежит в архиве отдельным файлом.
        val entries = mutableSetOf<String>()
        java.util.zip.ZipInputStream(file.inputStream()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                entries += entry.name
                entry = zip.nextEntry
            }
        }
        assertTrue(entries.contains("photos/backup_test_poster.jpg"))

        // После восстановления постер на месте.
        media.delete(id)
        poster.delete()
        val restored = backup.importFrom(file)
        assertTrue(restored is BackupResult.Success)

        val titles = media.allTitles()
        assertEquals(1, titles.size)
        val restoredPoster = titles.first().posterPath
        assertNotNull(restoredPoster)
        assertTrue(File(restoredPoster!!).exists())
    }

    @Test
    fun стараяКопияБезКоллекцииВосстанавливается() = runBlocking {
        // Копия, сделанная до появления раздела «Досуг»: без поля mediaTitles.
        val file = File(tempDir, "old_backup.skbackup")
        val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
        val manifest = BackupManifest(format_version = 1, app_version = "1.3.1", schema_version = 1)
        val payload = BackupPayload()
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(BackupRepository.MANIFEST_NAME))
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupRepository.PAYLOAD_NAME))
            zip.write(json.encodeToString(BackupPayload.serializer(), payload).toByteArray())
            zip.closeEntry()
        }

        val result = backup.importFrom(file)

        assertTrue(result is BackupResult.Success)
        assertEquals(0, media.allTitles().size)
    }

    @Test
    fun восстановлениеЗаменяетКоллекцию() = runBlocking {
        media.save(MediaTitleInput(title = "Будет удалено"))
        val file = File(tempDir, "replace.skbackup")
        backup.exportTo(file)

        // Восстановление из копии, сделанной до добавления тайтла.
        val empty = File(tempDir, "empty.skbackup")
        val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
        ZipOutputStream(empty.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(BackupRepository.MANIFEST_NAME))
            zip.write(
                json.encodeToString(
                    BackupManifest.serializer(),
                    BackupManifest(format_version = 1, app_version = "1.3.1", schema_version = 1)
                ).toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(BackupRepository.PAYLOAD_NAME))
            zip.write(json.encodeToString(BackupPayload.serializer(), BackupPayload()).toByteArray())
            zip.closeEntry()
        }

        backup.importFrom(empty)

        assertEquals(0, media.allTitles().size)
    }
}
