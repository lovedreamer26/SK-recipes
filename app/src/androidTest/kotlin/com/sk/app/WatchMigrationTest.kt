package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 7 на версию 8: связь с TMDB и новые таблицы.
 *
 * Переход неразрушающий: прежние карточки произведений остаются на месте
 * и читаются как раньше, новые поля пустые, а новые таблицы появляются
 * пустыми и готовыми к работе.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class WatchMigrationTest {

    private val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SkDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun tearDownFiles() {
        context.deleteDatabase(TEST_DB)
    }

    private fun createVersion7() {
        val db = helper.createDatabase(TEST_DB, 7)
        db.execSQL(
            "INSERT INTO media_titles (title, originalTitle, type, year, genres, description, reason, " +
                "status, rating, comment, currentSeason, currentEpisode, totalEpisodes, posterPath, " +
                "isFavorite, addedAt, startedAt, finishedAt, updatedAt) VALUES " +
                "('Интерстеллар', 'Interstellar', 'movie', 2014, '[\"фантастика\"]', 'Описание', '', " +
                "'watched', 10, 'Отличный фильм', NULL, NULL, NULL, NULL, 1, 1000, 900, 1100, 1200)"
        )
        db.close()
    }

    private fun openMigrated(): SkDatabase {
        val db = Room.databaseBuilder(context, SkDatabase::class.java, TEST_DB)
            .addMigrations(
                SkDatabase.MIGRATION_1_2,
                SkDatabase.MIGRATION_2_3,
                SkDatabase.MIGRATION_3_4,
                SkDatabase.MIGRATION_4_5,
                SkDatabase.MIGRATION_5_6,
                SkDatabase.MIGRATION_6_7,
                SkDatabase.MIGRATION_7_8
            , SkDatabase.MIGRATION_8_9, SkDatabase.MIGRATION_9_10, SkDatabase.MIGRATION_10_11,
 SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15)
            .build()
        db.openHelper.writableDatabase
        return db
    }

    @Test
    fun прежниеКарточкиОстаютсяНаМесте() {
        createVersion7()

        val db = openMigrated()

        val titles = runBlocking { db.mediaDao().getAll() }
        assertEquals(1, titles.size)
        val title = titles.first()
        assertEquals("Интерстеллар", title.title)
        assertEquals(2014, title.year)
        assertEquals(10, title.rating)
        assertEquals("Отличный фильм", title.comment)
        assertEquals("watched", title.status)
        assertEquals(listOf("фантастика"), title.genres)

        db.close()
    }

    @Test
    fun новыеПоляПоявляютсяПустыми() {
        createVersion7()

        val db = openMigrated()

        val title = runBlocking { db.mediaDao().getAll() }.first()
        assertNull(title.tmdbId)
        assertNull(title.tmdbType)
        assertNull(title.backdropPath)
        assertNull(title.tmdbPosterPath)
        assertNull(title.collectionId)
        assertNull(title.lastSyncedAt)
        assertNull(title.matchCandidates)

        db.close()
    }

    @Test
    fun новыеТаблицыПоявляютсяИРаботают() {        createVersion7()

        val db = openMigrated()

        runBlocking {
            val listId = "list-test"
            db.mediaListDao().upsert(
                com.sk.app.data.db.entity.MediaListEntity(
                    id = listId,
                    name = "Вечерние",
                    description = "Подборка",
                    createdAt = 1,
                    updatedAt = 1
                )
            )
            val titleId = db.mediaDao().insert(
                com.sk.app.data.db.entity.MediaTitleEntity(title = "Довод")
            )
            db.mediaListDao().upsertItem(
                com.sk.app.data.db.entity.MediaListItemEntity(
                    listId = listId,
                    titleId = titleId,
                    sortOrder = 0,
                    addedAt = 1
                )
            )
            db.mediaEpisodeDao().insert(
                com.sk.app.data.db.entity.MediaEpisodeEntity(
                    titleId = titleId,
                    seasonNumber = 1,
                    episodeNumber = 1,
                    watchedAt = 2
                )
            )
            db.mediaFranchiseDao().upsert(
                com.sk.app.data.db.entity.MediaFranchiseEntity(
                    id = 2344,
                    name = "Коллекция",
                    addedAt = 1,
                    updatedAt = 1
                )
            )
            db.mediaFranchiseDao().upsertItem(
                com.sk.app.data.db.entity.MediaFranchiseItemEntity(
                    franchiseId = 2344,
                    titleId = titleId,
                    sortOrder = 0
                )
            )
            db.tmdbCacheDao().put(
                com.sk.app.data.db.entity.TmdbCacheEntity(
                    cacheKey = "trending",
                    kind = "trending",
                    payload = "[]",
                    fetchedAt = 3
                )
            )
        }

        runBlocking {
            assertEquals(1, db.mediaListDao().count())
            assertEquals(1, db.mediaListDao().itemIds("list-test").size)
            assertEquals(1, db.mediaEpisodeDao().countForTitle(2))
            assertEquals(1, db.mediaFranchiseDao().count())
            assertNotNull(db.tmdbCacheDao().get("trending"))
        }

        db.close()
    }

    companion object {
        const val TEST_DB = "watch-migration-test"
    }
}
