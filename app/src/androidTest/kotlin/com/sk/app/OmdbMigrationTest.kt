package com.sk.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.OmdbCacheEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Проверка Room 8 → 9 с личными данными и повторным открытием БД. */
@RunWith(AndroidJUnit4::class)
class OmdbMigrationTest {
    @Test fun preservesLibraryAndValidatesSchema() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "omdb-migration-test"
        context.deleteDatabase(name)
        val helper = MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), SkDatabase::class.java,
            emptyList(), FrameworkSQLiteOpenHelperFactory()
        )
        helper.createDatabase(name, 8).use { db ->
            db.execSQL("INSERT INTO media_titles (id,title,originalTitle,type,year,genres,description,reason,status,rating,comment,isFavorite,addedAt,updatedAt,tmdbId,posterPath) VALUES (1,'Матрица','The Matrix','movie',1999,'[\"фантастика\"]','Описание','Совет','watched',10,'Личный комментарий',1,100,200,603,'/local/poster.jpg')")
        }
        helper.runMigrationsAndValidate(name, 9, true, SkDatabase.MIGRATION_8_9).close()
        fun open() = Room.databaseBuilder(context, SkDatabase::class.java, name)
            .addMigrations(SkDatabase.MIGRATION_9_10, SkDatabase.MIGRATION_10_11,
 SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15)
            .build()
        try {
            var db = open()
            try {
                val old = db.mediaDao().getAll().single()
                assertEquals("Матрица", old.title)
                assertEquals(10, old.rating)
                assertEquals("Личный комментарий", old.comment)
                assertEquals("watched", old.status)
                assertEquals("/local/poster.jpg", old.posterPath)
                assertEquals(603, old.tmdbId)
                assertNull(old.imdbId)
                db.mediaDao().update(old.copy(imdbId = "tt0133093", imdbRating = 8.7))
                db.omdbCacheDao().put(OmdbCacheEntity("detail|tt0133093", "detail", "{}", 123L))
            } finally { db.close() }
            db = open()
            try {
                assertEquals("tt0133093", db.mediaDao().getAll().single().imdbId)
                assertEquals(8.7, db.mediaDao().getAll().single().imdbRating!!, 0.001)
                assertNotNull(db.omdbCacheDao().get("detail|tt0133093"))
            } finally { db.close() }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
