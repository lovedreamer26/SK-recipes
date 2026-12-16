package com.sk.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.CatalogRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 1 на версию 2: прежняя библиотека переезжает в каталоги,
 * избранное восстанавливается, данные не теряются.
 */
@RunWith(AndroidJUnit4::class)
class CatalogMigrationTest {

    private val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SkDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun tearDownFiles() {
        // Файлы базы остаются между прогонами — каждый тест начинается с чистого состояния.
        context.deleteDatabase(TEST_DB)
        context.deleteDatabase(TEST_DB_EMPTY)
    }

    private fun createVersion1() {
        val db = helper.createDatabase(TEST_DB, 1)
        db.execSQL(
            "INSERT INTO recipes (name, description, categoryId, photoPath, tags, difficulty, " +
                "prepTimeMinutes, cookTimeMinutes, baseServings, actualServings, actualTotalCost, " +
                "tips, notes, isFavorite, createdAt, updatedAt) VALUES " +
                "('Борщ', 'Классический', NULL, NULL, '[]', 'easy', 20, 90, 4, NULL, NULL, " +
                "'[]', '', 1, 1000, 1000)"
        )
        db.execSQL(
            "INSERT INTO recipes (name, description, categoryId, photoPath, tags, difficulty, " +
                "prepTimeMinutes, cookTimeMinutes, baseServings, actualServings, actualTotalCost, " +
                "tips, notes, isFavorite, createdAt, updatedAt) VALUES " +
                "('Салат', 'Лёгкий', NULL, NULL, '[]', 'easy', 10, 0, 2, NULL, NULL, " +
                "'[]', '', 0, 1000, 1000)"
        )
        db.close()
    }

    private fun openMigrated(): SkDatabase {
        val db = Room.databaseBuilder(context, SkDatabase::class.java, TEST_DB)
            // Схема сейчас версии 4, поэтому нужна вся цепочка переходов.
            .addMigrations(SkDatabase.MIGRATION_1_2, SkDatabase.MIGRATION_2_3, SkDatabase.MIGRATION_3_4, SkDatabase.MIGRATION_4_5, SkDatabase.MIGRATION_5_6, SkDatabase.MIGRATION_6_7, SkDatabase.MIGRATION_7_8, SkDatabase.MIGRATION_8_9, SkDatabase.MIGRATION_9_10, SkDatabase.MIGRATION_10_11,
 SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15)
            .build()
        // Открытие базы выполняет переход.
        db.openHelper.writableDatabase
        return db
    }

    @Test
    fun переходСохраняетРецептыИРаскладываетПоКаталогам() {
        createVersion1()

        val db = openMigrated()

        // Рецепты на месте.
        assertEquals(2, kotlinx.coroutines.runBlocking { db.recipeDao().getAllRecipes().size })

        // Системные каталоги созданы переходом.
        val catalogDao = db.catalogDao()
        assertNotNull(catalogById(catalogDao, "favorites"))
        assertNotNull(catalogById(catalogDao, "my-dishes"))

        // Оба рецепта — в «Моих блюдах», избранный — ещё и в «Избранном».
        assertEquals(2, idsOf(catalogDao, "my-dishes").size)
        assertEquals(1, idsOf(catalogDao, "favorites").size)

        // Повторный запуск наполнения ничего не ломает.
        val repository = CatalogRepository(db)
        val result = kotlinx.coroutines.runBlocking { repository.bootstrapCatalogs() }
        assertEquals(0, result.recipesAttached)
        assertEquals(2, idsOf(catalogDao, "my-dishes").size)
        assertEquals(1, idsOf(catalogDao, "favorites").size)

        db.close()
    }

    @Test
    fun пустаяБиблиотекаПолучаетСистемныеКаталоги() {
        val db = helper.createDatabase(TEST_DB_EMPTY, 1)
        db.close()

        val opened = Room.databaseBuilder(context, SkDatabase::class.java, TEST_DB_EMPTY)
            .addMigrations(SkDatabase.MIGRATION_1_2, SkDatabase.MIGRATION_2_3, SkDatabase.MIGRATION_3_4, SkDatabase.MIGRATION_4_5, SkDatabase.MIGRATION_5_6, SkDatabase.MIGRATION_6_7, SkDatabase.MIGRATION_7_8, SkDatabase.MIGRATION_8_9, SkDatabase.MIGRATION_9_10, SkDatabase.MIGRATION_10_11,
 SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15)
            .build()
        opened.openHelper.writableDatabase

        val repository = CatalogRepository(opened)
        val result = kotlinx.coroutines.runBlocking { repository.bootstrapCatalogs() }
        // Системные каталоги завела сама миграция — повторное наполнение ничего не меняет.
        assertEquals(0, result.recipesAttached)
        assertNotNull(catalogById(opened.catalogDao(), "favorites"))
        assertNotNull(catalogById(opened.catalogDao(), "my-dishes"))

        opened.close()
    }

    private fun idsOf(dao: com.sk.app.data.db.dao.CatalogDao, catalogId: String): List<Long> =
        kotlinx.coroutines.runBlocking { dao.recipeIdsOf(catalogId) }

    private fun catalogById(dao: com.sk.app.data.db.dao.CatalogDao, id: String) =
        kotlinx.coroutines.runBlocking { dao.catalogById(id) }

    companion object {
        const val TEST_DB = "migration-test"
        const val TEST_DB_EMPTY = "migration-test-empty"
    }
}
