package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.FinancePaymentInstanceEntity
import com.sk.app.data.db.entity.FinanceRecurringPaymentEntity
import kotlinx.coroutines.flow.Flow

/**
 * Обязательные платежи: шаблоны регулярных платежей и созданные по ним
 * конкретные платежи.
 */
@Dao
interface FinancePaymentDao {

    // ------------------------------------------------------------- шаблоны

    @Query("SELECT * FROM finance_recurring_payments ORDER BY isActive DESC, name ASC")
    fun observeTemplates(): Flow<List<FinanceRecurringPaymentEntity>>

    @Query("SELECT * FROM finance_recurring_payments WHERE id = :id")
    suspend fun template(id: Long): FinanceRecurringPaymentEntity?

    @Query("SELECT * FROM finance_recurring_payments WHERE isActive = 1")
    suspend fun activeTemplates(): List<FinanceRecurringPaymentEntity>

    @Insert
    suspend fun insertTemplate(template: FinanceRecurringPaymentEntity): Long

    @Update
    suspend fun updateTemplate(template: FinanceRecurringPaymentEntity)

    @Query("DELETE FROM finance_recurring_payments WHERE id = :id")
    suspend fun deleteTemplate(id: Long)

    // ---------------------------------------------------------- экземпляры

    @Query("SELECT * FROM finance_payment_instances ORDER BY dueDate ASC, id ASC")
    fun observeInstances(): Flow<List<FinancePaymentInstanceEntity>>

    @Query("SELECT * FROM finance_payment_instances ORDER BY dueDate ASC, id ASC")
    suspend fun observeInstancesOnce(): List<FinancePaymentInstanceEntity>

    @Query("SELECT * FROM finance_payment_instances WHERE dueDate BETWEEN :from AND :to ORDER BY dueDate ASC, id ASC")
    fun observeBetween(from: Long, to: Long): Flow<List<FinancePaymentInstanceEntity>>

    @Query("SELECT * FROM finance_payment_instances WHERE dueDate BETWEEN :from AND :to ORDER BY dueDate ASC, id ASC")
    suspend fun between(from: Long, to: Long): List<FinancePaymentInstanceEntity>

    @Query("SELECT * FROM finance_payment_instances WHERE id = :id")
    suspend fun instance(id: Long): FinancePaymentInstanceEntity?

    @Query("SELECT * FROM finance_payment_instances WHERE templateId = :templateId AND dueDate = :dueDate LIMIT 1")
    suspend fun byTemplateAndDate(templateId: Long, dueDate: Long): FinancePaymentInstanceEntity?

    @Query("SELECT * FROM finance_payment_instances WHERE status = 'pending' AND templateId = :templateId")
    suspend fun pendingOfTemplate(templateId: Long): List<FinancePaymentInstanceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertInstance(instance: FinancePaymentInstanceEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertInstances(instances: List<FinancePaymentInstanceEntity>): List<Long>

    @Update
    suspend fun updateInstance(instance: FinancePaymentInstanceEntity)

    @Query("DELETE FROM finance_payment_instances WHERE id = :id")
    suspend fun deleteInstance(id: Long)

    @Query("DELETE FROM finance_payment_instances WHERE templateId = :templateId AND status = 'pending'")
    suspend fun deletePendingOfTemplate(templateId: Long)

    @Query("DELETE FROM finance_payment_instances")
    suspend fun clearInstances()
}
