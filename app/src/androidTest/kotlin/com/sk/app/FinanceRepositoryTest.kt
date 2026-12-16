package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.FinanceBudgetRepository
import com.sk.app.data.repo.FinancePaymentRepository
import com.sk.app.data.repo.FinanceRepository
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.domain.FinancePaymentPeriod
import com.sk.app.domain.FinancePaymentStatus
import com.sk.app.domain.FinanceTransactionOrigin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Поведение единого журнала финансовых операций.
 *
 * Проверяются правила из ТЗ: доход увеличивает баланс, расход уменьшает,
 * правка и удаление пересчитывают баланс, начальный баланс не считается
 * доходом, оплата платежа создаёт расход, а повторный перенос покупки не
 * создаёт второй расход.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class FinanceRepositoryTest {

    private lateinit var db: SkDatabase
    private lateinit var finance: FinanceRepository
    private lateinit var payments: FinancePaymentRepository
    private lateinit var budgets: FinanceBudgetRepository
    private lateinit var shopping: ShoppingRepository

    private val today = LocalDate.now()

    @Before
    fun setUp() {
        val context: android.content.Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        finance = FinanceRepository(db)
        payments = FinancePaymentRepository(db)
        budgets = FinanceBudgetRepository(db, finance)
        shopping = ShoppingRepository(db, finance)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun registrationSurvivesEditsAndLegacyRestore() = runBlocking {
        val before = System.currentTimeMillis()
        val id = finance.addExpense(10000L, today)
        val stamp = requireNotNull(finance.transaction(id)).createdAt
        org.junit.Assert.assertTrue(stamp in before..System.currentTimeMillis())
        finance.updateTransaction(id, 25000L, today, null, null, "Правка")
        assertEquals(stamp, finance.transaction(id)?.createdAt)
        val transfer = com.sk.app.data.repo.FinanceTransfer(db)
        val backup = transfer.buildExport()
        val entry = backup.transactions.single()
        assertEquals(stamp, entry.createdAt)
        transfer.restore(backup.copy(transactions = listOf(entry, entry.copy(createdAt = 0))))
        assertEquals(listOf(stamp, 0L), finance.allTransactions().map { it.createdAt })
        assertEquals(-50000L, finance.balanceMinor())
    }

    @Test
    fun incomeIncreasesBalance() = runBlocking {
        finance.addIncome(8500000L, today)
        assertEquals(8500000L, finance.balanceMinor())
    }

    @Test
    fun expenseDecreasesBalance() = runBlocking {
        finance.addIncome(8500000L, today)
        finance.addExpense(5800000L, today)
        assertEquals(2700000L, finance.balanceMinor())
    }

    @Test
    fun negativeBalanceIsAllowed() = runBlocking {
        finance.addExpense(100000L, today)
        assertEquals(-100000L, finance.balanceMinor())
    }

    @Test
    fun manualTopUpIsRecordedInHistory() = runBlocking {
        finance.topUp(500000L, today, "Пополнение")
        val transactions = finance.allTransactions()
        assertEquals(1, transactions.size)
        assertEquals("income", transactions.first().type)
        assertEquals(500000L, finance.balanceMinor())
    }

    /**
     * Пока начальный баланс не задан, кошелёк ещё не создан — но операции
     * пользователя уже должны попадать в баланс.
     */
    @Test
    fun operationsCountBeforeInitialBalanceIsSet() = runBlocking {
        finance.addIncome(300000L, today)
        finance.addExpense(120000L, today)
        assertEquals(180000L, finance.balanceMinor())
        // Начальный баланс, заданный позже, добавляется к операциям.
        finance.setInitialBalance(100000L, today)
        assertEquals(280000L, finance.balanceMinor())
    }

    @Test
    fun adjustmentChangesBalanceButIsNotIncome() = runBlocking {
        finance.adjustBalance(150000L, today, "Корректировка")
        assertEquals(150000L, finance.balanceMinor())
        val totals = com.sk.app.data.repo.FinanceTotalsCalculator.of(finance.allTransactions())
        assertEquals(0L, totals.incomeMinor)
    }

    @Test
    fun initialBalanceIsNotCountedAsIncome() = runBlocking {
        finance.setInitialBalance(4850000L, today)
        assertEquals(4850000L, finance.balanceMinor())
        val totals = com.sk.app.data.repo.FinanceTotalsCalculator.of(finance.allTransactions())
        assertEquals(0L, totals.incomeMinor)
    }

    @Test
    fun operationsBeforeInitialBalanceDateAreNotCountedTwice() = runBlocking {
        // Операция случилась до установки начального баланса.
        finance.addIncome(100000L, today.minusDays(3))
        assertEquals(100000L, finance.balanceMinor())

        // Начальный баланс уже учитывает эти средства.
        finance.setInitialBalance(4850000L, today)
        assertEquals(4850000L, finance.balanceMinor())

        // Операция после даты установки учитывается.
        finance.addIncome(500000L, today)
        assertEquals(5350000L, finance.balanceMinor())
    }

    @Test
    fun editingTransactionRecalculatesBalance() = runBlocking {
        val id = finance.addExpense(100000L, today)
        assertEquals(-100000L, finance.balanceMinor())
        finance.updateTransaction(id, 250000L, today, null, null, "Расход")
        assertEquals(-250000L, finance.balanceMinor())
    }

    @Test
    fun deletingIncomeCancelsIt() = runBlocking {
        val id = finance.addIncome(100000L, today)
        finance.deleteTransaction(id)
        assertEquals(0L, finance.balanceMinor())
    }

    @Test
    fun deletingExpenseReturnsMoney() = runBlocking {
        val id = finance.addExpense(100000L, today)
        finance.deleteTransaction(id)
        assertEquals(0L, finance.balanceMinor())
    }

    @Test
    fun deletingCategoryKeepsTransactions() = runBlocking {
        finance.seedCategoriesIfEmpty()
        val category = finance.categories().first { it.name == "Продукты" }
        val id = finance.addExpense(100000L, today, category.id)
        finance.deleteCategory(category.id, null)
        val transactions = finance.allTransactions()
        assertEquals(1, transactions.size)
        assertNull(transactions.first().categoryId)
        assertNotNull(id)
    }

    @Test
    fun movingCategoryKeepsTransactions() = runBlocking {
        finance.seedCategoriesIfEmpty()
        val products = finance.categories().first { it.name == "Продукты" }
        val cafe = finance.categories().first { it.name == "Кафе" }
        finance.addExpense(100000L, today, products.id)
        finance.deleteCategory(products.id, cafe.id)
        val transactions = finance.allTransactions()
        assertEquals(1, transactions.size)
        assertEquals(cafe.id, transactions.first().categoryId)
    }

    @Test
    fun incomeSourcesAreUserCreated() = runBlocking {
        val id = finance.addIncomeSource("Подработка")
        assertNotNull(id)
        assertEquals(1, finance.incomeSources().size)
        finance.addIncome(400000L, today, id)
        assertEquals(400000L, finance.balanceMinor())
    }

    @Test
    fun similarIncomeIsNotDuplicated() = runBlocking {
        val source = finance.addIncomeSource("Зарплата")
        finance.addIncome(6000000L, today, source, "Зарплата")
        val similar = finance.findSimilar(
            type = com.sk.app.domain.FinanceTransactionType.INCOME,
            amountMinor = 6000000L,
            date = today,
            categoryId = null,
            incomeSourceId = source,
            comment = "Зарплата"
        )
        assertNotNull(similar)
        assertEquals(1, finance.allTransactions().size)
    }

    @Test
    fun payingPaymentCreatesExpense() = runBlocking {
        val templateId = payments.saveTemplate(
            id = null,
            name = "Аренда",
            amountMinor = 2500000L,
            categoryId = null,
            startDate = today.withDayOfMonth(1),
            dayOfMonth = today.dayOfMonth,
            dayOfWeek = 1,
            period = FinancePaymentPeriod.MONTHLY,
            comment = "",
            remindDaysBefore = 0,
            remindEnabled = false
        )
        payments.ensureInstances(today.withDayOfMonth(1), today.plusMonths(1))
        val instance = payments.instancesBetween(0L, Long.MAX_VALUE).first()
        assertNotNull(templateId)

        val transactionId = payments.markPaid(instance.id)
        assertNotNull(transactionId)
        assertEquals(-2500000L, finance.balanceMinor())

        val transaction = finance.transaction(transactionId!!)
        assertEquals(FinanceTransactionOrigin.PAYMENT.key, transaction?.origin)
    }

    @Test
    fun cancellingPaymentRestoresBalance() = runBlocking {
        payments.saveTemplate(
            id = null,
            name = "Аренда",
            amountMinor = 2500000L,
            categoryId = null,
            startDate = today.withDayOfMonth(1),
            dayOfMonth = today.dayOfMonth,
            dayOfWeek = 1,
            period = FinancePaymentPeriod.MONTHLY,
            comment = "",
            remindDaysBefore = 0,
            remindEnabled = false
        )
        payments.ensureInstances(today.withDayOfMonth(1), today.plusMonths(1))
        val instance = payments.instancesBetween(0L, Long.MAX_VALUE).first()
        payments.markPaid(instance.id)
        assertEquals(-2500000L, finance.balanceMinor())

        payments.unmarkPaid(instance.id)
        assertEquals(0L, finance.balanceMinor())
        assertEquals(
            FinancePaymentStatus.PENDING.key,
            payments.instance(instance.id)?.status
        )
    }

    @Test
    fun regularPaymentsAreGeneratedWithoutDuplicates() = runBlocking {
        payments.saveTemplate(
            id = null,
            name = "Интернет",
            amountMinor = 80000L,
            categoryId = null,
            startDate = today.withDayOfMonth(1),
            dayOfMonth = 10,
            dayOfWeek = 1,
            period = FinancePaymentPeriod.MONTHLY,
            comment = "",
            remindDaysBefore = 0,
            remindEnabled = false
        )
        val first = payments.ensureInstances(today.withDayOfMonth(1), today.plusMonths(3))
        val second = payments.ensureInstances(today.withDayOfMonth(1), today.plusMonths(3))
        assertTrue(first > 0)
        assertEquals(0, second)
        assertEquals(first, payments.instancesBetween(0L, Long.MAX_VALUE).size)
    }

    @Test
    fun changingInstanceAmountDoesNotChangeOthers() = runBlocking {
        payments.saveTemplate(
            id = null,
            name = "Подписки",
            amountMinor = 120000L,
            categoryId = null,
            startDate = today.withDayOfMonth(1),
            dayOfMonth = 20,
            dayOfWeek = 1,
            period = FinancePaymentPeriod.MONTHLY,
            comment = "",
            remindDaysBefore = 0,
            remindEnabled = false
        )
        payments.ensureInstances(today.withDayOfMonth(1), today.plusMonths(3))
        val instances = payments.instancesBetween(0L, Long.MAX_VALUE)
        assertTrue(instances.size >= 2)
        payments.updateInstanceAmount(instances.first().id, 500000L)
        assertEquals(500000L, payments.instance(instances.first().id)?.amountMinor)
        assertEquals(120000L, payments.instance(instances[1].id)?.amountMinor)
    }

    @Test
    fun kitchenTransferCreatesExpenseAndBlocksSecondTransfer() = runBlocking {
        finance.seedCategoriesIfEmpty()
        val listId = shopping.createList("Продукты")
        val itemId = shopping.addManualItemAndReturnId(listId, "Молоко", "1", "л")

        val categoryId = finance.categoryIdByName("Продукты")
        val first = shopping.transferToFinance(listId, itemId, 9500L, categoryId, "Молоко")
        assertNotNull(first)
        assertEquals(-9500L, finance.balanceMinor())

        // Повторный перенос той же покупки второй расход не создаёт.
        val second = shopping.transferToFinance(listId, itemId, 9500L, categoryId, "Молоко")
        assertEquals(first, second)
        assertEquals(1, finance.allTransactions().size)
    }

    @Test
    fun deletingLinkedExpenseClearsShoppingStatus() = runBlocking {
        finance.seedCategoriesIfEmpty()
        val listId = shopping.createList("Продукты")
        val itemId = shopping.addManualItemAndReturnId(listId, "Яйца", "10", "шт")
        val categoryId = finance.categoryIdByName("Продукты")
        val transactionId = shopping.transferToFinance(listId, itemId, 14000L, categoryId, "Яйца")
        assertNotNull(transactionId)

        finance.deleteTransaction(transactionId!!)
        val item = db.shoppingDao().itemById(itemId)
        assertNull(item?.financeTransactionId)
        // Операция удалена, баланс вернулся.
        assertEquals(0L, finance.balanceMinor())
    }

    @Test
    fun deletingShoppingListKeepsExpense() = runBlocking {
        finance.seedCategoriesIfEmpty()
        val listId = shopping.createList("Продукты")
        val itemId = shopping.addManualItemAndReturnId(listId, "Мука", "1", "кг")
        val categoryId = finance.categoryIdByName("Продукты")
        shopping.transferToFinance(listId, itemId, 8500L, categoryId, "Мука")
        assertEquals(-8500L, finance.balanceMinor())

        shopping.deleteList(listId)
        assertEquals(1, finance.allTransactions().size)
        assertEquals(-8500L, finance.balanceMinor())
    }

    @Test
    fun budgetImportDoesNotDuplicatePayments() = runBlocking {
        payments.saveTemplate(
            id = null,
            name = "Коммунальные",
            amountMinor = 450000L,
            categoryId = null,
            startDate = today.withDayOfMonth(1),
            dayOfMonth = 15,
            dayOfWeek = 1,
            period = FinancePaymentPeriod.MONTHLY,
            comment = "",
            remindDaysBefore = 0,
            remindEnabled = false
        )
        payments.ensureInstances(today.withDayOfMonth(1), today.plusMonths(1))

        val planId = budgets.savePlan(
            id = null,
            name = "Бюджет на месяц",
            description = "",
            startDate = today.withDayOfMonth(1),
            endDate = today.withDayOfMonth(1).plusMonths(1).minusDays(1),
            initialAmountMinor = 4850000L,
            expectedIncomeMinor = 3000000L
        )
        val added = budgets.importPayments(planId)
        assertTrue(added > 0)
        val second = budgets.importPayments(planId)
        assertEquals(0, second)
        assertEquals(added, budgets.items(planId).size)
    }

    @Test
    fun planningDoesNotChangeWalletBalance() = runBlocking {
        finance.addIncome(8500000L, today)
        val before = finance.balanceMinor()
        val planId = budgets.savePlan(
            id = null,
            name = "Отпуск",
            description = "",
            startDate = today,
            endDate = today.plusDays(30),
            initialAmountMinor = 1000000L,
            expectedIncomeMinor = 500000L
        )
        budgets.addItem(planId, "Отель", null, 800000L, false)
        budgets.importWalletBalance(planId)
        assertEquals(before, finance.balanceMinor())
    }

    @Test
    fun planComparisonUsesActualTransactions() = runBlocking {
        finance.seedCategoriesIfEmpty()
        val products = finance.categories().first { it.name == "Продукты" }
        val start = today.withDayOfMonth(1)
        val end = start.plusMonths(1).minusDays(1)
        val planId = budgets.savePlan(
            id = null,
            name = "Месяц",
            description = "",
            startDate = start,
            endDate = end,
            initialAmountMinor = 1000000L,
            expectedIncomeMinor = 0L
        )
        budgets.addItem(planId, "Продукты", products.id, 120000L, false)
        finance.addExpense(95000L, today, products.id)

        val totals = budgets.totals(planId)
        assertEquals(120000L, totals.plannedMinor)
        // Факт берётся из журнала за период плана.
        assertEquals(95000L, totals.actualMinor)
        // Нераспределённый остаток считается от доступных средств.
        assertEquals(880000L, totals.remainingMinor)
        assertEquals(0L, totals.deficitMinor)

        // В сравнении с фактом по категории видно, сколько не освоено.
        val rows = com.sk.app.data.repo.FinancePlanComparison.build(
            budgets.items(planId),
            finance.allTransactions(),
            mapOf(products.id to "Продукты")
        )
        assertEquals(1, rows.size)
        assertEquals(120000L, rows.first().plannedMinor)
        assertEquals(95000L, rows.first().actualMinor)
        assertEquals(25000L, rows.first().remainingMinor)
    }
}
