package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.data.db.entity.FinanceIncomeSourceEntity
import com.sk.app.data.db.entity.FinanceSettingsEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.data.db.entity.FinanceWalletEntity
import com.sk.app.data.db.entity.FinanceWalletSourceEntity
import com.sk.app.data.db.entity.FinanceWalletSourceSumRow
import kotlinx.coroutines.flow.Flow

/**
 * Доступ к единому журналу финансовых операций и справочникам раздела.
 *
 * Баланс кошелька не хранится отдельным числом: он вычисляется из
 * начального баланса и журнала. Поэтому расход не может «потеряться» —
 * баланс всегда согласован с операциями.
 */
@Dao
interface FinanceDao {

    // ------------------------------------------------------------- кошелёк

    @Query("SELECT * FROM finance_wallet WHERE id = 1")
    fun observeWallet(): Flow<FinanceWalletEntity?>

    @Query("SELECT * FROM finance_wallet WHERE id = 1")
    suspend fun wallet(): FinanceWalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWallet(wallet: FinanceWalletEntity)

    /**
     * Текущий баланс: начальный баланс плюс операции, случившиеся не раньше
     * даты его установки.
     *
     * Операции до этой даты уже учтены в начальном балансе, поэтому в
     * кошелёк повторно не попадают.
     *
     * Пока начальный баланс не задан, кошелёк не создан: в этом случае
     * учитываются все операции, а отсечка по дате равна нулю. Иначе первая же
     * операция пользователя не попала бы в баланс.
     *
     * Баланс — это сумма всех источников кошелька: операции с источником и
     * без него считаются вместе, поэтому расхождений быть не может.
     */
    @Query(
        """
        SELECT
          COALESCE((SELECT initialBalanceMinor FROM finance_wallet WHERE id = 1), 0) +
          COALESCE((
            SELECT SUM(
              CASE type
                WHEN 'income' THEN amountMinor
                WHEN 'expense' THEN -amountMinor
                ELSE amountMinor
              END
            )
            FROM finance_transactions
            WHERE date >= COALESCE((SELECT initialBalanceDate FROM finance_wallet WHERE id = 1), 0)
          ), 0)
        """
    )
    fun observeBalanceMinor(): Flow<Long>

    @Query(
        """
        SELECT
          COALESCE((SELECT initialBalanceMinor FROM finance_wallet WHERE id = 1), 0) +
          COALESCE((
            SELECT SUM(
              CASE type
                WHEN 'income' THEN amountMinor
                WHEN 'expense' THEN -amountMinor
                ELSE amountMinor
              END
            )
            FROM finance_transactions
            WHERE date >= COALESCE((SELECT initialBalanceDate FROM finance_wallet WHERE id = 1), 0)
          ), 0)
        """
    )
    suspend fun balanceMinor(): Long

    // --------------------------------------------------- источники кошелька

    @Query("SELECT * FROM finance_wallet_sources ORDER BY sortOrder ASC, name ASC")
    fun observeWalletSources(): Flow<List<FinanceWalletSourceEntity>>

    @Query("SELECT * FROM finance_wallet_sources ORDER BY sortOrder ASC, name ASC")
    suspend fun walletSources(): List<FinanceWalletSourceEntity>

    @Query("SELECT * FROM finance_wallet_sources WHERE id = :id")
    suspend fun walletSource(id: Long): FinanceWalletSourceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWalletSource(source: FinanceWalletSourceEntity): Long

    @Update
    suspend fun updateWalletSource(source: FinanceWalletSourceEntity)

    @Query("DELETE FROM finance_wallet_sources WHERE id = :id")
    suspend fun deleteWalletSource(id: Long)

    @Query("DELETE FROM finance_wallet_sources")
    suspend fun deleteAllWalletSources()

    /** Операции источника переходят в обычный кошелёк, а не исчезают. */
    @Query("UPDATE finance_transactions SET walletSourceId = NULL, updatedAt = :now WHERE walletSourceId = :id")
    suspend fun moveWalletSourceTransactions(id: Long, now: Long)

    /**
     * Сумма операций по каждому источнику кошелька.
     *
     * Отсечка по дате начального баланса такая же, как у всего кошелька:
     * операции раньше этой даты уже учтены в начальном балансе.
     */
    @Query(
        """
        SELECT walletSourceId AS sourceId,
               SUM(
                 CASE type
                   WHEN 'income' THEN amountMinor
                   WHEN 'expense' THEN -amountMinor
                   ELSE amountMinor
                 END
               ) AS totalMinor
        FROM finance_transactions
        WHERE date >= COALESCE((SELECT initialBalanceDate FROM finance_wallet WHERE id = 1), 0)
        GROUP BY walletSourceId
        """
    )
    fun observeWalletSourceSums(): Flow<List<FinanceWalletSourceSumRow>>

