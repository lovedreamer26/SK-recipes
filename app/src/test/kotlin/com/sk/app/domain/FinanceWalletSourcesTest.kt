package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Правила баланса источников кошелька.
 *
 * Проверяются без базы: те же формулы потом сверяются с настоящей базой на
 * устройстве.
 */
class FinanceWalletSourcesTest {

    private fun income(amount: Long, source: Long? = null) =
        FinanceWalletOperation(FinanceTransactionType.INCOME.key, amount, source)

    private fun expense(amount: Long, source: Long? = null) =
        FinanceWalletOperation(FinanceTransactionType.EXPENSE.key, amount, source)

    private fun adjustment(amount: Long, source: Long? = null) =
        FinanceWalletOperation(FinanceTransactionType.ADJUSTMENT.key, amount, source)

    @Test
    fun доходПрибавляетсяАРасходВычитается() {
        assertEquals(1000L, FinanceWalletBalances.signedAmount(FinanceTransactionType.INCOME.key, 1000L))
        assertEquals(-1000L, FinanceWalletBalances.signedAmount(FinanceTransactionType.EXPENSE.key, 1000L))
    }

    @Test
    fun корректировкаИдётСоСвоимЗнаком() {
        assertEquals(-250L, FinanceWalletBalances.signedAmount(FinanceTransactionType.ADJUSTMENT.key, -250L))
        assertEquals(250L, FinanceWalletBalances.signedAmount(FinanceTransactionType.ADJUSTMENT.key, 250L))
    }

    @Test
    fun балансИсточникаРавенСуммеЕгоОпераций() {
        val operations = listOf(
            income(5000L, 1L),
            expense(1200L, 1L),
            adjustment(300L, 1L)
        )
        assertEquals(4100L, FinanceWalletBalances.balanceOf(operations))
    }

    @Test
    fun обычныйКошелёкУчитываетсяОтдельноОтИсточников() {
        val operations = listOf(
            income(1000L, null),
            income(5000L, 1L),
            expense(700L, 1L)
        )
        val balances = FinanceWalletBalances.balanceBySource(operations)
        assertEquals(1000L, balances[null])
        assertEquals(4300L, balances[1L])
    }

    @Test
    fun суммаБалансовИсточниковРавнаОбщемуБалансу() {
        val operations = listOf(
            income(1000L, null),
            income(5000L, 1L),
            expense(700L, 1L),
            expense(300L, 2L)
        )
        val balances = FinanceWalletBalances.balanceBySource(operations)
        val total = FinanceWalletBalances.balanceOf(operations)
        assertEquals(total, balances.values.sum())
        assertEquals(5000L, total)
    }

    @Test
    fun видИсточникаОпределяетсяПоКлючу() {
        assertEquals(
            FinanceWalletSourceKind.CASH,
            FinanceWalletSourceKind.fromKey(FinanceWalletSourceKind.CASH.key)
        )
        assertEquals(
            FinanceWalletSourceKind.ELECTRONIC,
            FinanceWalletSourceKind.fromKey(FinanceWalletSourceKind.ELECTRONIC.key)
        )
        assertTrue(FinanceWalletSourceKind.entries.size >= 4)
    }

    @Test
    fun неизвестныйВидСчитаетсяПрочим() {
        assertEquals(FinanceWalletSourceKind.OTHER, FinanceWalletSourceKind.fromKey("что-то"))
    }
}
