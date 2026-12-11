package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.FinanceBudgetItemEntity
import com.sk.app.data.db.entity.FinanceBudgetPlanEntity
import kotlinx.coroutines.flow.Flow

/** Планы бюджета и статьи их распределения. */
@Dao
interface FinanceBudgetDao {

    @Query("SELECT * FROM finance_budget_plans ORDER BY isArchived ASC, startDate DESC, id DESC")
    fun observePlans(): Flow<List<FinanceBudgetPlanEntity>>

    @Query("SELECT * FROM finance_budget_plans WHERE id = :id")
    fun observePlan(id: Long): Flow<FinanceBudgetPlanEntity?>

    @Query("SELECT * FROM finance_budget_plans WHERE id = :id")
    suspend fun plan(id: Long): FinanceBudgetPlanEntity?

    @Query("SELECT * FROM finance_budget_plans")
    suspend fun plans(): List<FinanceBudgetPlanEntity>

    @Insert
    suspend fun insertPlan(plan: FinanceBudgetPlanEntity): Long

    @Update
    suspend fun updatePlan(plan: FinanceBudgetPlanEntity)

    @Query("DELETE FROM finance_budget_plans WHERE id = :id")
    suspend fun deletePlan(id: Long)

    @Query("DELETE FROM finance_budget_plans")
    suspend fun deleteAllPlans()

    @Query("SELECT * FROM finance_budget_items WHERE planId = :planId ORDER BY sortOrder ASC, id ASC")
    fun observeItems(planId: Long): Flow<List<FinanceBudgetItemEntity>>

    @Query("SELECT * FROM finance_budget_items WHERE planId = :planId ORDER BY sortOrder ASC, id ASC")
    suspend fun items(planId: Long): List<FinanceBudgetItemEntity>

    @Query("SELECT * FROM finance_budget_items WHERE planId = :planId AND linkedPaymentInstanceId = :paymentId LIMIT 1")
    suspend fun itemByPayment(planId: Long, paymentId: Long): FinanceBudgetItemEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItem(item: FinanceBudgetItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItems(items: List<FinanceBudgetItemEntity>): List<Long>

    @Update
    suspend fun updateItem(item: FinanceBudgetItemEntity)

    @Query("DELETE FROM finance_budget_items WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("DELETE FROM finance_budget_items WHERE planId = :planId")
    suspend fun deleteItems(planId: Long)
}
