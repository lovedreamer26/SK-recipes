package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.sk.app.data.repo.FinancePlanTotals
import java.time.LocalDate

/**
 * Расчёты бюджетного плана.
 *
 * План не трогает реальные средства: проверяем остаток, дефицит и
 * сравнение плана с фактом.
 */
class FinanceBudgetTest {

    private fun day(value: Int) = FinancePeriod.toMillis(LocalDate.of(2026, 12, value))

    @Test
    fun `остаток считается от доступных средств`() {
        val totals = FinancePlanTotals(
            initialMinor = 4850000L,
            expectedIncomeMinor = 3000000L,
            plannedMinor = 3000000L
        )
        assertEquals(7850000L, totals.availableMinor)
        assertEquals(4850000L, totals.remainingMinor)
        assertEquals(0L, totals.deficitMinor)
    }

    @Test
    fun `превышение бюджета даёт дефицит`() {
        val totals = FinancePlanTotals(
            initialMinor = 100000L,
            expectedIncomeMinor = 0L,
            plannedMinor = 250000L
        )
        assertEquals(-150000L, totals.remainingMinor)
        assertEquals(150000L, totals.deficitMinor)
    }

    @Test
    fun `отложенные статьи не входят в расчёт остатка`() {
        val totals = FinancePlanTotals(
            initialMinor = 1000000L,
            expectedIncomeMinor = 0L,
            plannedMinor = 400000L,
            deferredMinor = 900000L
        )
        assertEquals(600000L, totals.remainingMinor)
        assertEquals(0L, totals.deficitMinor)
    }
}
