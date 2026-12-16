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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 4 на версию 5: появляется коллекция произведений.
 *
 * Переход неразрушающий: данные кухни остаются на месте, новая таблица
 * просто добавляется.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class MediaMigrationTest {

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

    private fun createVersion4() {
        val db = helper.createDatabase(TEST_DB, 4)
        db.execSQL(
            "INSERT INTO recipes (id, name, description, categoryId, photoPath, tags, difficulty, " +
                "prepTimeMinutes, cookTimeMinutes, baseServings, actualServings, actualTotalCost, tips, notes, " +
                "isFavorite, createdAt, updatedAt) VALUES " +
                "(1, 'Салат', '', NULL, NULL, '[]', 'Легко', 10, 5, 4, NULL, NULL, '', '', 0, 1000, 1000)"
        )
        db.execSQL(
            "INSERT INTO products (id, name, categoryId, manufacturer, store, packQuantity, packUnit, " +
                "packPrice, currency, priceUpdatedAt, notes) VALUES " +
                "(1, 'Молоко', NULL, NULL, NULL, '900', 'ml', '170.00', 'RUB', 1000, '')"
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
                SkDatabase.MIGRATION_5_6
            , SkDatabase.MIGRATION_6_7, SkDatabase.MIGRATION_7_8, SkDatabase.MIGRATION_8_9, SkDatabase.MIGRATION_9_10, SkDatabase.MIGRATION_10_11,
 SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15)
            .build()
        db.openHelper.writableDatabase
        return db
    }

    @Test
    fun таблицаПроизведенийПоявляется() {
        createVersion4()

        val db = openMigrated()

        val count = runBlocking { db.mediaDao().count() }
        assertEquals(0, count)

        db.close()
    }

    @Test
    fun данныеКухниОстаютсяНаМесте() {
        createVersion4()

        val db = openMigrated()

        val recipes = runBlocking { db.recipeDao().getAllRecipes() }
        val products = runBlocking { db.productDao().getAll() }
        assertEquals(1, recipes.size)
        assertEquals("Салат", recipes.first().recipe.name)
        assertEquals(1, products.size)
        assertEquals("Молоко", products.first().product.name)

        db.close()
    }

    @Test
    fun произведениеСохраняетсяПослеПерехода() {
        createVersion4()
        val db = openMigrated()

        runBlocking {
            db.mediaDao().insert(
                com.sk.app.data.db.entity.MediaTitleEntity(
                    title = "Интерстеллар",
                    type = "movie",
                    year = 2014,
                    genres = listOf("фантастика"),
                    status = "watched",
                    rating = 10
                )
            )
        }
        db.close()

        // Пересоздаём базу: данные лежат на диске и переживают перезапуск.
        val reopened = openMigrated()
        val titles = runBlocking { reopened.mediaDao().getAll() }
        assertEquals(1, titles.size)
        assertEquals("Интерстеллар", titles.first().title)
        assertEquals(listOf("фантастика"), titles.first().genres)
        assertEquals(10, titles.first().rating)
        assertNotNull(titles.first().id)
        reopened.close()
    }

    companion object {
        const val TEST_DB = "media-migration-test"
    }
}
