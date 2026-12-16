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
 * Переход с версии 5 на версию 6: появляется раздел «Покупки».
 *
 * Переход неразрушающий: данные кухни и досуга остаются на месте, новые
 * таблицы просто добавляются.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class PurchaseMigrationTest {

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

    private fun createVersion5() {
        val db = helper.createDatabase(TEST_DB, 5)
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
    fun таблицыРазделаПоявляются() {
        createVersion5()

        val db = openMigrated()

        val catalogs = runBlocking { db.purchaseDao().catalogs() }
        val items = runBlocking { db.purchaseDao().items() }
        val goals = runBlocking { db.purchaseDao().goals() }
        val comparisons = runBlocking { db.purchaseDao().comparisons() }
        val history = runBlocking { db.purchaseDao().history() }
        val prices = runBlocking { db.purchaseDao().allPriceRecords() }

        assertEquals(0, catalogs.size)
        assertEquals(0, items.size)
        assertEquals(0, goals.size)
        assertEquals(0, comparisons.size)
        assertEquals(0, history.size)
        assertEquals(0, prices.size)

        db.close()
    }

    @Test
    fun данныеКухниОстаютсяНаМесте() {
        createVersion5()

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
    fun товарСохраняетсяПослеПерехода() {
        createVersion5()
        val db = openMigrated()

        runBlocking {
            db.purchaseDao().insertItem(
                com.sk.app.data.db.entity.PurchaseItemEntity(
                    title = "Кофемолка",
                    shopName = "Ozon",
                    priceAmount = java.math.BigDecimal("4590"),
                    priceCurrency = "RUB",
                    addedAt = 1000
                )
            )
        }
        db.close()

        // Пересоздаём базу: данные лежат на диске и переживают перезапуск.
        val reopened = openMigrated()
        val items = runBlocking { reopened.purchaseDao().items() }
        assertEquals(1, items.size)
        assertEquals("Кофемолка", items.first().title)
        assertEquals("4590", items.first().priceAmount?.toPlainString())
        assertNotNull(items.first().id)
        reopened.close()
    }

    companion object {
        const val TEST_DB = "purchase-migration-test"
    }
}
