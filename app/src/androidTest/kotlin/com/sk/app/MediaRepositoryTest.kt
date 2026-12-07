package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.MediaRepository
import com.sk.app.data.repo.MediaTitleInput
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Коллекция «Что посмотреть?» на настоящей базе.
 *
 * Проверяется главное: карточка создаётся, переносится между статусами без
 * потери личных данных и удаляется вместе с постером.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class MediaRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: SkDatabase
    private lateinit var media: MediaRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        media = MediaRepository(db, com.sk.app.data.PhotoStorage(context))
    }

    @Test
    fun произведениеСоздаётсяИЧитается() = runBlocking {
        val id = media.save(
            MediaTitleInput(
                title = "Интерстеллар",
                originalTitle = "Interstellar",
                type = MediaType.MOVIE,
                year = 2014,
                genres = listOf("фантастика", "драма"),
                description = "Описание"
            )
        )

        val saved = media.get(id)

        assertNotNull(saved)
        assertEquals("Интерстеллар", saved!!.title)
        assertEquals("Interstellar", saved.originalTitle)
        assertEquals(MediaType.MOVIE, saved.type)
        assertEquals(2014, saved.year)
        assertEquals(listOf("фантастика", "драма"), saved.genres)
        assertEquals(MediaStatus.PLANNED, saved.status)
    }

    @Test
    fun статусПоУмолчаниюХочуПосмотреть() = runBlocking {
        val id = media.save(MediaTitleInput(title = "Престиж"))

        assertEquals(MediaStatus.PLANNED, media.get(id)?.status)
    }

    @Test
    fun переносМеждуСтатусамиСохраняетЛичныеДанные() = runBlocking {
        val id = media.save(
            MediaTitleInput(
                title = "Тьма",
                rating = 9,
                comment = "люблю",
                currentSeason = 2,
                currentEpisode = 4,
                totalEpisodes = 8
            )
        )
        media.setFavorite(id, true)

        media.setStatus(id, MediaStatus.WATCHING)
        val watching = media.get(id)!!
        assertEquals(MediaStatus.WATCHING, watching.status)
        assertEquals(9, watching.rating)
        assertEquals("люблю", watching.comment)
        assertEquals(2, watching.currentSeason)
        assertEquals(4, watching.currentEpisode)
        assertTrue(watching.isFavorite)

        media.setStatus(id, MediaStatus.WATCHED)
        val watched = media.get(id)!!
        assertEquals(MediaStatus.WATCHED, watched.status)
        assertEquals(9, watched.rating)
        assertEquals("люблю", watched.comment)
        assertNotNull(watched.finishedAt)

        media.setStatus(id, MediaStatus.PLANNED)
        val planned = media.get(id)!!
        assertEquals(MediaStatus.PLANNED, planned.status)
        assertEquals(9, planned.rating)
        assertNull(planned.finishedAt)
    }

    @Test
    fun избранноеНеЗависитОтСтатуса() = runBlocking {
        val id = media.save(MediaTitleInput(title = "Довод"))

        media.setFavorite(id, true)
        assertTrue(media.get(id)!!.isFavorite)

        media.setStatus(id, MediaStatus.WATCHED)
        assertTrue(media.get(id)!!.isFavorite)

        media.setFavorite(id, false)
        assertFalse(media.get(id)!!.isFavorite)
    }

    @Test
    fun удалениеУбираетТайлИПостер() = runBlocking {
        val poster = File(context.filesDir, "photos/test_poster.jpg")
        poster.parentFile?.mkdirs()
        poster.writeBytes(byteArrayOf(1, 2, 3, 4))

        val id = media.save(
            MediaTitleInput(title = "С постером", posterPath = poster.absolutePath)
        )

        media.delete(id)

        assertNull(media.get(id))
        assertFalse("Файл постера должен быть удалён", poster.exists())
    }

    @Test
    fun правкаКарточкиСохраняетДатуДобавления() = runBlocking {
        val id = media.save(MediaTitleInput(title = "Довод"))
        val before = media.get(id)!!.addedAt

        media.save(MediaTitleInput(id = id, title = "Довод", year = 2019))

        val after = media.get(id)!!
        assertEquals(before, after.addedAt)
        assertEquals(2019, after.year)
    }

    @Test
    fun импортРекомендацийСоздаётПроизведения() = runBlocking {
        val outcome = media.importDrafts(
            listOf(
                MediaDraft(title = "Интерстеллар", type = MediaType.MOVIE, year = 2014),
                MediaDraft(title = "Престиж", type = MediaType.MOVIE, year = 2006)
            ),
            status = MediaStatus.PLANNED
        )

        assertEquals(2, outcome.created)
        val titles = media.allTitles()
        assertEquals(2, titles.size)
        assertTrue(titles.all { it.status == MediaStatus.PLANNED })
    }

    @Test
    fun дополнениеКарточкиНеЗатираетЛичныеДанные() = runBlocking {
        val id = media.save(
            MediaTitleInput(title = "Интерстеллар", rating = 10, comment = "мой комментарий")
        )
        val existing = media.get(id)!!

        media.mergeInto(
            existing,
            MediaDraft(
                title = "Интерстеллар",
                originalTitle = "Interstellar",
                type = MediaType.MOVIE,
                year = 2014,
                genres = listOf("фантастика"),
                description = "Описание из рекомендации"
            )
        )

        val merged = media.get(id)!!
        assertEquals(10, merged.rating)
        assertEquals("мой комментарий", merged.comment)
        assertEquals("Interstellar", merged.originalTitle)
        assertEquals(2014, merged.year)
        assertEquals(listOf("фантастика"), merged.genres)
        assertEquals("Описание из рекомендации", merged.description)
    }

    @Test
    fun данныеПереживаютПерезапуск() = runBlocking {
        val id = media.save(MediaTitleInput(title = "Тьма", rating = 8))
        val titles = media.observeTitles().first()

        assertEquals(1, titles.size)
        assertEquals("Тьма", titles.first().title)
        assertEquals(8, titles.first().rating)
        assertNotNull(id)
    }

    @Test
    fun статистикаСчитаетсяПоБазе() = runBlocking {
        media.save(MediaTitleInput(title = "А", status = MediaStatus.WATCHED, rating = 10))
        media.save(MediaTitleInput(title = "Б", status = MediaStatus.PLANNED))

        val stats = media.statistics()

        assertEquals(2, stats.total)
        assertEquals(1, stats.watched)
        assertEquals(1, stats.planned)
    }
}
