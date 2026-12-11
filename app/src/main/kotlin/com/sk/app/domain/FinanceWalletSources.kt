package com.sk.app.domain

/**
 * Правила расчёта баланса источников кошелька.
 *
 * Повторяют формулу запроса в базе: доход прибавляется, расход вычитается,
 * корректировка идёт со своим знаком. Нужны, чтобы правила можно было
 * проверить без базы и потом сверить с базой на устройстве.
 */
object FinanceWalletBalances {

    /** Знак операции в балансе источника. */
    fun signedAmount(type: String, amountMinor: Long): Long = when (type) {
        FinanceTransactionType.INCOME.key -> amountMinor
        FinanceTransactionType.EXPENSE.key -> -amountMinor
        else -> amountMinor
    }

    /** Баланс источника по его операциям. */
    fun balanceOf(operations: List<FinanceWalletOperation>): Long =
        operations.sumOf { signedAmount(it.type, it.amountMinor) }

    /**
     * Балансы по источникам.
     *
     * Ключ — идентификатор источника; null — обычный кошелёк, средства
     * «в общем».
     */
    fun balanceBySource(operations: List<FinanceWalletOperation>): Map<Long?, Long> =
        operations.groupBy { it.walletSourceId }
            .mapValues { (_, list) -> balanceOf(list) }
}

/**
 * Операция журнала в виде, нужном для расчёта балансов источников.
 */
data class FinanceWalletOperation(
    val type: String,
    val amountMinor: Long,
    val walletSourceId: Long?
)
