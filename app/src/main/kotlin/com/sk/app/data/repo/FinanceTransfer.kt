package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.FinanceBudgetItemEntity
import com.sk.app.data.db.entity.FinanceBudgetPlanEntity
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.data.db.entity.FinanceIncomeSourceEntity
import com.sk.app.data.db.entity.FinancePaymentInstanceEntity
import com.sk.app.data.db.entity.FinanceRecurringPaymentEntity
import com.sk.app.data.db.entity.FinanceSettingsEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.data.db.entity.FinanceWalletEntity
import com.sk.app.data.db.entity.FinanceWalletSourceEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Категория расхода в файле экспорта. */
@Serializable
data class FinanceExportCategory(
    val name: String,
    val iconKey: String = "receipt",
    val colorArgb: Long = 0,
    val isBuiltIn: Boolean = false,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0
)

/** Источник дохода в файле экспорта. */
@Serializable
data class FinanceExportSource(
    val name: String,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0
)

/** Источник кошелька в файле экспорта. */
@Serializable
data class FinanceExportWalletSource(
    val name: String,
    val kind: String = "other",
    val sortOrder: Int = 0
)

/** Операция журнала в файле экспорта. */
@Serializable
data class FinanceExportTransaction(
    val type: String,
    val amountMinor: Long,
    val date: Long,
    val categoryName: String? = null,
    val incomeSourceName: String? = null,
    val walletSourceName: String? = null,
    val comment: String = "",
    val origin: String = "manual",
    val originId: String? = null,
    val currency: String = "RUB",
    val createdAt: Long = 0
)

/** Шаблон регулярного платежа в файле экспорта. */
@Serializable
data class FinanceExportTemplate(
    val name: String,
    val amountMinor: Long,
    val categoryName: String? = null,
    val startDate: Long,
    val dayOfMonth: Int = 1,
    val dayOfWeek: Int = 1,
    val period: String = "monthly",
    val comment: String = "",
    val remindDaysBefore: Int = 0,
    val remindEnabled: Boolean = false,
    val isActive: Boolean = true
)

/** Конкретный платёж в файле экспорта. */
@Serializable
data class FinanceExportInstance(
    val templateName: String? = null,
    val name: String,
    val amountMinor: Long,
    val categoryName: String? = null,
    val dueDate: Long,
    val status: String = "pending",
    val paidAt: Long? = null,
    val comment: String = ""
)

/** План бюджета в файле экспорта. */
@Serializable
data class FinanceExportPlan(
    val name: String,
    val description: String = "",
    val startDate: Long,
    val endDate: Long,
    val initialAmountMinor: Long = 0,
    val importedWalletBalanceMinor: Long? = null,
    val importedWalletAt: Long? = null,
    val expectedIncomeMinor: Long = 0,
    val isArchived: Boolean = false
)

/** Статья плана в файле экспорта. */
@Serializable
data class FinanceExportPlanItem(
    val planName: String,
    val name: String,
    val categoryName: String? = null,
    val plannedMinor: Long = 0,
    val linkedPaymentName: String? = null,
    val isDeferred: Boolean = false,
    val sortOrder: Int = 0
)

/** Полный раздел «Финансы» в файле экспорта. */
@Serializable
data class FinanceExport(
    val formatVersion: Int = 1,
    val currency: String = "RUB",
    val notificationsEnabled: Boolean = true,
    val remindDaysBefore: Int = 1,
    val initialBalanceMinor: Long = 0,
    val initialBalanceDate: Long = 0,
    val categories: List<FinanceExportCategory> = emptyList(),
    val sources: List<FinanceExportSource> = emptyList(),
    val walletSources: List<FinanceExportWalletSource> = emptyList(),
    val transactions: List<FinanceExportTransaction> = emptyList(),
    val templates: List<FinanceExportTemplate> = emptyList(),
    val instances: List<FinanceExportInstance> = emptyList(),
    val plans: List<FinanceExportPlan> = emptyList(),
    val planItems: List<FinanceExportPlanItem> = emptyList()
)

/**
 * Экспорт и импорт раздела «Финансы».
 *
 * Формат — обычный JSON: его можно прочитать и положить в резервную копию
 * вместе с остальными данными приложения.
 */
