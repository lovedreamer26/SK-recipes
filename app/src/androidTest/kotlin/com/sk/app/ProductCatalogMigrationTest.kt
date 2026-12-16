package com.sk.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 3 на версию 4: каталог продуктов становится пустым.
 *
 * Категории продуктов больше не заданы заранее — они появляются из чеков и
 * создаются пользователем. Продукты, родившиеся из ингредиентов рецептов
 * (без цены, категории и магазина), удаляются: каталог наполняется чеками
 * и вручную. Ингредиенты рецептов при этом остаются.
 */
@RunWith(AndroidJUnit4::class)
class ProductCatalogMigrationTest {

    private val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SkDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun tearDownFiles() {
        context.deleteDatabase(TEST_DB)
    }

    private fun createVersion3() {
        val db = helper.createDatabase(TEST_DB, 3)
        // Предустановленная категория и пользовательская.
        db.execSQL("INSERT INTO product_categories (id, name, isCustom) VALUES (1, 'Овощи', 0)")
        db.execSQL("INSERT INTO product_categories (id, name, isCustom) VALUES (2, 'Моё', 1)")
        // Продукт из ингредиента рецепта: без цены, категории и магазина.
        db.execSQL(
            "INSERT INTO products (id, name, categoryId, manufacturer, store, packQuantity, packUnit, " +
                "packPrice, currency, priceUpdatedAt, notes) VALUES " +
                "(1, 'Яблоко', NULL, NULL, NULL, '1', 'g', NULL, 'RUB', NULL, '')"
        )
        // Продукт с ценой — остаётся.
        db.execSQL(
            "INSERT INTO products (id, name, categoryId, manufacturer, store, packQuantity, packUnit, " +
                "packPrice, currency, priceUpdatedAt, notes) VALUES " +
                "(2, 'Молоко', NULL, NULL, NULL, '900', 'ml', '170.00', 'RUB', 1000, '')"
        )
        db.execSQL(
            "INSERT INTO recipes (id, name, description, categoryId, photoPath, tags, difficulty, " +
                "prepTimeMinutes, cookTimeMinutes, baseServings, actualServings, actualTotalCost, tips, notes, " +
                "isFavorite, createdAt, updatedAt) VALUES " +
                "(1, 'Салат', '', NULL, NULL, '[]', 'Легко', 10, 5, 4, NULL, NULL, '', '', 0, 1000, 1000)"
        )
        db.execSQL(
            "INSERT INTO recipe_ingredients (id, recipeId, name, quantity, unit, note, isOptional, " +
                "isToTaste, productId, manualCost, customFactor, sortOrder) VALUES " +
                "(1, 1, 'Яблоко', '100', 'g', '', 0, 0, 1, NULL, NULL, 0)"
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
    fun предустановленныеКатегорииУдаляются() {
        createVersion3()

        val db = openMigrated()
        val categories = runBlocking { db.productDao().productCategories() }

        assertEquals(1, categories.size)
        assertEquals("Моё", categories.first().name)

        db.close()
    }

    @Test
    fun продуктыИзИнгредиентовУдаляютсяАОстальныеОстаются() {
        createVersion3()

        val db = openMigrated()
        val products = runBlocking { db.productDao().getAll() }

        assertEquals(1, products.size)
        assertEquals("Молоко", products.first().product.name)

        db.close()
    }

    @Test
    fun ингредиентыРецептовОстаютсяБезПродукта() {
        createVersion3()

        val db = openMigrated()
        val ingredient = runBlocking {
            db.recipeDao().ingredientsOf(1).first()
        }

        assertEquals("Яблоко", ingredient.name)
        assertNull("Связь с удалённым продуктом должна обнулиться", ingredient.productId)

        db.close()
    }

    companion object {
        const val TEST_DB = "product-catalog-migration-test"
    }
}
