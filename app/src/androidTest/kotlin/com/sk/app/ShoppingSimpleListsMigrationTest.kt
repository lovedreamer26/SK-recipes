package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.ShoppingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 11 на версию 12: простые списки покупок.
 *
 * Переход неразрушающий: прежние списки, позиции и единицы измерения остаются
 * как есть, а у пользователя появляются номер автоназванного списка и запас
 * продукта.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class ShoppingSimpleListsMigrationTest {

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

    private fun createVersion11() {
        val db = helper.createDatabase(TEST_DB, 11)
        db.execSQL(
            "INSERT INTO shopping_lists (id, name, createdAt, updatedAt, isArchived, isCompleted) " +
                "VALUES (1, 'Список покупок', 1000, 1000, 0, 0)"
        )
        db.execSQL(
            "INSERT INTO shopping_list_items (id, listId, productId, name, quantityNeeded, unit, " +
                "packQuantity, packUnit, packPrice, atHomeQuantity, isBought, actualPrice, note, " +
                "sortOrder, categoryId, financeTransactionId) VALUES " +
                "(1, 1, NULL, 'Молоко', '2', 'pcs', NULL, NULL, NULL, '0', 0, NULL, '', 0, NULL, NULL)"
        )
        db.execSQL(
            "INSERT INTO products (id, name, categoryId, manufacturer, store, packQuantity, packUnit, " +
                "packPrice, currency, priceUpdatedAt, notes) VALUES " +
                "(1, 'Молоко', NULL, NULL, NULL, '1', 'pcs', NULL, 'RUB', NULL, '')"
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

    private fun columnsOf(db: SkDatabase, table: String): List<String> {
        val names = mutableListOf<String>()
        db.openHelper.readableDatabase.query("PRAGMA table_info(`$table`)").use { cursor ->
            while (cursor.moveToNext()) names += cursor.getString(1)
        }
        return names
    }

    @Test
    fun migrateAddsSequenceTableAndColumns() {
        createVersion11()
        val db = openMigrated()

        val tables = mutableSetOf<String>()
        db.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'table'"
        ).use { cursor ->
            while (cursor.moveToNext()) tables += cursor.getString(0)
        }
        assertTrue(tables.contains("shopping_list_sequence"))

        assertTrue(columnsOf(db, "shopping_lists").contains("autoNumber"))
        assertTrue(columnsOf(db, "shopping_list_items").contains("movedToStock"))
        assertTrue(columnsOf(db, "products").contains("stockQuantity"))
        assertTrue(columnsOf(db, "products").contains("stockUnit"))

        db.close()
    }

    @Test
    fun migrateKeepsExistingListsAndItems() = runBlocking {
        createVersion11()
        val db = openMigrated()
        val shopping = ShoppingRepository(db)

        val lists = shopping.observeLists().first()
        assertEquals(1, lists.size)
        assertEquals("Список покупок", lists.first().name)
        assertNull(lists.first().autoNumber)

        val items = shopping.itemsOf(lists.first().id)
        assertEquals(1, items.size)
        assertEquals("Молоко", items.first().name)
        assertEquals("2", items.first().quantityNeeded.toPlainString())
        assertEquals("pcs", items.first().unit)
        assertEquals(false, items.first().movedToStock)

        db.close()
    }

    @Test
    fun oldUnitsAreNotReplacedWithPieces() = runBlocking {
        createVersion11()
        val db = openMigrated()
        val shopping = ShoppingRepository(db)

        val listId = shopping.createList("")
        shopping.addManualItem(listId, "Сыр", java.math.BigDecimal("300"), "g")

        val item = shopping.itemsOf(listId).first()
        assertEquals("g", item.unit)
        assertEquals("300", item.quantityNeeded.toPlainString())

        db.close()
    }

    @Test
    fun listsWorkAfterMigration() = runBlocking {
        createVersion11()
        val db = openMigrated()
        val shopping = ShoppingRepository(db)

        // Прежний список назван пользователем, номер он не занимает: первый
        // автоназванный список получает единицу.
        val id = shopping.createList("")
        val list = shopping.observeLists().first().first { it.id == id }
        assertEquals("1", list.name)
        assertEquals(1, list.autoNumber)

        db.close()
    }

    private companion object {
        const val TEST_DB = "sk-shopping-simple-lists-migration-test.db"
    }
}
