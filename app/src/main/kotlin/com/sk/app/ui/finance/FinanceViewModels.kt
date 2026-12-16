package com.sk.app.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.data.db.entity.FinanceIncomeSourceEntity
import com.sk.app.data.db.entity.FinancePaymentInstanceEntity
import com.sk.app.data.db.entity.FinanceRecurringPaymentEntity
import com.sk.app.data.db.entity.FinanceSettingsEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.data.db.entity.FinanceWalletEntity
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePaymentPeriod
import com.sk.app.domain.FinancePaymentStatus
import com.sk.app.domain.FinancePaymentStatusResolver
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinancePeriodMode
import com.sk.app.domain.FinanceSortOrder
import com.sk.app.domain.FinanceTransactionOrigin
import com.sk.app.domain.FinanceTransactionType
import com.sk.app.domain.FinanceWalletSourceKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

// ------------------------------------------------------------ общие модели

/** Операция журнала в виде, пригодном для списка. */
data class FinanceTransactionUi(
    val id: Long,
    val type: String,
    val amountMinor: Long,
    val date: Long,
    val createdAt: Long,
    val categoryId: Long?,
    val categoryName: String?,
    val incomeSourceId: Long?,
    val incomeSourceName: String?,
    val walletSourceId: Long?,
    val walletSourceName: String?,
    val comment: String,
    val origin: String,
    val originTitle: String,
    val currency: String
) {
    val isIncome: Boolean get() = type == FinanceTransactionType.INCOME.key
    val isAdjustment: Boolean get() = type == FinanceTransactionType.ADJUSTMENT.key
}

/**
 * Источник кошелька в виде, пригодном для списка.
 *
 * Обычный кошелёк — тоже источник: его идентификатор пустой, а признак
 * [isDefault] отличает его от созданных пользователем.
 */
data class FinanceWalletSourceUi(
    val id: Long?,
    val name: String,
    val kind: String,
    val balanceMinor: Long,
    val isDefault: Boolean
) {
    val kindType: FinanceWalletSourceKind get() = FinanceWalletSourceKind.fromKey(kind)
}

/** Платёж в виде, пригодном для списка. */
data class FinancePaymentUi(
    val id: Long,
    val templateId: Long?,
    val name: String,
    val amountMinor: Long,
    val categoryId: Long?,
    val categoryName: String?,
    val dueDate: Long,
    val status: String,
    val paidAt: Long?,
    val comment: String
) {
    fun displayStatus(today: LocalDate = FinancePeriod.today()) =
        FinancePaymentStatusResolver.resolve(status, dueDate, today)
}

/** Выбранный период: месяц или год. */
data class FinanceSelection(
    val month: YearMonth = YearMonth.from(FinancePeriod.today()),
    val mode: FinancePeriodMode = FinancePeriodMode.MONTH
) {
    val title: String
        get() = when (mode) {
            FinancePeriodMode.MONTH -> FinancePeriod.monthTitle(month)
            FinancePeriodMode.YEAR -> month.year.toString()
        }

    /** Границы выбранного периода. */
    fun range(): LongRange = when (mode) {
        FinancePeriodMode.MONTH -> FinancePeriod.monthStart(month)..FinancePeriod.monthEnd(month)
        FinancePeriodMode.YEAR -> FinancePeriod.yearStart(month.year)..FinancePeriod.yearEnd(month.year)
    }
}

/** Данные раздела, общие для экранов. */
private data class FinanceData(
    val balance: Long = 0,
    val transactions: List<FinanceTransactionEntity> = emptyList(),
    val instances: List<FinancePaymentInstanceEntity> = emptyList(),
    val templates: List<FinanceRecurringPaymentEntity> = emptyList(),
    val settings: FinanceSettingsEntity? = null,
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val sources: List<FinanceIncomeSourceEntity> = emptyList(),
    val wallet: FinanceWalletEntity? = null,
    /** Названия источников кошелька по их идентификаторам. */
    val walletSourceNames: Map<Long, String> = emptyMap()
) {
    val currency: String get() = settings?.currency ?: "RUB"
    val categoryNames: Map<Long, String> get() = categories.associate { it.id to it.name }
    val sourceNames: Map<Long, String> get() = sources.associate { it.id to it.name }
}

