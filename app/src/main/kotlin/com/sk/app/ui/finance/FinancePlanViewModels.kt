package com.sk.app.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.FinanceBudgetItemEntity
import com.sk.app.data.db.entity.FinanceBudgetPlanEntity
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceStatisticsPeriod
import com.sk.app.domain.FinanceTransactionType
import com.sk.app.data.repo.FinancePlanComparison
import com.sk.app.data.repo.FinancePlanComparisonRow
import com.sk.app.data.repo.FinancePlanTotals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

// ------------------------------------------------------- список планов

data class FinanceBudgetUiState(
    val plans: List<FinanceBudgetPlanEntity> = emptyList(),
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinanceBudgetViewModel(private val container: AppContainer) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceBudgetUiState> = combine(
        container.financeBudgets.observePlans(),
        message
    ) { plans, note ->
        FinanceBudgetUiState(plans = plans, message = note, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceBudgetUiState())

    fun create(
        name: String,
        description: String,
        startDate: LocalDate,
        endDate: LocalDate,
        initialAmountMinor: Long,
        expectedIncomeMinor: Long,
        onCreated: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val id = container.financeBudgets.savePlan(
                id = null,
                name = name,
                description = description,
                startDate = startDate,
                endDate = endDate,
                initialAmountMinor = initialAmountMinor,
                expectedIncomeMinor = expectedIncomeMinor
            )
            message.value = "План создан"
            onCreated(id)
        }
    }

    fun duplicate(planId: Long) {
        viewModelScope.launch {
            container.financeBudgets.duplicatePlan(planId)
            message.value = "Создена копия плана"
        }
    }

    fun archive(planId: Long, archived: Boolean) {
        viewModelScope.launch {
            container.financeBudgets.archivePlan(planId, archived)
        }
    }

    fun delete(planId: Long) {
        viewModelScope.launch {
            container.financeBudgets.deletePlan(planId)
            message.value = "План удалён"
        }
    }

    fun clearMessage() { message.value = null }
}

// ------------------------------------------------------- один план

