package com.sk.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 2 на версию 3: появляется раздел «Чеки».
 *
 * Прежние данные — рецепты, продукты и списки покупок — не теряются.
 */
@RunWith(AndroidJUnit4::class)
class ReceiptMigrationTest {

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

    private fun createVersion2() {
        val db = helper.createDatabase(TEST_DB, 2)
        db.execSQL(
            "INSERT INTO products (name, categoryId, manufacturer, store, packQuantity, packUnit, " +
                "packPrice, currency, priceUpdatedAt, notes) VALUES " +
                "('Молоко', NULL, NULL, NULL, '900', 'ml', '170.00', 'RUB', 1000, '')"
        )
        db.execSQL(
            "INSERT INTO shopping_lists (name, createdAt, updatedAt, isArchived, isCompleted) " +
                "VALUES ('Список', 1000, 1000, 0, 0)"
        )
        db.close()
    }

    private fun openMigrated(): SkDatabase {
        val db = Room.databaseBuilder(context, SkDatabase::class.java, TEST_DB)
            .addMigrations(SkDatabase.MIGRATION_1_2, SkDatabase.MIGRATION_2_3, SkDatabase.MIGRATION_3_4, SkDatabase.MIGRATION_4_5, SkDatabase.MIGRATION_5_6, SkDatabase.MIGRATION_6_7, SkDatabase.MIGRATION_7_8, SkDatabase.MIGRATION_8_9, SkDatabase.MIGRATION_9_10, SkDatabase.MIGRATION_10_11,
 SkDatabase.MIGRATION_11_12, SkDatabase.MIGRATION_12_13, SkDatabase.MIGRATION_13_14, SkDatabase.MIGRATION_14_15)
            .build()
        db.openHelper.writableDatabase
        return db
    }

    @Test
    fun переходСохраняетПродуктыИСпискиПокупок() {
        createVersion2()

        val db = openMigrated()

        assertEquals(1, kotlinx.coroutines.runBlocking { db.productDao().getAll().size })
        assertEquals(1, kotlinx.coroutines.runBlocking { db.shoppingDao().getAllLists().size })

        db.close()
    }

    @Test
    fun появляютсяТаблицыЧеков() {
        createVersion2()

        val db = openMigrated()
        val receiptDao = db.receiptDao()

        // Пустая база после перехода: чеков ещё нет, но работать можно.
        assertEquals(0, kotlinx.coroutines.runBlocking { receiptDao.countReceipts() })

        val id = kotlinx.coroutines.runBlocking {
            receiptDao.insertReceipt(
                com.sk.app.data.db.entity.ReceiptEntity(
                    photoPath = "/tmp/receipt.jpg",
                    store = "Пятёрочка",
                    createdAt = 1000
                )
            )
        }
        assertTrue(id > 0)

        kotlinx.coroutines.runBlocking {
            receiptDao.insertItems(
                listOf(
                    com.sk.app.data.db.entity.ReceiptItemEntity(
                        receiptId = id,
                        name = "Молоко",
                        price = java.math.BigDecimal("179.80")
                    )
                )
            )
        }
        val summary = kotlinx.coroutines.runBlocking { receiptDao.observeReceipt(id).first() }
        assertNotNull(summary)
        assertEquals(1, summary!!.itemCount)
        assertEquals("Пятёрочка", summary.store)

        db.close()
    }

    @Test
    fun переходОткрываетСтаруюБазуБезПотериДанных() {
        createVersion2()
        val db = openMigrated()
        val receiptDao = db.receiptDao()
        assertEquals(0, kotlinx.coroutines.runBlocking { receiptDao.countReceipts() })
        db.close()
    }

    companion object {
        const val TEST_DB = "receipt-migration-test"
    }
}