/** Преобразование операции журнала в модель интерфейса. */
private fun FinanceTransactionEntity.toUi(
    categories: Map<Long, String>,
    sources: Map<Long, String>,
    currency: String,
    walletSources: Map<Long, String> = emptyMap()
): FinanceTransactionUi = FinanceTransactionUi(
    id = id,
    type = type,
    amountMinor = amountMinor,
    date = date,
    createdAt = createdAt,
    categoryId = categoryId,
    categoryName = categoryId?.let { categories[it] },
    incomeSourceId = incomeSourceId,
    incomeSourceName = incomeSourceId?.let { sources[it] },
    walletSourceId = walletSourceId,
    walletSourceName = walletSourceId?.let { walletSources[it] },
    comment = comment,
    origin = origin,
    originTitle = FinanceTransactionOrigin.fromKey(origin).title,
    currency = currency
)

// ------------------------------------------------------------- главная

data class FinanceHomeUiState(
    val balanceMinor: Long = 0,
    val currency: String = "RUB",
    val selection: FinanceSelection = FinanceSelection(),
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0,
    val unpaidTotalMinor: Long = 0,
    val unpaidCount: Int = 0,
    val upcoming: List<FinancePaymentUi> = emptyList(),
    val isLoading: Boolean = true
) {
    val differenceMinor: Long get() = incomeMinor - expenseMinor
}

class FinanceHomeViewModel(private val container: AppContainer) : ViewModel() {

    private val selection = MutableStateFlow(FinanceSelection())

    init {
        viewModelScope.launch {
            container.financePayments.ensureInstances(
                FinancePeriod.today().minusMonths(1),
                container.financePayments.horizonEnd()
            )
        }
    }