    // ------------------------------------------------------------ операции

    @Query("SELECT * FROM finance_transactions ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeAll(): Flow<List<FinanceTransactionEntity>>

    @Query("SELECT * FROM finance_transactions ORDER BY date DESC, createdAt DESC, id DESC")
    suspend fun all(): List<FinanceTransactionEntity>

    @Query("SELECT * FROM finance_transactions WHERE date BETWEEN :from AND :to ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeBetween(from: Long, to: Long): Flow<List<FinanceTransactionEntity>>

    @Query("SELECT * FROM finance_transactions WHERE date BETWEEN :from AND :to ORDER BY date DESC, createdAt DESC, id DESC")
    suspend fun between(from: Long, to: Long): List<FinanceTransactionEntity>

    @Query("SELECT * FROM finance_transactions WHERE id = :id")
    fun observeById(id: Long): Flow<FinanceTransactionEntity?>

    @Query("SELECT * FROM finance_transactions WHERE id = :id")
    suspend fun byId(id: Long): FinanceTransactionEntity?

    @Query("SELECT * FROM finance_transactions WHERE origin = :origin AND originId = :originId LIMIT 1")
    suspend fun byOrigin(origin: String, originId: String): FinanceTransactionEntity?

    @Query("SELECT COUNT(*) FROM finance_transactions WHERE origin = :origin AND originId = :originId")
    suspend fun countByOrigin(origin: String, originId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: FinanceTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(transactions: List<FinanceTransactionEntity>): List<Long>

    @Update
    suspend fun update(transaction: FinanceTransactionEntity)

    @Query("UPDATE finance_transactions SET amountMinor = :amountMinor, date = :date, updatedAt = :now WHERE id = :id")
    suspend fun updateAmountAndDate(id: Long, amountMinor: Long, date: Long, now: Long)

    @Query("DELETE FROM finance_transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM finance_transactions")
    suspend fun clearTransactions()

    // ------------------------------------------------------------ категории

    @Query("SELECT * FROM finance_expense_categories ORDER BY isArchived ASC, sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<FinanceExpenseCategoryEntity>>

    @Query("SELECT * FROM finance_expense_categories ORDER BY isArchived ASC, sortOrder ASC, name ASC")
    suspend fun categories(): List<FinanceExpenseCategoryEntity>

    @Query("SELECT * FROM finance_expense_categories WHERE id = :id")
    suspend fun category(id: Long): FinanceExpenseCategoryEntity?

    @Query("SELECT COUNT(*) FROM finance_transactions WHERE categoryId = :id")
    suspend fun transactionCountInCategory(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategory(category: FinanceExpenseCategoryEntity): Long

    @Update
    suspend fun updateCategory(category: FinanceExpenseCategoryEntity)

    /** Перенос операций в другую категорию — перед удалением старой. */
    @Query("UPDATE finance_transactions SET categoryId = :newId, updatedAt = :now WHERE categoryId = :oldId")
    suspend fun moveCategoryTransactions(oldId: Long, newId: Long?, now: Long)

    @Query("DELETE FROM finance_expense_categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("DELETE FROM finance_expense_categories")
    suspend fun deleteAllCategories()

    // ------------------------------------------------------- источники дохода

    @Query("SELECT * FROM finance_income_sources ORDER BY isArchived ASC, sortOrder ASC, name ASC")
    fun observeIncomeSources(): Flow<List<FinanceIncomeSourceEntity>>

    @Query("SELECT * FROM finance_income_sources ORDER BY isArchived ASC, sortOrder ASC, name ASC")
    suspend fun incomeSources(): List<FinanceIncomeSourceEntity>

    @Query("SELECT * FROM finance_income_sources WHERE id = :id")
    suspend fun incomeSource(id: Long): FinanceIncomeSourceEntity?

    @Query("SELECT COUNT(*) FROM finance_transactions WHERE incomeSourceId = :id")
    suspend fun transactionCountInSource(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIncomeSource(source: FinanceIncomeSourceEntity): Long

    @Update
    suspend fun updateIncomeSource(source: FinanceIncomeSourceEntity)

    @Query("DELETE FROM finance_income_sources WHERE id = :id")
    suspend fun deleteIncomeSource(id: Long)

    @Query("DELETE FROM finance_income_sources")
    suspend fun deleteAllSources()

    // ------------------------------------------------------------ настройки

    @Query("SELECT * FROM finance_settings WHERE id = 1")
    fun observeSettings(): Flow<FinanceSettingsEntity?>

    @Query("SELECT * FROM finance_settings WHERE id = 1")
    suspend fun settings(): FinanceSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: FinanceSettingsEntity)

    @Query("DELETE FROM finance_settings")
    suspend fun clearSettings()
}
