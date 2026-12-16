package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.FinanceRepository
import com.sk.app.domain.FinanceWalletSourceKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Переход с версии 10 на версию 11: появляются источники кошелька.
 *
 * Переход неразрушающий: прежние операции остаются в обычном кошельке, их
 * суммы не меняются, деньги не пересчитываются.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class FinanceWalletSourceMigrationTest {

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

    private fun createVersion10() {
        val db = helper.createDatabase(TEST_DB, 10)
        db.execSQL(
            "INSERT INTO finance_wallet (id, initialBalanceMinor, initialBalanceDate, createdAt, updatedAt) " +
                "VALUES (1, 100000, 0, 1000, 1000)"
        )
        db.execSQL(
            "INSERT INTO finance_transactions (id, type, amountMinor, date, categoryId, incomeSourceId, " +
                "comment, origin, originId, currency, createdAt, updatedAt) VALUES " +
                "(1, 'income', 50000, 1000, NULL, NULL, 'Зарплата', 'manual', NULL, 'RUB', 1000, 1000)"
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
    fun migrateAddsWalletSourcesTable() {
        createVersion10()
        val db = openMigrated()

        val tables = mutableSetOf<String>()
        db.openHelper.readableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type = 'table'"
        ).use { cursor ->
            while (cursor.moveToNext()) tables += cursor.getString(0)
        }
        assertTrue(tables.contains("finance_wallet_sources"))

        db.close()
    }

    @Test
    fun migrateKeepsFinanceDataAndBalance() = runBlocking {
        createVersion10()
        val db = openMigrated()
        val repository = FinanceRepository(db)

        val transactions = repository.allTransactions()
        assertEquals(1, transactions.size)
        assertEquals(50000L, transactions.first().amountMinor)
        assertNull(transactions.first().walletSourceId)

        // Начальный баланс и прежняя операция остаются в обычном кошельке.
        assertEquals(150000L, repository.balanceMinor())

        db.close()
    }

    @Test
    fun walletSourcesWorkAfterMigration() = runBlocking {
        createVersion10()
        val db = openMigrated()
        val repository = FinanceRepository(db)

        val id = repository.addWalletSource("Сбербанк", FinanceWalletSourceKind.BANK)
        repository.topUp(250000L, java.time.LocalDate.now(), "Пополнение", id)

        assertEquals(400000L, repository.balanceMinor())
        val balances = repository.observeWalletSourceBalances().first()
        assertEquals(2, balances.size)
        assertEquals(250000L, balances.first { it.id == id }.balanceMinor)
        assertEquals(150000L, balances.first { it.isDefault }.balanceMinor)

        db.close()
    }

    private companion object {
        const val TEST_DB = "sk-finance-sources-migration-test.db"
    }
}
