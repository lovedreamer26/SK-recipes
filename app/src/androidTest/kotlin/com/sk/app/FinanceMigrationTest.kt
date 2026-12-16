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
 * Переход с версии 9 на версию 10: появляется раздел «Финансы».
 *
 * Переход неразрушающий: данные кухни, чеков, досуга и покупок остаются на
 * месте, финансовые таблицы просто добавляются.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class FinanceMigrationTest {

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

    private fun createVersion9() {
        val db = helper.createDatabase(TEST_DB, 9)
        db.execSQL(
            "INSERT INTO recipes (id, name, description, categoryId, photoPath, tags, difficulty, " +
                "prepTimeMinutes, cookTimeMinutes, baseServings, actualServings, actualTotalCost, tips, notes, " +
                "isFavorite, createdAt, updatedAt) VALUES " +
                "(1, 'Салат', '', NULL, NULL, '[]', 'Легко', 10, 5, 4, NULL, NULL, '', '', 0, 1000, 1000)"
        )
        db.execSQL(
            "INSERT INTO shopping_lists (id, name, createdAt, updatedAt, isArchived, isCompleted) VALUES " +
                "(1, 'Продукты', 1000, 1000, 0, 0)"
        )
        db.execSQL(
            "INSERT INTO shopping_list_items (id, listId, productId, name, quantityNeeded, unit, packQuantity, " +
                "packUnit, packPrice, atHomeQuantity, isBought, actualPrice, note, sortOrder, categoryId) VALUES " +
                "(1, 1, NULL, 'Картофель', '2', 'кг', NULL, NULL, NULL, '0', 1, '120.00', '', 0, NULL)"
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
                SkDatabase.MIGRATION_7_8,
                SkDatabase.MIGRATION_8_9,
                SkDatabase.MIGRATION_9_10,
                SkDatabase.MIGRATION_10_11,

                SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15
            )
            .build()
        db.openHelper.writableDatabase
        return db
    }

    @Test
    fun migrateKeepsExistingData() = runBlocking {
        createVersion9()
        val db = openMigrated()

        val recipes = db.recipeDao().getAllRecipes()
        assertEquals(1, recipes.size)
        assertEquals("Салат", recipes.first().recipe.name)

        val items = db.shoppingDao().itemsOf(1L)
        assertEquals(1, items.size)
        assertEquals("Картофель", items.first().name)

        db.close()
    }

    @Test
    fun migrateAddsFinanceTables() {
        createVersion9()
        val db = openMigrated()

        val tables = mutableSetOf<String>()
        db.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'table'"
        ).use { cursor ->
            while (cursor.moveToNext()) tables += cursor.getString(0)
        }
        assertNotNull(tables)
        assertEquals(true, tables.contains("finance_transactions"))
        assertEquals(true, tables.contains("finance_wallet"))
        assertEquals(true, tables.contains("finance_expense_categories"))
        assertEquals(true, tables.contains("finance_income_sources"))
        assertEquals(true, tables.contains("finance_recurring_payments"))
        assertEquals(true, tables.contains("finance_payment_instances"))
        assertEquals(true, tables.contains("finance_budget_plans"))
        assertEquals(true, tables.contains("finance_budget_items"))
        assertEquals(true, tables.contains("finance_settings"))

        db.close()
    }

    @Test
    fun migrateAddsShoppingFinanceLink() = runBlocking {
        createVersion9()
        val db = openMigrated()

        val item = db.shoppingDao().itemById(1L)
        assertNotNull(item)
        assertEquals(null, item!!.financeTransactionId)

        db.close()
    }

    @Test
    fun financeSectionWorksAfterMigration() = runBlocking {
        createVersion9()
        val db = openMigrated()

        val repository = com.sk.app.data.repo.FinanceRepository(db)
        repository.seedCategoriesIfEmpty()
        val categories = repository.categories()
        assertEquals(12, categories.size)
        assertEquals(true, categories.any { it.name == "Продукты" })

        val incomeId = repository.addIncome(
            amountMinor = 100000L,
            date = java.time.LocalDate.now()
        )
        assertEquals(100000L, repository.balanceMinor())
        assertNotNull(incomeId)

        db.close()
    }

    private companion object {
        const val TEST_DB = "sk-finance-migration-test.db"
    }
}