data class FinanceBudgetPlanUiState(
    val plan: FinanceBudgetPlanEntity? = null,
    val items: List<FinanceBudgetItemEntity> = emptyList(),
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val totals: FinancePlanTotals = FinancePlanTotals(),
    val comparison: List<FinancePlanComparisonRow> = emptyList(),
    val walletBalanceMinor: Long = 0,
    val currency: String = "RUB",
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinanceBudgetPlanViewModel(
    private val container: AppContainer,
    private val planId: Long
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceBudgetPlanUiState> = combine(
        combine(
            container.financeBudgets.observePlan(planId),
            container.financeBudgets.observeItems(planId),
            container.finance.observeCategories(),
            container.finance.observeSettings()
        ) { plan, items, categories, settings ->
            PlanBase(plan, items, categories, settings?.currency ?: "RUB")
        },
        container.finance.observeTransactions(),
        container.finance.observeBalanceMinor(),
        message
    ) { base, transactions, balance, note ->
        val plan = base.plan
        val categoryNames = base.categories.associate { it.id to it.name }
        val inPeriod = if (plan == null) emptyList() else transactions.filter {
            it.date in plan.startDate..plan.endDate
        }
        val totals = if (plan == null) FinancePlanTotals() else
            FinancePlanTotals.of(plan, base.items, inPeriod)
        FinanceBudgetPlanUiState(
            plan = plan,
            items = base.items,
            categories = base.categories.filter { !it.isArchived },
            totals = totals,
            comparison = FinancePlanComparison.build(base.items, inPeriod, categoryNames),
            walletBalanceMinor = balance,
            currency = base.currency,
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceBudgetPlanUiState())

    fun rename(name: String) {
        viewModelScope.launch {
            val plan = container.financeBudgets.plan(planId) ?: return@launch
            container.financeBudgets.savePlan(
                id = planId,
                name = name,
                description = plan.description,
                startDate = FinancePeriod.toLocalDate(plan.startDate),
                endDate = FinancePeriod.toLocalDate(plan.endDate),
                initialAmountMinor = plan.initialAmountMinor,
                expectedIncomeMinor = plan.expectedIncomeMinor
            )
            message.value = "План сохранён"
        }
    }

    fun setExpectedIncome(amountMinor: Long) {
        viewModelScope.launch {
            container.financeBudgets.setExpectedIncome(planId, amountMinor)
            message.value = "Ожидаемые доходы обновлены"
        }
    }

    /** Импорт баланса кошелька: план запоминает значение на момент импорта. */
    fun importWalletBalance() {
        viewModelScope.launch {
            val balance = container.financeBudgets.importWalletBalance(planId)
            message.value = "Баланс кошелька импортирован: ${FinanceMoney.format(balance, state.value.currency)}"
        }
    }

    fun setInitialAmount(amountMinor: Long) {
        viewModelScope.launch {
            container.financeBudgets.setInitialAmount(planId, amountMinor)
            message.value = "Начальные средства обновлены"
        }
    }

    fun addItem(name: String, categoryId: Long?, plannedMinor: Long, isDeferred: Boolean) {
        viewModelScope.launch {
            container.financeBudgets.addItem(planId, name, categoryId, plannedMinor, isDeferred)
            message.value = "Статья добавлена"
        }
    }

    fun updateItem(item: FinanceBudgetItemEntity) {
        viewModelScope.launch {
            container.financeBudgets.updateItem(item)
        }
    }

    fun deleteItem(itemId: Long) {
        viewModelScope.launch {
            container.financeBudgets.deleteItem(itemId)
        }
    }

    /** Импорт неоплаченных обязательных платежей — без дублей. */
    fun importPayments() {
        viewModelScope.launch {
            val added = container.financeBudgets.importPayments(planId)
            message.value = if (added > 0) {
                "Добавлено платежей: $added"
            } else {
                "Новых платежей нет — все уже учтены"
            }
        }
    }

    fun clearMessage() { message.value = null }
}

private data class PlanBase(
    val plan: FinanceBudgetPlanEntity?,
    val items: List<FinanceBudgetItemEntity>,
    val categories: List<FinanceExpenseCategoryEntity>,
    val currency: String
)

// --------------------------------------------------------- статистика

/** Доля категории в расходах. */
data class FinanceCategoryShare(
    val categoryId: Long?,
    val name: String,
    val amountMinor: Long,
    val share: Float
)

data class FinanceStatsUiState(
    val period: FinanceStatisticsPeriod = FinanceStatisticsPeriod.MONTH,
    val from: LocalDate = FinancePeriod.today(),
    val to: LocalDate = FinancePeriod.today(),
    val currency: String = "RUB",
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0,
    val previousIncomeMinor: Long = 0,
    val previousExpenseMinor: Long = 0,
    val avgMonthIncomeMinor: Long = 0,
    val avgMonthExpenseMinor: Long = 0,
    val avgDailyExpenseMinor: Long = 0,
    val monthlyIncome: List<Pair<String, Long>> = emptyList(),
    val monthlyExpense: List<Pair<String, Long>> = emptyList(),
    val categoryShares: List<FinanceCategoryShare> = emptyList(),
    val balanceSeries: List<Pair<String, Long>> = emptyList(),
    val isLoading: Boolean = true
) {
    val differenceMinor: Long get() = incomeMinor - expenseMinor
}

class FinanceStatsViewModel(private val container: AppContainer) : ViewModel() {

    private val period = MutableStateFlow(FinanceStatisticsPeriod.MONTH)
    private val customRange = MutableStateFlow<Pair<LocalDate, LocalDate>?>(null)

    val state: StateFlow<FinanceStatsUiState> = combine(
        combine(
            container.finance.observeTransactions(),
            container.finance.observeCategories(),
            container.finance.observeSettings(),
            container.finance.observeWallet()
        ) { transactions, categories, settings, wallet ->
            StatsBase(transactions, categories, settings?.currency ?: "RUB", wallet)
        },
        combine(period, customRange) { current, custom -> current to custom }
    ) { base, (current, custom) ->
        val today = FinancePeriod.today()
        val range = when (current) {
            FinanceStatisticsPeriod.CUSTOM -> {
                val (from, to) = custom ?: (today.withDayOfMonth(1) to today)
                FinancePeriod.startOfDay(from)..FinancePeriod.startOfDay(to)
            }
            else -> FinancePeriod.range(current, today)
        }
        val previous = FinancePeriod.previousRange(current, today)

        val inPeriod = base.transactions.filter { it.date in range }
        val income = inPeriod.filter { it.type == FinanceTransactionType.INCOME.key }
            .sumOf { it.amountMinor }
        val expense = inPeriod.filter { it.type == FinanceTransactionType.EXPENSE.key }
            .sumOf { it.amountMinor }

        val previousTransactions = previous?.let { bounds ->
            base.transactions.filter { it.date in bounds }
        } ?: emptyList()
        val previousIncome = previousTransactions
            .filter { it.type == FinanceTransactionType.INCOME.key }.sumOf { it.amountMinor }
        val previousExpense = previousTransactions
            .filter { it.type == FinanceTransactionType.EXPENSE.key }.sumOf { it.amountMinor }

        val months = monthsOf(range)
        val monthlyIncome = months.map { month ->
            month.label to base.transactions
                .filter { it.type == FinanceTransactionType.INCOME.key && it.date in month.range }
                .sumOf { it.amountMinor }
        }
        val monthlyExpense = months.map { month ->
            month.label to base.transactions
                .filter { it.type == FinanceTransactionType.EXPENSE.key && it.date in month.range }
                .sumOf { it.amountMinor }
        }

        val expenseByCategory = inPeriod
            .filter { it.type == FinanceTransactionType.EXPENSE.key }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val names = base.categories.associate { it.id to it.name }
        val categoryShares = expenseByCategory
            .map { (categoryId, amount) ->
                FinanceCategoryShare(
                    categoryId = categoryId,
                    name = categoryId?.let { names[it] } ?: "Без категории",
                    amountMinor = amount,
                    share = if (expense > 0) amount.toFloat() / expense.toFloat() else 0f
                )
            }
            .sortedByDescending { it.amountMinor }

        val avgMonthCount = months.size.coerceAtLeast(1)
        val days = daysOf(range).coerceAtLeast(1)

        FinanceStatsUiState(
            period = current,
            from = FinancePeriod.toLocalDate(range.first),
            to = FinancePeriod.toLocalDate(range.last.coerceAtMost(Long.MAX_VALUE - 1)),
            currency = base.currency,
            incomeMinor = income,
            expenseMinor = expense,
            previousIncomeMinor = previousIncome,
            previousExpenseMinor = previousExpense,
            avgMonthIncomeMinor = income / avgMonthCount,
            avgMonthExpenseMinor = expense / avgMonthCount,
            avgDailyExpenseMinor = expense / days,
            monthlyIncome = monthlyIncome,
            monthlyExpense = monthlyExpense,
            categoryShares = categoryShares,
            balanceSeries = balanceSeries(base, months),
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceStatsUiState())

    fun setPeriod(value: FinanceStatisticsPeriod) {
        period.value = value
    }

    fun setCustomRange(from: LocalDate, to: LocalDate) {
        customRange.value = from to to
        period.value = FinanceStatisticsPeriod.CUSTOM
    }

    private data class StatsBase(
        val transactions: List<FinanceTransactionEntity>,
        val categories: List<FinanceExpenseCategoryEntity>,
        val currency: String,
        val wallet: com.sk.app.data.db.entity.FinanceWalletEntity?
    )

    private data class MonthBucket(val label: String, val range: LongRange)

    /** Месяцы, попадающие в период: для графиков и средних. */
    private fun monthsOf(range: LongRange): List<MonthBucket> {
        if (range.first == Long.MIN_VALUE || range.last == Long.MAX_VALUE) {
            // За всё время берём последние двенадцать месяцев.
            val last = YearMonth.from(FinancePeriod.today())
            return (11 downTo 0).map { offset ->
                val month = last.minusMonths(offset.toLong())
                MonthBucket(
                    FinancePeriod.monthShort(month),
                    FinancePeriod.monthStart(month)..FinancePeriod.monthEnd(month)
                )
            }
        }
        val start = FinancePeriod.toLocalDate(range.first)
        val end = FinancePeriod.toLocalDate(range.last)
        val result = mutableListOf<MonthBucket>()
        var month = YearMonth.from(start)
        val last = YearMonth.from(end)
        while (month <= last) {
            result += MonthBucket(
                FinancePeriod.monthShort(month),
                FinancePeriod.monthStart(month)..FinancePeriod.monthEnd(month)
            )
            month = month.plusMonths(1)
        }
        return result
    }

    private fun daysOf(range: LongRange): Int {
        if (range.first == Long.MIN_VALUE || range.last == Long.MAX_VALUE) return 30
        val start = FinancePeriod.toLocalDate(range.first)
        val end = FinancePeriod.toLocalDate(range.last)
        return (end.toEpochDay() - start.toEpochDay() + 1).toInt().coerceAtLeast(1)
    }

    /**
     * Изменение фактического баланса кошелька по месяцам.
     *
     * Баланс считается так же, как в кошельке: начальный баланс и все
     * операции до конца месяца.
     */
    private fun balanceSeries(base: StatsBase, months: List<MonthBucket>): List<Pair<String, Long>> {
        val initial = base.wallet?.initialBalanceMinor ?: 0L
        val initialDate = base.wallet?.initialBalanceDate ?: 0L
        return months.map { month ->
            val endOfMonth = month.range.last
            val sum = base.transactions
                .filter { it.date >= initialDate && it.date <= endOfMonth }
                .sumOf { item ->
                    when (item.type) {
                        FinanceTransactionType.INCOME.key -> item.amountMinor
                        FinanceTransactionType.EXPENSE.key -> -item.amountMinor
                        else -> item.amountMinor
                    }
                }
            month.label to (initial + sum)
        }
    }
}

// ----------------------------------------------------------- настройки

data class FinanceSettingsUiState(
    val currency: String = "RUB",
    val notificationsEnabled: Boolean = true,
    val remindDaysBefore: Int = 1,
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val sources: List<com.sk.app.data.db.entity.FinanceIncomeSourceEntity> = emptyList(),
    val transactionsCount: Int = 0,
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinanceSettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceSettingsUiState> = combine(
        combine(
            container.finance.observeSettings(),
            container.finance.observeCategories(),
            container.finance.observeIncomeSources(),
            container.finance.observeTransactions()
        ) { settings, categories, sources, transactions ->
            SettingsBase(settings, categories, sources, transactions.size)
        },
        message
    ) { base, note ->
        FinanceSettingsUiState(
            currency = base.settings?.currency ?: "RUB",
            notificationsEnabled = base.settings?.notificationsEnabled ?: true,
            remindDaysBefore = base.settings?.remindDaysBefore ?: 1,
            categories = base.categories,
            sources = base.sources,
            transactionsCount = base.transactionsCount,
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceSettingsUiState())

    private data class SettingsBase(
        val settings: com.sk.app.data.db.entity.FinanceSettingsEntity?,
        val categories: List<FinanceExpenseCategoryEntity>,
        val sources: List<com.sk.app.data.db.entity.FinanceIncomeSourceEntity>,
        val transactionsCount: Int
    )

    /**
     * Смена валюты.
     *
     * Суммы не конвертируются: пользователь должен понимать, что прежние
     * записи получат другую подпись.
     */
    fun setCurrency(code: String, confirmed: Boolean, onNeedConfirm: () -> Unit) {
        val current = state.value.currency
        if (current != code && state.value.transactionsCount > 0 && !confirmed) {
            onNeedConfirm()
            return
        }
        viewModelScope.launch {
            container.finance.setCurrency(code)
            message.value = "Валюта раздела изменена"
        }
    }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch {
            container.finance.setNotificationsEnabled(enabled)
            message.value = if (enabled) "Напоминания включены" else "Напоминания выключены"
        }
    }

    fun setRemindDays(days: Int) {
        viewModelScope.launch {
            container.finance.setRemindDaysBefore(days)
        }
    }

    fun addCategory(name: String) {
        viewModelScope.launch {
            runCatching { container.finance.addCategory(name) }
                .onSuccess { message.value = "Категория добавлена" }
                .onFailure { message.value = it.message ?: "Не удалось добавить категорию" }
        }
    }

    fun addSource(name: String) {
        viewModelScope.launch {
            runCatching { container.finance.addIncomeSource(name) }
                .onSuccess { message.value = "Источник добавлен" }
                .onFailure { message.value = it.message ?: "Не удалось добавить источник" }
        }
    }

    fun clearMessage() { message.value = null }

    /** Экспорт раздела в JSON-файл. */
    suspend fun exportTo(context: android.content.Context, uri: android.net.Uri): String =
        runCatching {
            val payload = container.financeTransfer.export()
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
            } ?: error("Не удалось открыть файл для записи")
            "Данные раздела сохранены"
        }.getOrElse { "Не удалось сохранить: ${it.message}" }

    /** Импорт раздела из JSON-файла. */
    suspend fun importFrom(context: android.content.Context, uri: android.net.Uri): String =
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("Не удалось открыть файл")
            val count = container.financeTransfer.import(raw)
            "Импортировано операций: $count"
        }.getOrElse { "Не удалось импортировать: ${it.message}" }
}

data class FinanceTransactionEditorUiState(
    val id: Long? = null,
    val type: String = FinanceTransactionType.EXPENSE.key,
    val amount: String = "",
    val date: LocalDate = FinancePeriod.today(),
    val createdAt: Long = 0,
    val categoryId: Long? = null,
    val incomeSourceId: Long? = null,
    val comment: String = "",
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val sources: List<com.sk.app.data.db.entity.FinanceIncomeSourceEntity> = emptyList(),
    val currency: String = "RUB",
    val origin: String = "manual",
    val originTitle: String = "",
    /** Источник кошелька, в котором лежат деньги операции. */
    val walletSourceName: String? = null,
    val isLoaded: Boolean = false,
    val message: String? = null
)

class FinanceTransactionEditorViewModel(
    private val container: AppContainer,
    private val transactionId: Long?
) : ViewModel() {

    private val state = MutableStateFlow(FinanceTransactionEditorUiState())

    val uiState = combine(
        state,
        container.finance.observeCategories(),
        container.finance.observeIncomeSources(),
        container.finance.observeSettings()
    ) { current, categories, sources, settings ->
        current.copy(
            categories = categories.filter { !it.isArchived },
            sources = sources.filter { !it.isArchived },
            currency = settings?.currency ?: "RUB"
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceTransactionEditorUiState())

    init {
        viewModelScope.launch {
            val existing = transactionId?.takeIf { it > 0 }?.let { container.finance.transaction(it) }
            if (existing != null) {
                state.value = state.value.copy(
                    id = existing.id,
                    type = existing.type,
                    amount = (existing.amountMinor / 100.0).toString().replace('.', ','),
                    date = FinancePeriod.toLocalDate(existing.date),
                    createdAt = existing.createdAt,
                    categoryId = existing.categoryId,
                    incomeSourceId = existing.incomeSourceId,
                    comment = existing.comment,
                    originTitle = com.sk.app.domain.FinanceTransactionOrigin
                        .fromKey(existing.origin).title,
                    origin = existing.origin,
                    walletSourceName = existing.walletSourceId?.let { sourceId ->
                        container.finance.walletSource(sourceId)?.name
                    },
                    isLoaded = true
                )
            } else {
                state.value = state.value.copy(isLoaded = true)
            }
        }
    }

    fun setType(value: String) = update { copy(type = value) }
    fun setAmount(value: String) = update { copy(amount = value) }
    fun setDate(value: LocalDate) = update { copy(date = value) }
    fun setCategory(value: Long?) = update { copy(categoryId = value) }
    fun setSource(value: Long?) = update { copy(incomeSourceId = value) }
    fun setComment(value: String) = update { copy(comment = value) }

    fun save(onSaved: () -> Unit) {
        val current = state.value
        val amount = FinanceMoney.parse(current.amount)
        if (amount == null || amount <= 0) {
            update { copy(message = "Сумма должна быть больше нуля") }
            return
        }
        viewModelScope.launch {
            val id = current.id
            if (id != null && id > 0) {
                container.finance.updateTransaction(
                    id = id,
                    amountMinor = amount,
                    date = current.date,
                    categoryId = current.categoryId,
                    incomeSourceId = current.incomeSourceId,
                    comment = current.comment
                )
            } else {
                container.finance.addExpense(
                    amountMinor = amount,
                    date = FinancePeriod.today(),
                    categoryId = current.categoryId,
                    comment = current.comment
                )
            }
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = state.value.id ?: return
        viewModelScope.launch {
            container.finance.deleteTransaction(id)
            onDeleted()
        }
    }

    private fun update(transform: FinanceTransactionEditorUiState.() -> FinanceTransactionEditorUiState) {
        state.value = state.value.transform()
    }
}