    private val data: StateFlow<FinanceData> = combine(
        container.finance.observeBalanceMinor(),
        container.finance.observeTransactions(),
        container.financePayments.observeInstances(),
        container.finance.observeSettings(),
        container.finance.observeCategories()
    ) { balance, transactions, instances, settings, categories ->
        FinanceData(
            balance = balance,
            transactions = transactions,
            instances = instances,
            settings = settings,
            categories = categories
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceData())

    val state: StateFlow<FinanceHomeUiState> = combine(data, selection) { current, chosen ->
        val range = chosen.range()
        val inPeriod = current.transactions.filter { it.date in range }
        val income = inPeriod.filter { it.type == FinanceTransactionType.INCOME.key }
            .sumOf { it.amountMinor }
        val expense = inPeriod.filter { it.type == FinanceTransactionType.EXPENSE.key }
            .sumOf { it.amountMinor }

        val unpaid = current.instances.filter {
            it.status == FinancePaymentStatus.PENDING.key && it.dueDate in range
        }
        val today = FinancePeriod.today()
        val upcoming = current.instances
            .filter { it.status == FinancePaymentStatus.PENDING.key }
            .sortedBy { it.dueDate }
            .filter { FinancePeriod.toLocalDate(it.dueDate) >= today }
            .take(4)
            .map { instance ->
                FinancePaymentUi(
                    id = instance.id,
                    templateId = instance.templateId,
                    name = instance.name,
                    amountMinor = instance.amountMinor,
                    categoryId = instance.categoryId,
                    categoryName = instance.categoryId?.let { current.categoryNames[it] },
                    dueDate = instance.dueDate,
                    status = instance.status,
                    paidAt = instance.paidAt,
                    comment = instance.comment
                )
            }

        FinanceHomeUiState(
            balanceMinor = current.balance,
            currency = current.currency,
            selection = chosen,
            incomeMinor = income,
            expenseMinor = expense,
            unpaidTotalMinor = unpaid.sumOf { it.amountMinor },
            unpaidCount = unpaid.size,
            upcoming = upcoming,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceHomeUiState())

    fun setMonth(month: YearMonth) {
        selection.value = selection.value.copy(month = month)
    }

    fun setMode(mode: FinancePeriodMode) {
        selection.value = selection.value.copy(mode = mode)
    }
}

// ------------------------------------------------------------- кошелёк

data class FinanceWalletUiState(
    val balanceMinor: Long = 0,
    val currency: String = "RUB",
    val initialBalanceMinor: Long = 0,
    val initialBalanceDate: Long = 0,
    val hasWallet: Boolean = false,
    val transactions: List<FinanceTransactionUi> = emptyList(),
    val sources: List<FinanceWalletSourceUi> = emptyList(),
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinanceWalletViewModel(private val container: AppContainer) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceWalletUiState> = combine(
        combine(
            container.finance.observeBalanceMinor(),
            container.finance.observeWallet(),
            container.finance.observeTransactions(),
            container.finance.observeSettings(),
            container.finance.observeCategories()
        ) { balance, wallet, transactions, settings, categories ->
            FinanceData(
                balance = balance,
                transactions = transactions,
                settings = settings,
                categories = categories,
                wallet = wallet
            )
        },
        combine(
            container.finance.observeIncomeSources(),
            container.finance.observeWalletSourceBalances()
        ) { incomeSources, walletSources -> incomeSources to walletSources },
        message
    ) { base, (incomeSources, walletSources), note ->
        val sourceNames = incomeSources.associate { it.id to it.name }
        val walletSourceNames = walletSources
            .mapNotNull { source -> source.id?.let { id -> id to source.name } }
            .toMap()
        FinanceWalletUiState(
            balanceMinor = base.balance,
            currency = base.currency,
            initialBalanceMinor = base.wallet?.initialBalanceMinor ?: 0L,
            initialBalanceDate = base.wallet?.initialBalanceDate ?: 0L,
            hasWallet = base.wallet != null,
            transactions = base.transactions.take(200).map {
                it.toUi(base.categoryNames, sourceNames, base.currency, walletSourceNames)
            },
            sources = walletSources.map {
                FinanceWalletSourceUi(
                    id = it.id,
                    name = it.name,
                    kind = it.kind,
                    balanceMinor = it.balanceMinor,
                    isDefault = it.isDefault
                )
            },
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceWalletUiState())

    /** Установка начального баланса — с датой, чтобы старые операции не считались дважды. */
    fun setInitialBalance(amountMinor: Long, date: LocalDate) {
        viewModelScope.launch {
            container.finance.setInitialBalance(amountMinor, date)
            message.value = "Начальный баланс сохранён"
        }
    }

    /**
     * Пополнение кошелька или конкретного источника.
     *
     * [sourceId] = null — обычный кошелёк.
     */
    fun topUp(amountMinor: Long, date: LocalDate, comment: String, sourceId: Long? = null) {
        viewModelScope.launch {
            runCatching { container.finance.topUp(amountMinor, date, comment, sourceId) }
                .onSuccess { message.value = "Кошелёк пополнен" }
                .onFailure { message.value = it.message ?: "Не удалось пополнить кошелёк" }
        }
    }

    /** Списание из кошелька или из конкретного источника. */
    fun withdraw(amountMinor: Long, date: LocalDate, comment: String, sourceId: Long? = null) {
        viewModelScope.launch {
            runCatching { container.finance.withdraw(amountMinor, date, comment, sourceId) }
                .onSuccess { message.value = "Списание записано" }
                .onFailure { message.value = it.message ?: "Не удалось записать списание" }
        }
    }

    fun adjust(deltaMinor: Long, date: LocalDate, comment: String, sourceId: Long? = null) {
        viewModelScope.launch {
            container.finance.adjustBalance(deltaMinor, date, comment, sourceId)
            message.value = "Баланс скорректирован"
        }
    }

    /** Создание источника кошелька. */
    fun addSource(name: String, kind: FinanceWalletSourceKind) {
        viewModelScope.launch {
            runCatching { container.finance.addWalletSource(name, kind) }
                .onSuccess { message.value = "Источник «$name» создан" }
                .onFailure { message.value = it.message ?: "Не удалось создать источник" }
        }
    }

    /** Переименование источника и смена его вида. */
    fun updateSource(id: Long, name: String, kind: FinanceWalletSourceKind) {
        viewModelScope.launch {
            runCatching { container.finance.updateWalletSource(id, name, kind) }
                .onSuccess { message.value = "Источник обновлён" }
                .onFailure { message.value = it.message ?: "Не удалось обновить источник" }
        }
    }

    /** Удаление источника: его деньги переходят в обычный кошелёк. */
    fun deleteSource(id: Long, name: String) {
        viewModelScope.launch {
            runCatching { container.finance.deleteWalletSource(id) }
                .onSuccess { message.value = "Источник «$name» удалён, его сумма — в обычном кошельке" }
                .onFailure { message.value = it.message ?: "Не удалось удалить источник" }
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            container.finance.deleteTransaction(id)
            message.value = "Операция удалена, баланс пересчитан"
        }
    }

    fun clearMessage() {
        message.value = null
    }
}

// --------------------------------------------------------------- доходы

data class FinanceIncomeUiState(
    val selection: FinanceSelection = FinanceSelection(),
    val currency: String = "RUB",
    val dailyIncome: Map<Int, Long> = emptyMap(),
    val dailyExpense: Map<Int, Long> = emptyMap(),
    val monthTotalMinor: Long = 0,
    val selectedDay: Int? = null,
    val dayTotalMinor: Long = 0,
    val dayItems: List<FinanceTransactionUi> = emptyList(),
    val sources: List<FinanceIncomeSourceEntity> = emptyList(),
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinanceIncomeViewModel(private val container: AppContainer) : ViewModel() {

    private val selection = MutableStateFlow(FinanceSelection())
    private val selectedDay = MutableStateFlow<Int?>(null)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceIncomeUiState> = combine(
        combine(
            container.finance.observeTransactions(),
            container.finance.observeCategories(),
            container.finance.observeIncomeSources(),
            container.finance.observeSettings(),
            container.finance.observeWalletSourceBalances()
        ) { transactions, categories, sources, settings, walletSources ->
            FinanceData(
                transactions = transactions,
                settings = settings,
                categories = categories,
                sources = sources,
                walletSourceNames = walletSources
                    .mapNotNull { source -> source.id?.let { id -> id to source.name } }
                    .toMap()
            )
        },
        combine(selection, selectedDay) { current, day -> current to day },
        message
    ) { base, (current, day), note ->
        val month = current.month
        val start = FinancePeriod.monthStart(month)
        val end = FinancePeriod.monthEnd(month)
        val inMonth = base.transactions.filter { it.date in start..end }

        val daily = inMonth.groupBy { FinancePeriod.toLocalDate(it.date).dayOfMonth }
        val dailyIncome = daily.mapValues { (_, list) ->
            list.filter { it.type == FinanceTransactionType.INCOME.key }.sumOf { it.amountMinor }
        }.filterValues { it > 0 }
        val dailyExpense = daily.mapValues { (_, list) ->
            list.filter { it.type == FinanceTransactionType.EXPENSE.key }.sumOf { it.amountMinor }
        }.filterValues { it > 0 }

        val dayItems = day?.let { dayNumber ->
            inMonth.filter { FinancePeriod.toLocalDate(it.date).dayOfMonth == dayNumber }
                .sortedByDescending { it.createdAt }
                .map { it.toUi(base.categoryNames, base.sourceNames, base.currency, base.walletSourceNames) }
        } ?: emptyList()

        FinanceIncomeUiState(
            selection = current,
            currency = base.currency,
            dailyIncome = dailyIncome,
            dailyExpense = dailyExpense,
            monthTotalMinor = dailyIncome.values.sum(),
            selectedDay = day,
            dayTotalMinor = dayItems.filter { it.isIncome }.sumOf { it.amountMinor },
            dayItems = dayItems,
            sources = base.sources.filter { !it.isArchived },
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceIncomeUiState())

    fun setMonth(month: YearMonth) {
        selection.value = selection.value.copy(month = month)
        selectedDay.value = null
    }

    fun selectDay(day: Int?) {
        selectedDay.value = day
    }

    /**
     * Добавление дохода.
     *
     * Если такая же запись уже есть, она не создаётся второй раз: оба
     * способа внесения дохода могут работать одновременно.
     */
    fun addIncome(
        amountMinor: Long,
        date: LocalDate,
        sourceId: Long?,
        comment: String,
        onDone: (Long?) -> Unit
    ) {
        viewModelScope.launch {
            val similar = container.finance.findSimilar(
                type = FinanceTransactionType.INCOME,
                amountMinor = amountMinor,
                date = date,
                categoryId = null,
                incomeSourceId = sourceId,
                comment = comment
            )
            if (similar != null) {
                message.value = "Такой доход уже записан — повторно создавать не нужно"
                onDone(similar.id)
                return@launch
            }
            val id = container.finance.addIncome(amountMinor, date, sourceId, comment)
            message.value = "Доход добавлен"
            onDone(id)
        }
    }

    fun addSource(name: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = container.finance.addIncomeSource(name)
            onCreated(id)
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            container.finance.deleteTransaction(id)
            message.value = "Доход удалён, баланс пересчитан"
        }
    }

    fun clearMessage() {
        message.value = null
    }
}

// -------------------------------------------------------------- расходы

data class FinanceExpensesUiState(
    val currency: String = "RUB",
    val items: List<FinanceTransactionUi> = emptyList(),
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val selectedCategoryId: Long? = null,
    val query: String = "",
    val sort: FinanceSortOrder = FinanceSortOrder.DATE_DESC,
    val fromDate: LocalDate? = null,
    val toDate: LocalDate? = null,
    val totalMinor: Long = 0,
    val message: String? = null,
    val isLoading: Boolean = true
)

private data class Filters(
    val categoryId: Long?,
    val query: String,
    val sort: FinanceSortOrder,
    val from: LocalDate?,
    val to: LocalDate?
)

class FinanceExpensesViewModel(private val container: AppContainer) : ViewModel() {

    private val categoryId = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(FinanceSortOrder.DATE_DESC)
    private val fromDate = MutableStateFlow<LocalDate?>(null)
    private val toDate = MutableStateFlow<LocalDate?>(null)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceExpensesUiState> = combine(
        combine(
            container.finance.observeTransactions(),
            container.finance.observeCategories(),
            container.finance.observeSettings(),
            container.finance.observeWalletSourceBalances()
        ) { transactions, categories, settings, walletSources ->
            FinanceData(
                transactions = transactions,
                settings = settings,
                categories = categories,
                walletSourceNames = walletSources
                    .mapNotNull { source -> source.id?.let { id -> id to source.name } }
                    .toMap()
            )
        },
        combine(categoryId, query, sort, fromDate, toDate) { c, q, s, f, t ->
            Filters(c, q, s, f, t)
        },
        message
    ) { base, filters, note ->
        val needle = filters.query.trim().lowercase()

        val filtered = base.transactions.filter { item ->
            if (item.type != FinanceTransactionType.EXPENSE.key) return@filter false
            if (filters.categoryId != null && item.categoryId != filters.categoryId) return@filter false
            if (filters.from != null && item.date < FinancePeriod.startOfDay(filters.from)) return@filter false
            if (filters.to != null && item.date > FinancePeriod.startOfDay(filters.to)) return@filter false
            if (needle.isNotEmpty()) {
                val haystack = buildString {
                    append(item.comment.lowercase())
                    append(' ')
                    append(base.categoryNames[item.categoryId]?.lowercase().orEmpty())
                    append(' ')
                    append(item.origin.lowercase())
                }
                if (!haystack.contains(needle)) return@filter false
            }
            true
        }

        val sorted = when (filters.sort) {
            FinanceSortOrder.DATE_DESC -> filtered.sortedByDescending { it.date }
            FinanceSortOrder.DATE_ASC -> filtered.sortedWith(compareBy({ it.date }, { -it.createdAt }))
            FinanceSortOrder.AMOUNT_DESC -> filtered.sortedByDescending { it.amountMinor }
            FinanceSortOrder.AMOUNT_ASC -> filtered.sortedBy { it.amountMinor }
        }

        FinanceExpensesUiState(
            currency = base.currency,
            items = sorted.map {
                it.toUi(base.categoryNames, base.sourceNames, base.currency, base.walletSourceNames)
            },
            categories = base.categories.filter { !it.isArchived },
            selectedCategoryId = filters.categoryId,
            query = filters.query,
            sort = filters.sort,
            fromDate = filters.from,
            toDate = filters.to,
            totalMinor = filtered.sumOf { it.amountMinor },
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceExpensesUiState())

    fun setCategory(id: Long?) { categoryId.value = id }
    fun setQuery(value: String) { query.value = value }
    fun setSort(value: FinanceSortOrder) { sort.value = value }
    fun setFromDate(value: LocalDate?) { fromDate.value = value }
    fun setToDate(value: LocalDate?) { toDate.value = value }

    fun resetFilters() {
        categoryId.value = null
        query.value = ""
        fromDate.value = null
        toDate.value = null
    }

    fun addExpense(
        amountMinor: Long,
        date: LocalDate,
        categoryId: Long?,
        comment: String,
        onDone: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val id = container.finance.addExpense(amountMinor, date, categoryId, comment)
            message.value = "Расход добавлен"
            onDone(id)
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            container.finance.deleteTransaction(id)
            message.value = "Расход удалён, сумма вернулась в кошелёк"
        }
    }

    fun clearMessage() { message.value = null }
}

// ----------------------------------------------------------- категории

data class FinanceCategoryUiState(
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val usage: Map<Long, Int> = emptyMap(),
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinanceCategoryViewModel(private val container: AppContainer) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<FinanceCategoryUiState> = combine(
        container.finance.observeCategories(),
        container.finance.observeTransactions(),
        message
    ) { categories, transactions, note ->
        val usage = transactions
            .filter { it.type == FinanceTransactionType.EXPENSE.key && it.categoryId != null }
            .groupingBy { it.categoryId!! }
            .eachCount()
        FinanceCategoryUiState(
            categories = categories,
            usage = usage,
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceCategoryUiState())

    fun add(name: String, iconKey: String, colorArgb: Long) {
        viewModelScope.launch {
            runCatching { container.finance.addCategory(name, iconKey, colorArgb) }
                .onSuccess { message.value = "Категория добавлена" }
                .onFailure { message.value = it.message ?: "Не удалось добавить категорию" }
        }
    }

    fun rename(category: FinanceExpenseCategoryEntity, name: String) {
        viewModelScope.launch {
            container.finance.updateCategory(category.copy(name = name))
        }
    }

    fun changeIcon(category: FinanceExpenseCategoryEntity, iconKey: String, colorArgb: Long) {
        viewModelScope.launch {
            container.finance.updateCategory(category.copy(iconKey = iconKey, colorArgb = colorArgb))
        }
    }

    fun archive(category: FinanceExpenseCategoryEntity, archived: Boolean) {
        viewModelScope.launch {
            container.finance.archiveCategory(category.id, archived)
        }
    }

    /** Удаление категории: операции переносятся в другую категорию или остаются без неё. */
    fun delete(category: FinanceExpenseCategoryEntity, moveTo: Long?) {
        viewModelScope.launch {
            container.finance.deleteCategory(category.id, moveTo)
            message.value = if (moveTo != null) {
                "Категория удалена, операции перенесены"
            } else {
                "Категория удалена, операции остались без категории"
            }
        }
    }

    fun clearMessage() { message.value = null }
}

// -------------------------------------------------- обязательные платежи

data class FinancePaymentsUiState(
    val selection: FinanceSelection = FinanceSelection(),
    val currency: String = "RUB",
    val instances: List<FinancePaymentUi> = emptyList(),
    val templates: List<FinanceRecurringPaymentEntity> = emptyList(),
    val totalMinor: Long = 0,
    val remainingMinor: Long = 0,
    val message: String? = null,
    val isLoading: Boolean = true
)

class FinancePaymentsViewModel(private val container: AppContainer) : ViewModel() {

    private val selection = MutableStateFlow(FinanceSelection())
    private val message = MutableStateFlow<String?>(null)

    init {
        refresh()
    }

    val state: StateFlow<FinancePaymentsUiState> = combine(
        combine(
            container.financePayments.observeInstances(),
            container.financePayments.observeTemplates(),
            container.finance.observeCategories(),
            container.finance.observeSettings()
        ) { instances, templates, categories, settings ->
            FinanceData(
                instances = instances,
                templates = templates,
                categories = categories,
                settings = settings
            )
        },
        combine(selection, message) { current, note -> current to note }
    ) { base, (current, note) ->
        val range = current.range()
        val inPeriod = base.instances.filter { it.dueDate in range }
        FinancePaymentsUiState(
            selection = current,
            currency = base.currency,
            instances = inPeriod.map { instance ->
                FinancePaymentUi(
                    id = instance.id,
                    templateId = instance.templateId,
                    name = instance.name,
                    amountMinor = instance.amountMinor,
                    categoryId = instance.categoryId,
                    categoryName = instance.categoryId?.let { base.categoryNames[it] },
                    dueDate = instance.dueDate,
                    status = instance.status,
                    paidAt = instance.paidAt,
                    comment = instance.comment
                )
            }.sortedBy { it.dueDate },
            templates = base.templates,
            totalMinor = inPeriod.sumOf { it.amountMinor },
            remainingMinor = inPeriod
                .filter { it.status == FinancePaymentStatus.PENDING.key }
                .sumOf { it.amountMinor },
            message = note,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinancePaymentsUiState())

    fun setMonth(month: YearMonth) {
        selection.value = selection.value.copy(month = month)
    }

    /** Догоняет пропущенные платежи: генерация без дублей. */
    fun refresh() {
        viewModelScope.launch {
            val created = container.financePayments.ensureInstances(
                FinancePeriod.today().minusMonths(1),
                container.financePayments.horizonEnd()
            )
            message.value = if (created > 0) "Создано новых платежей: $created" else null
        }
    }

    fun markPaid(id: Long) {
        viewModelScope.launch {
            container.financePayments.markPaid(id)
            message.value = "Платёж оплачен, расход записан"
        }
    }

    fun unmarkPaid(id: Long) {
        viewModelScope.launch {
            container.financePayments.unmarkPaid(id)
            message.value = "Оплата отменена, баланс восстановлен"
        }
    }

    fun skip(id: Long) {
        viewModelScope.launch {
            container.financePayments.skip(id)
            message.value = "Платёж пропущен"
        }
    }

    fun updateDueDate(id: Long, date: LocalDate) {
        viewModelScope.launch {
            runCatching { container.financePayments.updateInstanceDate(id, date) }
                .onFailure { message.value = "Проверьте дату. На этот день уже может быть назначен платёж." }
        }
    }

    fun updateAmount(id: Long, amountMinor: Long) {
        viewModelScope.launch {
            container.financePayments.updateInstanceAmount(id, amountMinor)
            message.value = "Сумма платежа изменена"
        }
    }

    fun clearMessage() { message.value = null }
}

/** Редактор обязательного платежа. */
data class FinancePaymentEditorUiState(
    val id: Long? = null,
    val name: String = "",
    val amount: String = "",
    val categoryId: Long? = null,
    val categories: List<FinanceExpenseCategoryEntity> = emptyList(),
    val startDate: LocalDate = FinancePeriod.today(),
    val dayOfMonth: Int = FinancePeriod.today().dayOfMonth,
    val dayOfWeek: Int = FinancePeriod.today().dayOfWeek.value,
    val period: FinancePaymentPeriod = FinancePaymentPeriod.MONTHLY,
    val comment: String = "",
    val remindDaysBefore: Int = 1,
    val remindEnabled: Boolean = false,
    val isLoaded: Boolean = false,
    val message: String? = null
)

class FinancePaymentEditorViewModel(
    private val container: AppContainer,
    private val templateId: Long?
) : ViewModel() {

    private val state = MutableStateFlow(FinancePaymentEditorUiState())

    val uiState = combine(
        state,
        container.finance.observeCategories()
    ) { current, categories ->
        current.copy(categories = categories.filter { !it.isArchived })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinancePaymentEditorUiState())

    init {
        viewModelScope.launch {
            val existing = templateId?.takeIf { it > 0 }?.let { container.financePayments.template(it) }
            if (existing != null) {
                state.value = state.value.copy(
                    id = existing.id,
                    name = existing.name,
                    amount = (existing.amountMinor / 100.0).toString().replace('.', ','),
                    categoryId = existing.categoryId,
                    startDate = FinancePeriod.toLocalDate(existing.startDate),
                    dayOfMonth = existing.dayOfMonth,
                    dayOfWeek = existing.dayOfWeek,
                    period = FinancePaymentPeriod.fromKey(existing.period),
                    comment = existing.comment,
                    remindDaysBefore = existing.remindDaysBefore,
                    remindEnabled = existing.remindEnabled,
                    isLoaded = true
                )
            } else {
                state.value = state.value.copy(isLoaded = true)
            }
        }
    }

    fun setName(value: String) = update { copy(name = value) }
    fun setAmount(value: String) = update { copy(amount = value) }
    fun setCategory(value: Long?) = update { copy(categoryId = value) }
    fun setStartDate(value: LocalDate) = update { copy(startDate = value) }
    fun setDayOfMonth(value: Int) = update { copy(dayOfMonth = value.coerceIn(1, 31)) }
    fun setDayOfWeek(value: Int) = update { copy(dayOfWeek = value.coerceIn(1, 7)) }
    fun setPeriod(value: FinancePaymentPeriod) = update { copy(period = value) }
    fun setComment(value: String) = update { copy(comment = value) }
    fun setRemindDays(value: Int) = update { copy(remindDaysBefore = value.coerceIn(0, 30)) }
    fun setRemindEnabled(value: Boolean) = update { copy(remindEnabled = value) }

    fun save(onSaved: () -> Unit) {
        val current = state.value
        val amount = FinanceMoney.parse(current.amount)
        if (current.name.isBlank()) {
            update { copy(message = "Укажите название платежа") }
            return
        }
        if (amount == null || amount <= 0) {
            update { copy(message = "Сумма должна быть больше нуля") }
            return
        }
        viewModelScope.launch {
            container.financePayments.saveTemplate(
                id = current.id,
                name = current.name,
                amountMinor = amount,
                categoryId = current.categoryId,
                startDate = current.startDate,
                dayOfMonth = current.dayOfMonth,
                dayOfWeek = current.dayOfWeek,
                period = current.period,
                comment = current.comment,
                remindDaysBefore = current.remindDaysBefore,
                remindEnabled = current.remindEnabled
            )
            onSaved()
        }
    }

    fun deleteTemplate(done: () -> Unit) {
        val id = state.value.id ?: return
        viewModelScope.launch {
            container.financePayments.deleteTemplate(id)
            done()
        }
    }

    fun pause() {
        val id = state.value.id ?: return
        viewModelScope.launch { container.financePayments.pauseTemplate(id) }
    }

    fun resume() {
        val id = state.value.id ?: return
        viewModelScope.launch { container.financePayments.resumeTemplate(id) }
    }

    fun stop() {
        val id = state.value.id ?: return
        viewModelScope.launch { container.financePayments.stopTemplate(id) }
    }

    private fun update(transform: FinancePaymentEditorUiState.() -> FinancePaymentEditorUiState) {
        state.value = state.value.transform()
    }
}