class FinanceTransfer(private val db: SkDatabase) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun export(): String = json.encodeToString(FinanceExport.serializer(), buildExport())

    /**
     * Сборка содержимого раздела.
     *
     * Используется и при экспорте в отдельный файл, и при включении раздела
     * в общую резервную копию приложения.
     */
    suspend fun buildExport(): FinanceExport {
        val dao = db.financeDao()
        val categories = dao.categories()
        val sources = dao.incomeSources()
        val walletSources = dao.walletSources()
        val categoryNames = categories.associate { it.id to it.name }
        val sourceNames = sources.associate { it.id to it.name }
        val walletSourceNames = walletSources.associate { it.id to it.name }
        val templates = db.financePaymentDao().activeTemplates()
        val instances = db.financePaymentDao().observeInstancesOnce()
        val templateNames = templates.associate { it.id to it.name }
        val plans = db.financeBudgetDao().plans()
        val planNames = plans.associate { it.id to it.name }
        val planItems = plans.flatMap { db.financeBudgetDao().items(it.id) }
        val wallet = dao.wallet()
        val settings = dao.settings()

        val payload = FinanceExport(
            currency = settings?.currency ?: "RUB",
            notificationsEnabled = settings?.notificationsEnabled ?: true,
            remindDaysBefore = settings?.remindDaysBefore ?: 1,
            initialBalanceMinor = wallet?.initialBalanceMinor ?: 0L,
            initialBalanceDate = wallet?.initialBalanceDate ?: 0L,
            categories = categories.map {
                FinanceExportCategory(it.name, it.iconKey, it.colorArgb, it.isBuiltIn, it.isArchived, it.sortOrder)
            },
            sources = sources.map { FinanceExportSource(it.name, it.isArchived, it.sortOrder) },
            walletSources = walletSources.map {
                FinanceExportWalletSource(it.name, it.kind, it.sortOrder)
            },
            transactions = dao.all().map {
                FinanceExportTransaction(
                    type = it.type,
                    amountMinor = it.amountMinor,
                    date = it.date,
                    categoryName = it.categoryId?.let { id -> categoryNames[id] },
                    incomeSourceName = it.incomeSourceId?.let { id -> sourceNames[id] },
                    walletSourceName = it.walletSourceId?.let { id -> walletSourceNames[id] },
                    comment = it.comment,
                    origin = it.origin,
                    originId = it.originId,
                    currency = it.currency,
                    createdAt = it.createdAt
                )
            },
            templates = templates.map {
                FinanceExportTemplate(
                    name = it.name,
                    amountMinor = it.amountMinor,
                    categoryName = it.categoryId?.let { id -> categoryNames[id] },
                    startDate = it.startDate,
                    dayOfMonth = it.dayOfMonth,
                    dayOfWeek = it.dayOfWeek,
                    period = it.period,
                    comment = it.comment,
                    remindDaysBefore = it.remindDaysBefore,
                    remindEnabled = it.remindEnabled,
                    isActive = it.isActive
                )
            },
            instances = instances.map {
                FinanceExportInstance(
                    templateName = it.templateId?.let { id -> templateNames[id] },
                    name = it.name,
                    amountMinor = it.amountMinor,
                    categoryName = it.categoryId?.let { id -> categoryNames[id] },
                    dueDate = it.dueDate,
                    status = it.status,
                    paidAt = it.paidAt,
                    comment = it.comment
                )
            },
            plans = plans.map {
                FinanceExportPlan(
                    name = it.name,
                    description = it.description,
                    startDate = it.startDate,
                    endDate = it.endDate,
                    initialAmountMinor = it.initialAmountMinor,
                    importedWalletBalanceMinor = it.importedWalletBalanceMinor,
                    importedWalletAt = it.importedWalletAt,
                    expectedIncomeMinor = it.expectedIncomeMinor,
                    isArchived = it.isArchived
                )
            },
            planItems = planItems.map {
                FinanceExportPlanItem(
                    planName = planNames[it.planId].orEmpty(),
                    name = it.name,
                    categoryName = it.categoryId?.let { id -> categoryNames[id] },
                    plannedMinor = it.plannedMinor,
                    linkedPaymentName = it.linkedPaymentInstanceId?.let { id ->
                        instances.firstOrNull { instance -> instance.id == id }?.name
                    },
                    isDeferred = it.isDeferred,
                    sortOrder = it.sortOrder
                )
            }
        )
        return payload
    }

    /**
     * Импорт раздела «Финансы».
     *
     * Данные заменяются целиком: так импорт остаётся предсказуемым и не
     * оставляет наполовину пустую базу.
     */
    suspend fun import(raw: String): Int {
        val payload = json.decodeFromString(FinanceExport.serializer(), raw)
        return db.withTransaction { restore(payload) }
    }

    /**
     * Восстановление раздела из подготовленных данных.
     *
     * Транзакцию не открывает: вызывается из уже открытой транзакции
     * восстановления резервной копии.
     */
    suspend fun restore(payload: FinanceExport): Int {
        check(!db.openHelper.writableDatabase.query("SELECT 1 FROM sqlite_master WHERE name='sync_session'").use { it.moveToFirst() } ||
            !db.openHelper.writableDatabase.query("SELECT 1 FROM sync_session").use { it.moveToFirst() }) {
            "Для восстановления финансов отключите синхронизацию"
        }
        if (db.openHelper.writableDatabase.query("SELECT 1 FROM sqlite_master WHERE name='sync_meta'").use { it.moveToFirst() }) {
            db.openHelper.writableDatabase.execSQL("DELETE FROM sync_meta")
        }
        val dao = db.financeDao()
        val paymentDao = db.financePaymentDao()
        val budgetDao = db.financeBudgetDao()

        // Старое содержимое раздела удаляется.
        budgetDao.deleteAllPlans()
        paymentDao.clearInstances()
        dao.clearTransactions()
        dao.deleteAllCategories()
        dao.deleteAllSources()
        dao.deleteAllWalletSources()

        val now = System.currentTimeMillis()

        val categoryIds = payload.categories.associate { category ->
            category.name to dao.insertCategory(
                FinanceExpenseCategoryEntity(
                    name = category.name,
                    iconKey = category.iconKey,
                    colorArgb = category.colorArgb,
                    isBuiltIn = category.isBuiltIn,
                    isArchived = category.isArchived,
                    sortOrder = category.sortOrder,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val sourceIds = payload.sources.associate { source ->
            source.name to dao.insertIncomeSource(
                FinanceIncomeSourceEntity(
                    name = source.name,
                    isArchived = source.isArchived,
                    sortOrder = source.sortOrder,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val walletSourceIds = payload.walletSources.associate { source ->
            source.name to dao.insertWalletSource(
                FinanceWalletSourceEntity(
                    name = source.name,
                    kind = source.kind,
                    sortOrder = source.sortOrder,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val templateIds = payload.templates.associate { template ->
            template.name to paymentDao.insertTemplate(
                FinanceRecurringPaymentEntity(
                    name = template.name,
                    amountMinor = template.amountMinor,
                    categoryId = template.categoryName?.let { categoryIds[it] },
                    startDate = template.startDate,
                    dayOfMonth = template.dayOfMonth,
                    dayOfWeek = template.dayOfWeek,
                    period = template.period,
                    comment = template.comment,
                    remindDaysBefore = template.remindDaysBefore,
                    remindEnabled = template.remindEnabled,
                    isActive = template.isActive,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val instanceIds = payload.instances.associate { instance ->
            instance.name to paymentDao.insertInstance(
                FinancePaymentInstanceEntity(
                    templateId = instance.templateName?.let { templateIds[it] },
                    name = instance.name,
                    amountMinor = instance.amountMinor,
                    categoryId = instance.categoryName?.let { categoryIds[it] },
                    dueDate = instance.dueDate,
                    status = instance.status,
                    paidAt = instance.paidAt,
                    comment = instance.comment,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val planIds = payload.plans.associate { plan ->
            plan.name to budgetDao.insertPlan(
                FinanceBudgetPlanEntity(
                    name = plan.name,
                    description = plan.description,
                    startDate = plan.startDate,
                    endDate = plan.endDate,
                    initialAmountMinor = plan.initialAmountMinor,
                    importedWalletBalanceMinor = plan.importedWalletBalanceMinor,
                    importedWalletAt = plan.importedWalletAt,
                    expectedIncomeMinor = plan.expectedIncomeMinor,
                    isArchived = plan.isArchived,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        payload.planItems.forEach { item ->
            budgetDao.insertItem(
                FinanceBudgetItemEntity(
                    planId = planIds[item.planName] ?: 0,
                    name = item.name,
                    categoryId = item.categoryName?.let { categoryIds[it] },
                    plannedMinor = item.plannedMinor,
                    linkedPaymentInstanceId = item.linkedPaymentName?.let { name -> instanceIds[name] },
                    isDeferred = item.isDeferred,
                    sortOrder = item.sortOrder,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        payload.transactions.forEach { transaction ->
            dao.insert(
                FinanceTransactionEntity(
                    type = transaction.type,
                    amountMinor = transaction.amountMinor,
                    date = transaction.date,
                    categoryId = transaction.categoryName?.let { categoryIds[it] },
                    incomeSourceId = transaction.incomeSourceName?.let { sourceIds[it] },
                    walletSourceId = transaction.walletSourceName?.let { walletSourceIds[it] },
                    comment = transaction.comment,
                    origin = transaction.origin,
                    originId = transaction.originId,
                    currency = transaction.currency,
                    createdAt = transaction.createdAt,
                    updatedAt = now
                )
            )
        }

        dao.insertWallet(
            FinanceWalletEntity(
                id = FinanceWalletEntity.ID,
                initialBalanceMinor = payload.initialBalanceMinor,
                initialBalanceDate = payload.initialBalanceDate,
                createdAt = now,
                updatedAt = now
            )
        )
        dao.insertSettings(
            FinanceSettingsEntity(
                id = FinanceSettingsEntity.ID,
                currency = payload.currency,
                notificationsEnabled = payload.notificationsEnabled,
                remindDaysBefore = payload.remindDaysBefore,
                createdAt = now,
                updatedAt = now
            )
        )
        return payload.transactions.size
    }
}
