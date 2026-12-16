package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/**
 * Периоды раздела «Финансы» и статусы обязательных платежей.
 */
class FinancePeriodTest {
    @Test fun registrationTimeUsesLocalClockAndKeepsUnknownTimeAbsent() {
        val day = FinancePeriod.startOfDay(LocalDate.of(2026, 12, 16))
        val stamp = day + (9 * 60 + 5) * 60_000L
        assertEquals("16.12.2026", FinancePeriod.transactionTitle(day, 0))
        assertEquals("16.12.2026 · 09:05", FinancePeriod.transactionTitle(day, stamp))
        assertEquals("16.12.2026 · 00:00", FinancePeriod.transactionTitle(day, day))
        assertEquals("16.12.2026 · внесено 17.12.2026 в 09:05",
            FinancePeriod.transactionTitle(day, stamp + 86_400_000L))
    }


    private val anchor = LocalDate.of(2026, 12, 11)

    @Test
    fun `месяц ограничен первым и последним числом`() {
        val range = FinancePeriod.range(FinanceStatisticsPeriod.MONTH, anchor)
        assertEquals(FinancePeriod.monthStart(java.time.YearMonth.of(2026, 12)), range.first)
        assertEquals(FinancePeriod.monthEnd(java.time.YearMonth.of(2026, 12)), range.last)
    }

    @Test
    fun `предыдущий месяц считается от текущего`() {
        val range = FinancePeriod.range(FinanceStatisticsPeriod.PREVIOUS_MONTH, anchor)
        assertEquals(FinancePeriod.monthStart(java.time.YearMonth.of(2026, 11)), range.first)
        assertEquals(FinancePeriod.monthEnd(java.time.YearMonth.of(2026, 11)), range.last)
    }

    @Test
    fun `квартал считается по календарю`() {
        val range = FinancePeriod.range(FinanceStatisticsPeriod.QUARTER, anchor)
        assertEquals(FinancePeriod.toMillis(LocalDate.of(2026, 10, 1)), range.first)
        assertEquals(FinancePeriod.monthEnd(java.time.YearMonth.of(2026, 12)), range.last)
    }

    @Test
    fun `полгода считается по календарю`() {
        val range = FinancePeriod.range(FinanceStatisticsPeriod.HALF_YEAR, anchor)
        assertEquals(FinancePeriod.toMillis(LocalDate.of(2026, 7, 1)), range.first)
        assertEquals(FinancePeriod.monthEnd(java.time.YearMonth.of(2026, 12)), range.last)
    }

    @Test
    fun `год включает 31 декабря`() {
        val range = FinancePeriod.range(FinanceStatisticsPeriod.YEAR, anchor)
        assertEquals(FinancePeriod.toMillis(LocalDate.of(2026, 1, 1)), range.first)
        assertEquals(FinancePeriod.monthEnd(java.time.YearMonth.of(2026, 12)), range.last)
    }

    @Test
    fun `предыдущий период для сравнения`() {
        val previous = FinancePeriod.previousRange(FinanceStatisticsPeriod.MONTH, anchor)
        assertEquals(FinancePeriod.monthStart(java.time.YearMonth.of(2026, 11)), previous?.first)

        val previousYear = FinancePeriod.previousRange(FinanceStatisticsPeriod.YEAR, anchor)
        assertEquals(FinancePeriod.toMillis(LocalDate.of(2025, 1, 1)), previousYear?.first)

        assertNull(FinancePeriod.previousRange(FinanceStatisticsPeriod.ALL, anchor))
    }

    @Test
    fun `статус платежа выводится из срока оплаты`() {
        val today = LocalDate.of(2026, 12, 11)
        assertEquals(
            FinancePaymentDisplayStatus.PENDING,
            FinancePaymentStatusResolver.resolve("pending", FinancePeriod.toMillis(LocalDate.of(2026, 12, 20)), today)
        )
        assertEquals(
            FinancePaymentDisplayStatus.TODAY,
            FinancePaymentStatusResolver.resolve("pending", FinancePeriod.toMillis(today), today)
        )
        assertEquals(
            FinancePaymentDisplayStatus.OVERDUE,
            FinancePaymentStatusResolver.resolve("pending", FinancePeriod.toMillis(LocalDate.of(2026, 12, 5)), today)
        )
        assertEquals(
            FinancePaymentDisplayStatus.PAID,
            FinancePaymentStatusResolver.resolve("paid", FinancePeriod.toMillis(LocalDate.of(2026, 12, 5)), today)
        )
        assertEquals(
            FinancePaymentDisplayStatus.SKIPPED,
            FinancePaymentStatusResolver.resolve("skipped", FinancePeriod.toMillis(LocalDate.of(2026, 12, 5)), today)
        )
    }

    @Test
    fun `неделя начинается с понедельника`() {
        // 11 декабря 2026 — пятница.
        assertEquals(LocalDate.of(2026, 12, 7), FinancePeriod.startOfWeek(anchor))
    }
}
