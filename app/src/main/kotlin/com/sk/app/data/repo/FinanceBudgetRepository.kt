package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.FinanceBudgetItemEntity
import com.sk.app.data.db.entity.FinanceBudgetPlanEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.domain.FinancePaymentStatus
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceTransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Планирование бюджета.
 *
 * План ничего не меняет в кошельке: он живёт отдельно от журнала
 * операций. Ожидаемые доходы и запланированные расходы — не фактические
 * операции и в статистику не попадают.
 */
class FinanceBudgetRepository(
    private val db: SkDatabase,
    private val finance: FinanceRepository
) {

    private val dao = db.financeBudgetDao()
    private val paymentDao = db.financePaymentDao()

    fun observePlans(): Flow<List<FinanceBudgetPlanEntity>> = dao.observePlans()

    fun observePlan(id: Long): Flow<FinanceBudgetPlanEntity?> = dao.observePlan(id)

    fun observeItems(planId: Long): Flow<List<FinanceBudgetItemEntity>> = dao.observeItems(planId)

    suspend fun plan(id: Long): FinanceBudgetPlanEntity? = dao.plan(id)

    suspend fun items(planId: Long): List<FinanceBudgetItemEntity> = dao.items(planId)

    // --------------------------------------------------------------- планы

    suspend fun savePlan(
        id: Long?,
        name: String,
        description: String,
        startDate: LocalDate,
        endDate: LocalDate,
        initialAmountMinor: Long,
        expectedIncomeMinor: Long
    ): Long {
        require(name.isNotBlank()) { "Название плана не может быть пустым" }
        require(!endDate.isBefore(startDate)) { "Дата окончания не может быть раньше даты начала" }
        val now = System.currentTimeMillis()
        val existing = if (id != null && id > 0) dao.plan(id) else null
        val entity = FinanceBudgetPlanEntity(
            id = existing?.id ?: 0,
            name = name.trim(),
            description = description.trim(),
            startDate = FinancePeriod.startOfDay(startDate),
            endDate = FinancePeriod.startOfDay(endDate),
            initialAmountMinor = initialAmountMinor,
            importedWalletBalanceMinor = existing?.importedWalletBalanceMinor,
            importedWalletAt = existing?.importedWalletAt,
            expectedIncomeMinor = expectedIncomeMinor,
            isArchived = existing?.isArchived ?: false,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        return if (existing == null) dao.insertPlan(entity) else {
            dao.updatePlan(entity)
            entity.id
        }
    }

    /**
     * Импорт баланса кошелька в план.
     *
     * Импортированное значение сохраняется в плане как его исходная сумма:
     * изменение реальных средств не ломает первоначальный расчёт, пока
     * пользователь сам не нажмёт «Обновить из кошелька».
     */
    suspend fun importWalletBalance(planId: Long): Long {
        val plan = dao.plan(planId) ?: return 0
        val balance = finance.balanceMinor()
        val now = System.currentTimeMillis()
        dao.updatePlan(
            plan.copy(
                initialAmountMinor = balance,
                importedWalletBalanceMinor = balance,
                importedWalletAt = now,
                updatedAt = now
            )
        )
        return balance
    }

    suspend fun setInitialAmount(planId: Long, amountMinor: Long) {
        val plan = dao.plan(planId) ?: return
        dao.updatePlan(
            plan.copy(
                initialAmountMinor = amountMinor,
                importedWalletBalanceMinor = null,
                importedWalletAt = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setExpectedIncome(planId: Long, amountMinor: Long) {
        val plan = dao.plan(planId) ?: return
        dao.updatePlan(plan.copy(expectedIncomeMinor = amountMinor, updatedAt = System.currentTimeMillis()))
    }

    suspend fun archivePlan(planId: Long, archived: Boolean) {
        val plan = dao.plan(planId) ?: return
        dao.updatePlan(plan.copy(isArchived = archived, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deletePlan(planId: Long) = dao.deletePlan(planId)

    /** Копия плана со статьями — для сравнения вариантов. */
    suspend fun duplicatePlan(planId: Long): Long? = db.withTransaction {
        val plan = dao.plan(planId) ?: return@withTransaction null
        val now = System.currentTimeMillis()
        val newId = dao.insertPlan(
            plan.copy(
                id = 0,
                name = "${plan.name} (копия)",
                isArchived = false,
                createdAt = now,
                updatedAt = now
            )
        )
        val sourceItems = dao.items(planId)
        if (sourceItems.isNotEmpty()) {
            dao.insertItems(
                sourceItems.map { item ->
                    item.copy(
                        id = 0,
                        planId = newId,
                        linkedPaymentInstanceId = null,
                        createdAt = now,
                        updatedAt = now
                    )
                }
            )
        }
        newId
    }

    // -------------------------------------------------------------- статьи

    suspend fun addItem(
        planId: Long,
        name: String,
        categoryId: Long?,
        plannedMinor: Long,
        isDeferred: Boolean = false
    ): Long {
        require(name.isNotBlank()) { "Название статьи не может быть пустым" }
        val now = System.currentTimeMillis()
        return dao.insertItem(
            FinanceBudgetItemEntity(
                planId = planId,
                name = name.trim(),
                categoryId = categoryId,
                plannedMinor = plannedMinor,
                isDeferred = isDeferred,
                sortOrder = dao.items(planId).size,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateItem(item: FinanceBudgetItemEntity) {
        dao.updateItem(
            item.copy(
                name = item.name.trim(),
                plannedMinor = item.plannedMinor.coerceAtLeast(0),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteItem(itemId: Long) = dao.deleteItem(itemId)

    /**
     * Импорт неоплаченных обязательных платежей за период плана.
     *
     * Платёж, уже попавший в план, второй раз не добавляется: у статьи
     * хранится ссылка на платёж, а пара «план + платёж» уникальна.
     */
    suspend fun importPayments(planId: Long): Int {
        val plan = dao.plan(planId) ?: return 0
        val instances = paymentDao.between(plan.startDate, plan.endDate)
            .filter { it.status == FinancePaymentStatus.PENDING.key }
        if (instances.isEmpty()) return 0
        var added = 0
        db.withTransaction {
            instances.forEach { instance ->
                if (dao.itemByPayment(planId, instance.id) != null) return@forEach
                val now = System.currentTimeMillis()
                val inserted = dao.insertItem(
                    FinanceBudgetItemEntity(
                        planId = planId,
                        name = instance.name,
                        categoryId = instance.categoryId,
                        plannedMinor = instance.amountMinor,
                        linkedPaymentInstanceId = instance.id,
                        sortOrder = dao.items(planId).size,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (inserted > 0) added++
            }
        }
        return added
    }

    // ------------------------------------------------------------ расчёты

    /**
     * Итоги плана.
     *
     * Фактические расходы берутся из журнала за период плана, поэтому одна
     * операция не может попасть в план дважды.
     */
    suspend fun totals(planId: Long): FinancePlanTotals {
        val plan = dao.plan(planId) ?: return FinancePlanTotals()
        val items = dao.items(planId)
        val transactions = finance.transactionsBetween(plan.startDate, plan.endDate)
        return FinancePlanTotals.of(plan, items, transactions)
    }
}

/** Итоги бюджетного плана. */
data class FinancePlanTotals(
    val initialMinor: Long = 0,
    val expectedIncomeMinor: Long = 0,
    val plannedMinor: Long = 0,
    val deferredMinor: Long = 0,
    val actualMinor: Long = 0
) {
    /** Всего доступно: начальные средства плюс ожидаемые поступления. */
    val availableMinor: Long get() = initialMinor + expectedIncomeMinor

    /** Нераспределённые средства. */
    val remainingMinor: Long get() = availableMinor - plannedMinor

    /** Дефицит: на сколько не хватает средств. */
    val deficitMinor: Long get() = if (remainingMinor < 0) -remainingMinor else 0

    companion object {
        fun of(
            plan: FinanceBudgetPlanEntity,
            items: List<FinanceBudgetItemEntity>,
            transactions: List<FinanceTransactionEntity>
        ): FinancePlanTotals {
            var planned = 0L
            var deferred = 0L
            items.forEach { item ->
                if (item.isDeferred) deferred += item.plannedMinor else planned += item.plannedMinor
            }
            val actual = transactions
                .filter { it.type == FinanceTransactionType.EXPENSE.key }
                .sumOf { it.amountMinor }
            return FinancePlanTotals(
                initialMinor = plan.initialAmountMinor,
                expectedIncomeMinor = plan.expectedIncomeMinor,
                plannedMinor = planned,
                deferredMinor = deferred,
                actualMinor = actual
            )
        }
    }
}

/**
 * Сравнение плана и факта по категориям.
 *
 * Остаток положителен, когда потрачено меньше плана, отрицателен — когда
 * больше.
 */
data class FinancePlanComparisonRow(
    val categoryId: Long?,
    val categoryName: String,
    val plannedMinor: Long,
    val actualMinor: Long
) {
    val remainingMinor: Long get() = plannedMinor - actualMinor
}

object FinancePlanComparison {

    fun build(
        items: List<FinanceBudgetItemEntity>,
        transactions: List<FinanceTransactionEntity>,
        categoryNames: Map<Long, String>
    ): List<FinancePlanComparisonRow> {
        val plannedByCategory = items
            .filter { !it.isDeferred }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.plannedMinor } }

        val actualByCategory = transactions
            .filter { it.type == FinanceTransactionType.EXPENSE.key }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }

        val categoryIds = plannedByCategory.keys.toSet() + actualByCategory.keys.toSet()
        return categoryIds
            .filter { it != null }
            .map { id ->
                FinancePlanComparisonRow(
                    categoryId = id,
                    categoryName = categoryNames[id] ?: "Без категории",
                    plannedMinor = plannedByCategory[id] ?: 0L,
                    actualMinor = actualByCategory[id] ?: 0L
                )
            }
            .sortedByDescending { it.plannedMinor }
    }
}
