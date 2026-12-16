package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.FinancePaymentInstanceEntity
import com.sk.app.data.db.entity.FinanceRecurringPaymentEntity
import com.sk.app.domain.FinancePaymentPeriod
import com.sk.app.domain.FinancePaymentStatus
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceRecurrence
import com.sk.app.domain.FinanceTransactionOrigin
import com.sk.app.domain.FinanceTransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Обязательные платежи: шаблоны регулярных платежей и созданные по ним
 * конкретные платежи.
 *
 * Оплата платежа создаёт в журнале расход и уменьшает баланс кошелька.
 * Отмена оплаты отменяет расход и возвращает баланс: обе операции
 * выполняются в одной транзакции базы.
 */
class FinancePaymentRepository(private val db: SkDatabase) {

    private val dao = db.financePaymentDao()
    private val financeDao = db.financeDao()

    fun observeTemplates(): Flow<List<FinanceRecurringPaymentEntity>> = dao.observeTemplates()

    fun observeInstances(): Flow<List<FinancePaymentInstanceEntity>> = dao.observeInstances()

    fun observeInstancesBetween(from: Long, to: Long): Flow<List<FinancePaymentInstanceEntity>> =
        dao.observeBetween(from, to)

    suspend fun instancesBetween(from: Long, to: Long): List<FinancePaymentInstanceEntity> =
        dao.between(from, to)

    suspend fun instance(id: Long): FinancePaymentInstanceEntity? = dao.instance(id)

    suspend fun template(id: Long): FinanceRecurringPaymentEntity? = dao.template(id)

    // ------------------------------------------------------------- шаблоны

