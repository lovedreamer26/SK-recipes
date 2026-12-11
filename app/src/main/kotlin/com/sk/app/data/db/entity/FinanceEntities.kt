package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Раздел «Финансы»: сущности единого журнала операций.
 *
 * Основа модуля — журнал `finance_transactions`. Кошелёк, доходы, расходы,
 * обязательные платежи и статистика читают одни и те же строки, поэтому
 * суммы нигде не дублируются и не расходятся между собой.
 *
 * Денежные суммы хранятся в мин. единицах валюты (копейках) — это Long,
 * а не Float и не Double.
 */

// ------------------------------------------------------------------- кошелёк

/**
 * Настройки кошелька и начальный баланс.
 *
 * Строка всегда одна: идентификатор равен [FinanceWalletEntity.ID].
 */
@Entity(tableName = "finance_wallet")
data class FinanceWalletEntity(
    @PrimaryKey val id: Int = ID,
    /** Начальный баланс в мин. единицах. */
    val initialBalanceMinor: Long = 0,
    /**
     * Дата установки начального баланса — начало суток в миллисекундах.
     * Операции раньше этой даты уже учтены в начальном балансе и повторно
     * в кошелёк не попадают.
     */
    val initialBalanceDate: Long = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    companion object {
        const val ID = 1
    }
}

// -------------------------------------------------------- источники кошелька

/**
 * Источник кошелька: наличные, карта, электронный кошелёк, банк.
 *
 * Источник — это «карман», в котором лежат деньги. Сумма всех источников
 * равна балансу кошелька, поэтому деньги видно по месту: наличные отдельно,
 * счёт в банке отдельно.
 *
 * Обычный кошелёк (средства «в общем») хранится не записью справочника, а
 * пустой ссылкой [FinanceTransactionEntity.walletSourceId] — так прежние
 * операции остаются в общем кошельке без переноса.
 */
@Entity(
    tableName = "finance_wallet_sources",
    indices = [Index(value = ["name"], unique = true)]
)
data class FinanceWalletSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Вид источника: cash | card | electronic | bank | other. */
    val kind: String = "other",
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

/**
 * Сумма операций по одному источнику кошелька.
 *
 * Строка отчёта по запросу группировки: источник и его итог.
 */
data class FinanceWalletSourceSumRow(
    /** null — обычный кошелёк. */
    val sourceId: Long?,
    val totalMinor: Long
)

// -------------------------------------------------------------- операции

/**
 * Финансовая операция.
 *
 * Одна таблица хранит и доходы, и расходы, и корректировки: у них разный
 * смысл, но они одинаково влияют на баланс и по-разному попадают в
 * статистику.
 */
