package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.data.db.entity.FinanceIncomeSourceEntity
import com.sk.app.data.db.entity.FinanceSettingsEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.data.db.entity.FinanceWalletEntity
import com.sk.app.data.db.entity.FinanceWalletSourceEntity
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceTransactionOrigin
import com.sk.app.domain.FinanceTransactionType
import com.sk.app.domain.FinanceWalletSourceKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/**
 * Раздел «Финансы»: кошелёк, журнал операций и справочники.
 *
 * Единый журнал — единственный источник правды. Кошелёк, доходы, расходы
 * и статистика читают одни и те же строки, поэтому сумма в одном экране
 * не может разойтись с суммой в другом.
 */
class FinanceRepository(private val db: SkDatabase) {

    private val dao = db.financeDao()

    // ---------------------------------------------------------------- кошелёк

    fun observeWallet(): Flow<FinanceWalletEntity?> = dao.observeWallet()

    fun observeBalanceMinor(): Flow<Long> = dao.observeBalanceMinor()

    suspend fun balanceMinor(): Long = dao.balanceMinor()

    suspend fun wallet(): FinanceWalletEntity? = dao.wallet()

    /**
     * Установка начального баланса.
     *
     * Дата запоминается, чтобы операции, случившиеся раньше, не попали в
     * кошелёк повторно: к этой дате средства уже учтены.
     */
    suspend fun setInitialBalance(amountMinor: Long, date: LocalDate) {
        val now = System.currentTimeMillis()
        val existing = dao.wallet()
        dao.insertWallet(
            FinanceWalletEntity(
                id = FinanceWalletEntity.ID,
                initialBalanceMinor = amountMinor,
                initialBalanceDate = FinancePeriod.startOfDay(date),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    /**
     * Ручное пополнение кошелька.
     *
     * Пополнение — это полноценная операция журнала: баланс меняется и
     * появляется в истории, а не «правится» в обход неё.
     *
     * [walletSourceId] задаёт, в какой источник попадают деньги. null —
     * обычный кошелёк.
     */
    suspend fun topUp(
        amountMinor: Long,
        date: LocalDate,
        comment: String = "",
        walletSourceId: Long? = null
    ): Long {
        require(amountMinor > 0) { "Сумма пополнения должна быть больше нуля" }
        return addIncome(
            amountMinor = amountMinor,
            date = date,
            comment = comment,
            origin = FinanceTransactionOrigin.MANUAL,
            walletSourceId = walletSourceId
        )
    }

    /** Ручное списание из кошелька — тоже операция журнала. */
    suspend fun withdraw(
        amountMinor: Long,
        date: LocalDate,
        comment: String = "",
        walletSourceId: Long? = null
    ): Long {
        require(amountMinor > 0) { "Сумма списания должна быть больше нуля" }
        return addExpense(
            amountMinor = amountMinor,
            date = date,
            comment = comment,
            origin = FinanceTransactionOrigin.MANUAL,
            walletSourceId = walletSourceId
        )
    }

    /**
     * Корректировка баланса.
     *
     * Корректировка меняет баланс, но доходом не считается: в статистику
     * доходов она не попадает.
     */
    suspend fun adjustBalance(
        deltaMinor: Long,
        date: LocalDate,
        comment: String = "",
        walletSourceId: Long? = null
    ) {
        if (deltaMinor == 0L) return
        val now = System.currentTimeMillis()
        dao.insert(
            FinanceTransactionEntity(
                type = FinanceTransactionType.ADJUSTMENT.key,
                amountMinor = deltaMinor,
                date = FinancePeriod.startOfDay(date),
                walletSourceId = walletSourceId,
                comment = comment,
                origin = FinanceTransactionOrigin.MANUAL.key,
                currency = currentCurrency(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    // -------------------------------------------------------------- операции

    fun observeTransactions(): Flow<List<FinanceTransactionEntity>> = dao.observeAll()

    fun observeTransactionsBetween(from: Long, to: Long): Flow<List<FinanceTransactionEntity>> =
        dao.observeBetween(from, to)

    suspend fun transactionsBetween(from: Long, to: Long): List<FinanceTransactionEntity> =
        dao.between(from, to)

    suspend fun allTransactions(): List<FinanceTransactionEntity> = dao.all()

    fun observeTransaction(id: Long): Flow<FinanceTransactionEntity?> = dao.observeById(id)

    suspend fun transaction(id: Long): FinanceTransactionEntity? = dao.byId(id)

    /** Добавление дохода. */
    suspend fun addIncome(
        amountMinor: Long,
        date: LocalDate,
        incomeSourceId: Long? = null,
        comment: String = "",
        origin: FinanceTransactionOrigin = FinanceTransactionOrigin.MANUAL,
        originId: String? = null,
        walletSourceId: Long? = null
    ): Long {
        require(amountMinor > 0) { "Сумма дохода должна быть больше нуля" }
        val now = System.currentTimeMillis()
        return dao.insert(
            FinanceTransactionEntity(
                type = FinanceTransactionType.INCOME.key,
                amountMinor = amountMinor,
                date = FinancePeriod.startOfDay(date),
                incomeSourceId = incomeSourceId,
                walletSourceId = walletSourceId,
                comment = comment.trim(),
                origin = origin.key,
                originId = originId,
                currency = currentCurrency(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    /** Добавление расхода. */
    suspend fun addExpense(
        amountMinor: Long,
        date: LocalDate,
        categoryId: Long? = null,
        comment: String = "",
        origin: FinanceTransactionOrigin = FinanceTransactionOrigin.MANUAL,
        originId: String? = null,
        walletSourceId: Long? = null
    ): Long {
        require(amountMinor > 0) { "Сумма расхода должна быть больше нуля" }
        val now = System.currentTimeMillis()
        return dao.insert(
            FinanceTransactionEntity(
                type = FinanceTransactionType.EXPENSE.key,
                amountMinor = amountMinor,
                date = FinancePeriod.startOfDay(date),
                categoryId = categoryId,
                walletSourceId = walletSourceId,
                comment = comment.trim(),
                origin = origin.key,
                originId = originId,
                currency = currentCurrency(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    /** Правка операции: суммы, даты и содержимого. Баланс пересчитывается сам. */
    suspend fun updateTransaction(
        id: Long,
        amountMinor: Long,
        date: LocalDate,
        categoryId: Long?,
        incomeSourceId: Long?,
        comment: String
    ) = db.withTransaction {
        require(amountMinor > 0) { "Сумма должна быть больше нуля" }
        val existing = dao.byId(id) ?: return@withTransaction
        if (existing.origin == "payment") {
            existing.originId?.substringAfter("payment:")?.toLongOrNull()?.let { paymentId ->
                db.financePaymentDao().instance(paymentId)?.let {
                    db.financePaymentDao().updateInstance(it.copy(amountMinor = amountMinor, updatedAt = System.currentTimeMillis()))
                }
            }
        }
        val now = System.currentTimeMillis()
        dao.update(
            existing.copy(
                amountMinor = amountMinor,
                date = FinancePeriod.startOfDay(date),
                categoryId = categoryId,
                incomeSourceId = incomeSourceId,
                comment = comment.trim(),
                updatedAt = now
            )
        )
    }

    /**
     * Удаление операции.
     *
     * Доход отменяется, расход возвращает сумму в кошелёк: баланс считается
     * из журнала, поэтому отдельного пересчёта не требуется.
     *
     * Если операция была создана из покупки кухни, отметка «Учтено в
     * финансах» у позиции списка снимается.
     */
    suspend fun deleteTransaction(id: Long) = db.withTransaction {
        val existing = dao.byId(id)
        if (existing != null && existing.origin == FinanceTransactionOrigin.KITCHEN.key) {
            val parts = existing.originId?.split(":")
            if (parts != null && parts.size == 3 && parts[0] == "kitchen") {
                parts[2].toLongOrNull()?.let { itemId ->
                    db.shoppingDao().setFinanceTransaction(itemId, null)
                }
            }
        }
        if (existing?.origin == "payment") {
            existing.originId?.substringAfter("payment:")?.toLongOrNull()?.let { paymentId ->
                db.financePaymentDao().instance(paymentId)?.let {
                    db.financePaymentDao().updateInstance(it.copy(status = "pending", paidAt = null, updatedAt = System.currentTimeMillis()))
                }
            }
        }
        dao.delete(id)
    }

    /** Категория расхода по названию. */
    suspend fun categoryIdByName(name: String): Long? =
        dao.categories().firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.id

    /** Операция, созданная из указанного источника. */
    suspend fun transactionByOrigin(origin: FinanceTransactionOrigin, originId: String): FinanceTransactionEntity? =
        dao.byOrigin(origin.key, originId)

    /**
     * Проверка на совпадение: тот же тип, дата, сумма и содержимое.
     *
     * Нужна, чтобы «общий доход за месяц» и доход по календарю не создавали
     * одну и ту же операцию дважды.
     */
    suspend fun findSimilar(
        type: FinanceTransactionType,
        amountMinor: Long,
        date: LocalDate,
        categoryId: Long?,
        incomeSourceId: Long?,
        comment: String
    ): FinanceTransactionEntity? {
        val dayStart = FinancePeriod.startOfDay(date)
        val dayEnd = FinancePeriod.toMillis(date.plusDays(1)) - 1
        return dao.between(dayStart, dayEnd).firstOrNull { item ->
            item.type == type.key &&
                item.amountMinor == amountMinor &&
                item.categoryId == categoryId &&
                item.incomeSourceId == incomeSourceId &&
                item.comment.equals(comment.trim(), ignoreCase = true)
        }
    }

    // ------------------------------------------------------------ категории

    fun observeCategories(): Flow<List<FinanceExpenseCategoryEntity>> = dao.observeCategories()

    suspend fun categories(): List<FinanceExpenseCategoryEntity> = dao.categories()

    suspend fun category(id: Long): FinanceExpenseCategoryEntity? = dao.category(id)

    suspend fun addCategory(
        name: String,
        iconKey: String = "receipt",
        colorArgb: Long = 0,
        isBuiltIn: Boolean = false
    ): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Название категории не может быть пустым" }
        val now = System.currentTimeMillis()
        val order = dao.categories().count { !it.isArchived }
        return dao.insertCategory(
            FinanceExpenseCategoryEntity(
                name = trimmed,
                iconKey = iconKey,
                colorArgb = colorArgb,
                isBuiltIn = isBuiltIn,
                sortOrder = order,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateCategory(category: FinanceExpenseCategoryEntity) {
        dao.updateCategory(category.copy(name = category.name.trim(), updatedAt = System.currentTimeMillis()))
    }

    /** Архивирование: категория скрыта из списков, но её операции остаются. */
    suspend fun archiveCategory(id: Long, archived: Boolean) {
        val category = dao.category(id) ?: return
        dao.updateCategory(category.copy(isArchived = archived, updatedAt = System.currentTimeMillis()))
    }

    /**
     * Удаление категории.
     *
     * Если [moveTo] задан, операции переносятся в другую категорию, иначе у
     * них просто пропадает ссылка на категорию. Финансовые операции при этом
     * не удаляются.
     */
    suspend fun deleteCategory(id: Long, moveTo: Long? = null) = db.withTransaction {
        val now = System.currentTimeMillis()
        dao.moveCategoryTransactions(id, moveTo, now)
        dao.deleteCategory(id)
    }

    suspend fun categoryUsage(id: Long): Int = dao.transactionCountInCategory(id)

    /** Встроенные категории создаются один раз и не дублируются. */
    suspend fun seedCategoriesIfEmpty() {
        if (db.openHelper.writableDatabase.query("SELECT 1 FROM sqlite_master WHERE name='sync_session'").use { it.moveToFirst() } &&
            db.openHelper.writableDatabase.query("SELECT 1 FROM sync_session").use { it.moveToFirst() }) return
        if (dao.categories().any { it.isBuiltIn }) return
        val now = System.currentTimeMillis()
        BuiltInFinanceCategories.all.forEachIndexed { index, spec ->
            dao.insertCategory(
                FinanceExpenseCategoryEntity(
                    name = spec.name,
                    iconKey = spec.iconKey,
                    colorArgb = spec.colorArgb,
                    isBuiltIn = true,
                    sortOrder = index,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    // --------------------------------------------------- источники доходов

    fun observeIncomeSources(): Flow<List<FinanceIncomeSourceEntity>> = dao.observeIncomeSources()

    suspend fun incomeSources(): List<FinanceIncomeSourceEntity> = dao.incomeSources()

    suspend fun addIncomeSource(name: String): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Название источника не может быть пустым" }
        val now = System.currentTimeMillis()
        return dao.insertIncomeSource(
            FinanceIncomeSourceEntity(
                name = trimmed,
                sortOrder = dao.incomeSources().size,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateIncomeSource(source: FinanceIncomeSourceEntity) {
        dao.updateIncomeSource(source.copy(name = source.name.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteIncomeSource(id: Long) = dao.deleteIncomeSource(id)

    suspend fun incomeSourceUsage(id: Long): Int = dao.transactionCountInSource(id)

    // --------------------------------------------------- источники кошелька

    fun observeWalletSources(): Flow<List<FinanceWalletSourceEntity>> = dao.observeWalletSources()

    suspend fun walletSources(): List<FinanceWalletSourceEntity> = dao.walletSources()

    suspend fun walletSource(id: Long): FinanceWalletSourceEntity? = dao.walletSource(id)

    /**
     * Создание источника кошелька: наличные, карта, электронный кошелёк, банк.
     *
     * Название уникально: два источника с одинаковым названием только путают.
     */
    suspend fun addWalletSource(name: String, kind: FinanceWalletSourceKind): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Название источника не может быть пустым" }
        val now = System.currentTimeMillis()
        val id = dao.insertWalletSource(
            FinanceWalletSourceEntity(
                name = trimmed,
                kind = kind.key,
                sortOrder = dao.walletSources().size,
                createdAt = now,
                updatedAt = now
            )
        )
        if (id == -1L) throw IllegalArgumentException("Источник «$trimmed» уже есть")
        return id
    }

    suspend fun updateWalletSource(id: Long, name: String, kind: FinanceWalletSourceKind) {
        val source = dao.walletSource(id) ?: return
        dao.updateWalletSource(
            source.copy(
                name = name.trim(),
                kind = kind.key,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Удаление источника.
     *
     * Деньги не исчезают: операции источника переходят в обычный кошелёк,
     * поэтому общая сумма и сумма источников остаются прежними.
     */
    suspend fun deleteWalletSource(id: Long) = db.withTransaction {
        val now = System.currentTimeMillis()
        dao.moveWalletSourceTransactions(id, now)
        dao.deleteWalletSource(id)
    }

    /**
     * Балансы источников кошелька.
     *
     * Первый в списке — обычный кошелёк: средства «в общем», без отдельного
     * источника. Остальные — созданные пользователем источники. Сумма всех
     * источников равна балансу кошелька.
     */
    fun observeWalletSourceBalances(): Flow<List<FinanceWalletSourceBalance>> =
        combine(
            dao.observeWalletSources(),
            dao.observeWalletSourceSums(),
            dao.observeWallet()
        ) { sources, sums, wallet ->
            val bySource = sums.associateBy { it.sourceId }
            val ordinary = FinanceWalletSourceBalance(
                id = null,
                name = ORDINARY_WALLET_NAME,
                kind = FinanceWalletSourceKind.OTHER.key,
                balanceMinor = (wallet?.initialBalanceMinor ?: 0L) +
                    (bySource[null]?.totalMinor ?: 0L),
                isDefault = true
            )
            val rest = sources.map { source ->
                FinanceWalletSourceBalance(
                    id = source.id,
                    name = source.name,
                    kind = source.kind,
                    balanceMinor = bySource[source.id]?.totalMinor ?: 0L,
                    isDefault = false
                )
            }
            listOf(ordinary) + rest
        }

    // ------------------------------------------------------------ настройки

    fun observeSettings(): Flow<FinanceSettingsEntity?> = dao.observeSettings()

    suspend fun settings(): FinanceSettingsEntity =
        dao.settings() ?: FinanceSettingsEntity(createdAt = System.currentTimeMillis())

    suspend fun setCurrency(code: String) {
        val now = System.currentTimeMillis()
        val current = dao.settings() ?: FinanceSettingsEntity(createdAt = now)
        dao.insertSettings(current.copy(currency = code.trim().uppercase(), updatedAt = now))
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        val now = System.currentTimeMillis()
        val current = dao.settings() ?: FinanceSettingsEntity(createdAt = now)
        dao.insertSettings(current.copy(notificationsEnabled = enabled, updatedAt = now))
    }

    suspend fun setRemindDaysBefore(days: Int) {
        val now = System.currentTimeMillis()
        val current = dao.settings() ?: FinanceSettingsEntity(createdAt = now)
        dao.insertSettings(current.copy(remindDaysBefore = days.coerceIn(0, 30), updatedAt = now))
    }

    /** Основная валюта раздела. */
    suspend fun currentCurrency(): String = settings().currency

    companion object {
        /** Ключ операции для оплаченного обязательного платежа. */
        fun paymentOriginId(instanceId: Long): String = "payment:$instanceId"

        /** Ключ операции для покупки из списка покупок. */
        fun kitchenOriginId(listId: Long, itemId: Long): String = "kitchen:$listId:$itemId"
    }
}

/**
 * Источник кошелька вместе с балансом.
 *
 * Обычный кошелёк — тоже источник: средства «в общем», без отдельной
 * карточки. Его идентификатор пустой, поэтому в журнале это операции без
 * ссылки на источник.
 */
data class FinanceWalletSourceBalance(
    val id: Long?,
    val name: String,
    val kind: String,
    val balanceMinor: Long,
    val isDefault: Boolean
) {
    val kindType: FinanceWalletSourceKind get() = FinanceWalletSourceKind.fromKey(kind)
}

/** Название обычного кошелька в списке источников. */
const val ORDINARY_WALLET_NAME = "Обычный кошелёк"

/** Встроенные категории расходов. */
object BuiltInFinanceCategories {
    data class Spec(val name: String, val iconKey: String, val colorArgb: Long)

    val all = listOf(
        Spec("Продукты", "grocery", 0xFF2E9E6B),
        Spec("Транспорт", "transport", 0xFF3F7FD1),
        Spec("Развлечения", "entertainment", 0xFF7A5AF8),
        Spec("Здоровье", "health", 0xFFE05263),
        Spec("Покупки", "shopping", 0xFFE07B39),
        Spec("Жильё", "housing", 0xFF859477),
        Spec("Кафе", "cafe", 0xFFBCA578),
        Spec("Коммунальные", "utilities", 0xFF2F8F83),
        Spec("Подписки", "subscriptions", 0xFF9C6ADE),
        Spec("Кредиты", "credit", 0xFFC4562A),
        Spec("Подарки", "gifts", 0xFFD2547E),
        Spec("Прочее", "other", 0xFF6C6F72)
    )
}

/** Суммы журнала в удобном виде для экранов. */
data class FinanceTotals(
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0
) {
    val differenceMinor: Long get() = incomeMinor - expenseMinor
}

/** Подсчёт итогов по списку операций. */
object FinanceTotalsCalculator {

    fun of(transactions: List<FinanceTransactionEntity>): FinanceTotals {
        var income = 0L
        var expense = 0L
        transactions.forEach { item ->
            when (item.type) {
                FinanceTransactionType.INCOME.key -> income += item.amountMinor
                FinanceTransactionType.EXPENSE.key -> expense += item.amountMinor
            }
        }
        return FinanceTotals(income, expense)
    }

    /** Сумма по категории — для статистики и сравнения с планом. */
    fun byCategory(transactions: List<FinanceTransactionEntity>): Map<Long?, Long> =
        transactions.filter { it.type == FinanceTransactionType.EXPENSE.key }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }

    /** Сумма по источнику дохода. */
    fun bySource(transactions: List<FinanceTransactionEntity>): Map<Long?, Long> =
        transactions.filter { it.type == FinanceTransactionType.INCOME.key }
            .groupBy { it.incomeSourceId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }

    /** Форматирование суммы без знака валюты — для графиков. */
    fun plain(minor: Long): String = FinanceMoney.format(minor, FinanceMoney.RUB)
}
