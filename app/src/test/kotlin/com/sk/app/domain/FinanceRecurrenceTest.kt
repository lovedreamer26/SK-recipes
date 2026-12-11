package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Повторение обязательных платежей.
 *
 * Главное здесь — поведение платежа на 31-е число: в коротком месяце он
 * приходится на последний день, а следующий снова на 31-е.
 */
class FinanceRecurrenceTest {

    private fun dates(
        period: FinancePaymentPeriod,
        start: LocalDate,
        dayOfMonth: Int = 1,
        dayOfWeek: Int = 1,
        from: LocalDate,
        to: LocalDate
    ) = FinanceRecurrence.dates(period, start, dayOfMonth, dayOfWeek, from, to)

    @Test
    fun `ежемесячный платёж повторяется по дням месяца`() {
        val result = dates(
            period = FinancePaymentPeriod.MONTHLY,
            start = LocalDate.of(2026, 12, 5),
            dayOfMonth = 5,
            from = LocalDate.of(2026, 12, 1),
            to = LocalDate.of(2027, 2, 28)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 5),
                LocalDate.of(2027, 1, 5),
                LocalDate.of(2027, 2, 5)
            ),
            result
        )
    }

    @Test
    fun `платёж на 31-е в коротком месяце приходится на последний день`() {
        val result = dates(
            period = FinancePaymentPeriod.MONTHLY,
            start = LocalDate.of(2026, 1, 31),
            dayOfMonth = 31,
            from = LocalDate.of(2026, 1, 1),
            to = LocalDate.of(2026, 4, 30)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30)
            ),
            result
        )
    }

    @Test
    fun `в високосном году февраль заканчивается двадцать девятым`() {
        val result = dates(
            period = FinancePaymentPeriod.MONTHLY,
            start = LocalDate.of(2028, 2, 29),
            dayOfMonth = 31,
            from = LocalDate.of(2028, 2, 1),
            to = LocalDate.of(2028, 2, 29)
        )
        assertEquals(listOf(LocalDate.of(2028, 2, 29)), result)
    }

    @Test
    fun `после короткого месяца платёж снова на 31-е`() {
        val result = dates(
            period = FinancePaymentPeriod.MONTHLY,
            start = LocalDate.of(2026, 1, 31),
            dayOfMonth = 31,
            from = LocalDate.of(2026, 2, 1),
            to = LocalDate.of(2026, 3, 31)
        )
        assertEquals(
            listOf(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
            result
        )
    }

    @Test
    fun `еженедельный платёж выпадает на заданный день недели`() {
        val result = dates(
            period = FinancePaymentPeriod.WEEKLY,
            start = LocalDate.of(2026, 12, 7),
            dayOfWeek = 1,
            from = LocalDate.of(2026, 12, 1),
            to = LocalDate.of(2026, 12, 31)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 7),
                LocalDate.of(2026, 12, 14),
                LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 28)
            ),
            result
        )
    }

    @Test
    fun `ежегодный платёж повторяется в том же месяце`() {
        val result = dates(
            period = FinancePaymentPeriod.YEARLY,
            start = LocalDate.of(2026, 3, 10),
            dayOfMonth = 10,
            from = LocalDate.of(2026, 1, 1),
            to = LocalDate.of(2028, 12, 31)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 3, 10),
                LocalDate.of(2027, 3, 10),
                LocalDate.of(2028, 3, 10)
            ),
            result
        )
    }

    @Test
    fun `разовый платёж создаётся один раз`() {
        val result = dates(
            period = FinancePaymentPeriod.ONCE,
            start = LocalDate.of(2026, 12, 20),
            from = LocalDate.of(2026, 12, 1),
            to = LocalDate.of(2026, 12, 31)
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 20)), result)
    }

    @Test
    fun `за пределами периода платежи не создаются`() {
        val result = dates(
            period = FinancePaymentPeriod.MONTHLY,
            start = LocalDate.of(2026, 1, 10),
            dayOfMonth = 10,
            from = LocalDate.of(2026, 6, 1),
            to = LocalDate.of(2026, 7, 31)
        )
        assertEquals(
            listOf(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 7, 10)),
            result
        )
    }

    @Test
    fun `переход между годами не теряет платежи`() {
        val result = dates(
            period = FinancePaymentPeriod.MONTHLY,
            start = LocalDate.of(2026, 12, 15),
            dayOfMonth = 15,
            from = LocalDate.of(2026, 12, 1),
            to = LocalDate.of(2027, 1, 31)
        )
        assertEquals(
            listOf(LocalDate.of(2026, 12, 15), LocalDate.of(2027, 1, 15)),
            result
        )
    }

    @Test
    fun `число платежей ограничено защитным пределом`() {
        val result = dates(
            period = FinancePaymentPeriod.WEEKLY,
            start = LocalDate.of(2000, 1, 1),
            from = LocalDate.of(2000, 1, 1),
            to = LocalDate.of(2030, 1, 1)
        )
        assertTrue(result.size <= FinanceRecurrence.MAX_INSTANCES_PER_TEMPLATE)
    }
}