@Entity(
    tableName = "finance_transactions",
    foreignKeys = [
        ForeignKey(
            entity = FinanceExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = FinanceIncomeSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["incomeSourceId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("date"),
        Index("type"),
        Index("categoryId"),
        Index("incomeSourceId"),
        Index("walletSourceId"),
        // Один источник не может породить две операции: защита от повторного
        // переноса покупки и от повторной оплаты платежа.
        Index(value = ["origin", "originId"], unique = true)
    ]
)
data class FinanceTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** income | expense | adjustment */
    val type: String,
    /**
     * Сумма в мин. единицах валюты.
     * Для дохода и расхода всегда положительная, для корректировки — со знаком.
     */
    val amountMinor: Long,
    /** Дата операции в миллисекундах. */
    val date: Long,
    /** Категория расхода; при удалении категории обнуляется, операция остаётся. */
    val categoryId: Long? = null,
    /** Источник дохода. */
    val incomeSourceId: Long? = null,
    /**
     * Источник кошелька, в котором лежат эти деньги.
     *
     * null — обычный кошелёк: средства «в общем», без отдельного источника.
     * Ссылка намеренно не объявлена внешним ключом: удаление источника
     * переносит его операции в обычный кошелёк, а не стирает их.
     */
    val walletSourceId: Long? = null,
    val comment: String = "",
    /** manual | payment | kitchen | import */
    val origin: String = "manual",
    /** Ссылка на исходную запись: payment:12, kitchen:3:15. */
    val originId: String? = null,
    val currency: String = "RUB",
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

// ------------------------------------------------------------- справочники

/**
 * Категория расхода.
 *
 * Встроенные категории создаются при первом запуске раздела, но
 * правятся и удаляются наравне с пользовательскими.
 */
@Entity(
    tableName = "finance_expense_categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class FinanceExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Ключ иконки из набора Material. */
    val iconKey: String = "receipt",
    /** Цвет в формате ARGB. */
    val colorArgb: Long = 0,
    val isBuiltIn: Boolean = false,
    /** Архивная категория скрыта из списков, но её операции остаются. */
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

/** Источник дохода: зарплата, подработка, подарок. */
@Entity(
    tableName = "finance_income_sources",
    indices = [Index(value = ["name"], unique = true)]
)
data class FinanceIncomeSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

// --------------------------------------------------- обязательные платежи

/**
 * Шаблон регулярного платежа.
 *
 * Шаблон описывает правило, а не конкретный платёж: из него создаются
 * экземпляры [FinancePaymentInstanceEntity].
 */
@Entity(
    tableName = "finance_recurring_payments",
    foreignKeys = [
        ForeignKey(
            entity = FinanceExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("isActive"), Index("categoryId")]
)
data class FinanceRecurringPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Сумма по умолчанию в мин. единицах. */
    val amountMinor: Long = 0,
    val categoryId: Long? = null,
    /** Дата начала действия шаблона. */
    val startDate: Long = 0,
    /** День оплаты в месяце: 1..31. Для отсутствующего дня берётся последний день месяца. */
    val dayOfMonth: Int = 1,
    /** День недели для еженедельных платежей: 1 — понедельник. */
    val dayOfWeek: Int = 1,
    /** weekly | monthly | yearly | once */
    val period: String = "monthly",
    val comment: String = "",
    /** Напоминание за сколько дней до срока: 0 — напоминания нет. */
    val remindDaysBefore: Int = 0,
    val remindEnabled: Boolean = false,
    /** Приостановленный шаблон не создаёт новых платежей. */
    val isActive: Boolean = true,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

/**
 * Конкретный платёж по шаблону.
 *
 * Уникальная пара «шаблон + дата» защищает от дублей при генерации, в том
 * числе после длительного отсутствия в приложении.
 */
@Entity(
    tableName = "finance_payment_instances",
    foreignKeys = [
        ForeignKey(
            entity = FinanceRecurringPaymentEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FinanceExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["templateId", "dueDate"], unique = true),
        Index("dueDate"),
        Index("status"),
        Index("categoryId")
    ]
)
data class FinancePaymentInstanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Шаблон, из которого создан платёж; null — разовый платёж. */
    val templateId: Long? = null,
    val name: String,
    val amountMinor: Long,
    val categoryId: Long? = null,
    /** Дата оплаты. */
    val dueDate: Long,
    /** pending | paid | skipped */
    val status: String = "pending",
    /** Дата фактической оплаты. */
    val paidAt: Long? = null,
    val comment: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

// ---------------------------------------------------------- планы бюджета

/** Бюджетный план. Планирование не меняет фактические средства. */
@Entity(tableName = "finance_budget_plans")
data class FinanceBudgetPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val startDate: Long = 0,
    val endDate: Long = 0,
    /** Начальные средства плана. */
    val initialAmountMinor: Long = 0,
    /**
     * Баланс кошелька на момент импорта — неизменяемый снимок.
     * План хранит и его, чтобы обновление из кошелька не ломало расчёты.
     */
    val importedWalletBalanceMinor: Long? = null,
    val importedWalletAt: Long? = null,
    /** Ожидаемые поступления — не являются фактическими операциями. */
    val expectedIncomeMinor: Long = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

/**
 * Статья распределения бюджета.
 *
 * Уникальная пара «план + платёж» не даёт импортировать один и тот же
 * обязательный платёж дважды.
 */
@Entity(
    tableName = "finance_budget_items",
    foreignKeys = [
        ForeignKey(
            entity = FinanceBudgetPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FinanceExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("planId"),
        Index("categoryId"),
        Index(value = ["planId", "linkedPaymentInstanceId"], unique = true)
    ]
)
data class FinanceBudgetItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val name: String,
    val categoryId: Long? = null,
    /** Запланированная сумма в мин. единицах. */
    val plannedMinor: Long = 0,
    /** Импортированный обязательный платёж — защита от дублей. */
    val linkedPaymentInstanceId: Long? = null,
    /** Отложенная статья не входит в расчёт остатка. */
    val isDeferred: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

// -------------------------------------------------------------- настройки

/** Настройки раздела «Финансы». Строка всегда одна. */
@Entity(tableName = "finance_settings")
data class FinanceSettingsEntity(
    @PrimaryKey val id: Int = ID,
    /** Основная валюта раздела. */
    val currency: String = "RUB",
    /** Напоминания об обязательных платежах. */
    val notificationsEnabled: Boolean = true,
    /** Напоминание за сколько дней до срока по умолчанию. */
    val remindDaysBefore: Int = 1,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    companion object {
        const val ID = 1
    }
}