    suspend fun saveTemplate(
        id: Long?,
        name: String,
        amountMinor: Long,
        categoryId: Long?,
        startDate: LocalDate,
        dayOfMonth: Int,
        dayOfWeek: Int,
        period: FinancePaymentPeriod,
        comment: String,
        remindDaysBefore: Int,
        remindEnabled: Boolean
    ): Long {
        require(name.isNotBlank()) { "Название платежа не может быть пустым" }
        require(amountMinor > 0) { "Сумма платежа должна быть больше нуля" }
        val now = System.currentTimeMillis()
        val existing = if (id != null && id > 0) dao.template(id) else null
        val entity = FinanceRecurringPaymentEntity(
            id = existing?.id ?: 0,
            name = name.trim(),
            amountMinor = amountMinor,
            categoryId = categoryId,
            startDate = FinancePeriod.startOfDay(startDate),
            dayOfMonth = dayOfMonth.coerceIn(1, 31),
            dayOfWeek = dayOfWeek.coerceIn(1, 7),
            period = period.key,
            comment = comment.trim(),
            remindDaysBefore = remindDaysBefore.coerceIn(0, 30),
            remindEnabled = remindEnabled,
            isActive = existing?.isActive ?: true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        val templateId = if (existing == null) dao.insertTemplate(entity) else {
            dao.updateTemplate(entity)
            entity.id
        }
        // Новые платежи по обновлённому шаблону создаются сразу же.
        ensureInstances(FinancePeriod.today(), horizonEnd())
        return templateId
    }

    /** Приостановка повторения: новые платежи не создаются, старые остаются. */
    suspend fun pauseTemplate(id: Long) {
        val template = dao.template(id) ?: return
        dao.updateTemplate(template.copy(isActive = false, updatedAt = System.currentTimeMillis()))
    }

    suspend fun resumeTemplate(id: Long) {
        val template = dao.template(id) ?: return
        dao.updateTemplate(template.copy(isActive = true, updatedAt = System.currentTimeMillis()))
        ensureInstances(FinancePeriod.today(), horizonEnd())
    }

    /** Прекращение повторения: шаблон выключается, неоплаченные платежи удаляются. */
    suspend fun stopTemplate(id: Long) = db.withTransaction {
        val template = dao.template(id) ?: return@withTransaction
        dao.updateTemplate(template.copy(isActive = false, updatedAt = System.currentTimeMillis()))
        dao.deletePendingOfTemplate(id)
    }

    suspend fun deleteTemplate(id: Long) = db.withTransaction {
        // Keep paid history and its stable expense when removing the recurrence.
        db.openHelper.writableDatabase.execSQL(
            "UPDATE finance_payment_instances SET templateId=NULL WHERE templateId=? AND status='paid'", arrayOf(id))
        dao.deleteTemplate(id)
    }

    // ----------------------------------------------------- генерация платежей

    /**
     * Создание платежей по шаблонам.
     *
     * Уже существующие платежи не трогаются: уникальная пара «шаблон + дата»
     * не даёт создать дубль, поэтому генерация безопасна и после долгого
     * отсутствия в приложении.
     */
    suspend fun ensureInstances(from: LocalDate, to: LocalDate): Int {
        val templates = dao.activeTemplates()
        if (templates.isEmpty()) return 0
        var created = 0
        db.withTransaction {
            templates.forEach { template ->
                val period = FinancePaymentPeriod.fromKey(template.period)
                val dates = FinanceRecurrence.dates(
                    period = period,
                    startDate = FinancePeriod.toLocalDate(template.startDate),
                    dayOfMonth = template.dayOfMonth,
                    dayOfWeek = template.dayOfWeek,
                    from = from,
                    to = to
                )
                dates.forEach { date ->
                    val dueDate = FinancePeriod.startOfDay(date)
                    if (dao.byTemplateAndDate(template.id, dueDate) != null) return@forEach
                    if (com.sk.app.finance.sync.SyncSchema.generated(db.openHelper.writableDatabase, template.id, date)) return@forEach
                    val inserted = dao.insertInstance(
                        FinancePaymentInstanceEntity(
                            templateId = template.id,
                            name = template.name,
                            amountMinor = template.amountMinor,
                            categoryId = template.categoryId,
                            dueDate = dueDate,
                            status = FinancePaymentStatus.PENDING.key,
                            comment = template.comment,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (inserted > 0) created++
                }
            }
        }
        return created
    }

    /** Горизонт генерации: текущий месяц и следующий. */
    fun horizonEnd(): LocalDate = FinancePeriod.today().plusMonths(1).withDayOfMonth(1).minusDays(1)

    // ------------------------------------------------------------- оплата

    /**
     * Отметка платежа оплаченным.
     *
     * Создаёт связанный расход в журнале и уменьшает баланс кошелька.
     */
    suspend fun markPaid(instanceId: Long, paidDate: LocalDate = FinancePeriod.today()): Long? =
        db.withTransaction {
            val instance = dao.instance(instanceId) ?: return@withTransaction null
            val now = System.currentTimeMillis()
            val originId = FinanceRepository.paymentOriginId(instance.id)
            val existing = financeDao.byOrigin(FinanceTransactionOrigin.PAYMENT.key, originId)
            val transactionId = existing?.id ?: financeDao.insert(
                com.sk.app.data.db.entity.FinanceTransactionEntity(
                    type = FinanceTransactionType.EXPENSE.key,
                    amountMinor = instance.amountMinor,
                    date = FinancePeriod.startOfDay(paidDate),
                    categoryId = instance.categoryId,
                    comment = instance.comment.ifBlank { instance.name },
                    origin = FinanceTransactionOrigin.PAYMENT.key,
                    originId = originId,
                    currency = currentCurrency(),
                    createdAt = now,
                    updatedAt = now
                )
            )
            dao.updateInstance(
                instance.copy(
                    status = FinancePaymentStatus.PAID.key,
                    paidAt = FinancePeriod.startOfDay(paidDate),
                    updatedAt = now
                )
            )
            transactionId
        }

    /**
     * Отмена оплаты.
     *
     * Связанный расход отменяется, баланс возвращается: обе операции
     * выполняются в одной транзакции.
     */
    suspend fun unmarkPaid(instanceId: Long) = db.withTransaction {
        val instance = dao.instance(instanceId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        val originId = FinanceRepository.paymentOriginId(instance.id)
        financeDao.byOrigin(FinanceTransactionOrigin.PAYMENT.key, originId)?.let { transaction ->
            financeDao.delete(transaction.id)
        }
        dao.updateInstance(
            instance.copy(
                status = FinancePaymentStatus.PENDING.key,
                paidAt = null,
                updatedAt = now
            )
        )
    }

    /** Пользователь отменил конкретный платёж. */
    suspend fun skip(instanceId: Long) = db.withTransaction {
        val instance = dao.instance(instanceId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        val originId = FinanceRepository.paymentOriginId(instance.id)
        financeDao.byOrigin(FinanceTransactionOrigin.PAYMENT.key, originId)?.let { transaction ->
            financeDao.delete(transaction.id)
        }
        dao.updateInstance(
            instance.copy(
                status = FinancePaymentStatus.SKIPPED.key,
                paidAt = null,
                updatedAt = now
            )
        )
    }

    /** Изменение суммы конкретного платежа — остальные платежи не затрагиваются. */
    suspend fun updateInstanceAmount(instanceId: Long, amountMinor: Long) = db.withTransaction {
        require(amountMinor > 0) { "Сумма платежа должна быть больше нуля" }
        val instance = dao.instance(instanceId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        dao.updateInstance(instance.copy(amountMinor = amountMinor, updatedAt = now))
        // Оплаченный платёж меняет и свой расход.
        val originId = FinanceRepository.paymentOriginId(instance.id)
        val transaction = financeDao.byOrigin(FinanceTransactionOrigin.PAYMENT.key, originId)
        if (transaction != null) {
            financeDao.update(
                transaction.copy(amountMinor = amountMinor, updatedAt = now)
            )
        }
    }

    suspend fun updateInstanceDate(instanceId: Long, dueDate: LocalDate) {
        val instance = dao.instance(instanceId) ?: return
        dao.updateInstance(
            instance.copy(
                dueDate = FinancePeriod.startOfDay(dueDate),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /** Разовый платёж без шаблона. */
    suspend fun createOneOff(
        name: String,
        amountMinor: Long,
        dueDate: LocalDate,
        categoryId: Long?,
        comment: String
    ): Long {
        require(name.isNotBlank()) { "Название платежа не может быть пустым" }
        require(amountMinor > 0) { "Сумма платежа должна быть больше нуля" }
        val now = System.currentTimeMillis()
        return dao.insertInstance(
            FinancePaymentInstanceEntity(
                templateId = null,
                name = name.trim(),
                amountMinor = amountMinor,
                categoryId = categoryId,
                dueDate = FinancePeriod.startOfDay(dueDate),
                status = FinancePaymentStatus.PENDING.key,
                comment = comment.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    private suspend fun currentCurrency(): String =
        financeDao.settings()?.currency ?: "RUB"
}
