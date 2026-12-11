package com.sk.app.domain

import java.time.LocalDate
import java.time.YearMonth

/**
 * Правила повторения обязательных платежей.
 *
 * Даты считаются по календарю, а не «добавляем 30 дней»: платёж на 31-е
 * число в коротком месяце приходится на последний день этого месяца, а
 * следующий платёж снова на 31-е.
 */
object FinanceRecurrence {

    /** Максимум платежей, создаваемых по одному шаблону за один раз. */
    const val MAX_INSTANCES_PER_TEMPLATE = 240

    fun dates(
        period: FinancePaymentPeriod,
        startDate: LocalDate,
        dayOfMonth: Int,
        dayOfWeek: Int,
        from: LocalDate,
        to: LocalDate
    ): List<LocalDate> {
        if (to < from) return emptyList()
        return when (period) {
            FinancePaymentPeriod.ONCE ->
                if (startDate in from..to) listOf(startDate) else emptyList()

            FinancePaymentPeriod.WEEKLY -> weekly(startDate, dayOfWeek, from, to)

            FinancePaymentPeriod.MONTHLY -> monthly(startDate, dayOfMonth, from, to)

            FinancePaymentPeriod.YEARLY -> yearly(startDate, dayOfMonth, from, to)
        }
    }

    private fun weekly(start: LocalDate, dayOfWeek: Int, from: LocalDate, to: LocalDate): List<LocalDate> {
        val target = dayOfWeek.coerceIn(1, 7)
        val offset = ((target - start.dayOfWeek.value) + 7) % 7
        var date = start.plusDays(offset.toLong())
        val result = mutableListOf<LocalDate>()
        while (date <= to && result.size < MAX_INSTANCES_PER_TEMPLATE) {
            if (date >= from) result += date
            date = date.plusWeeks(1)
        }
        return result
    }

    private fun monthly(start: LocalDate, dayOfMonth: Int, from: LocalDate, to: LocalDate): List<LocalDate> {
        val day = dayOfMonth.coerceIn(1, 31)
        var month = YearMonth.from(start)
        val last = YearMonth.from(to)
        val result = mutableListOf<LocalDate>()
        while (month <= last && result.size < MAX_INSTANCES_PER_TEMPLATE) {
            val date = month.atDay(minOf(day, month.lengthOfMonth()))
            if (date in from..to) result += date
            month = month.plusMonths(1)
        }
        return result
    }

    private fun yearly(start: LocalDate, dayOfMonth: Int, from: LocalDate, to: LocalDate): List<LocalDate> {
        val day = dayOfMonth.coerceIn(1, 31)
        val month = start.monthValue
        val result = mutableListOf<LocalDate>()
        var year = start.year
        while (year <= to.year && result.size < MAX_INSTANCES_PER_TEMPLATE) {
            val length = java.time.YearMonth.of(year, month).lengthOfMonth()
            val date = LocalDate.of(year, month, minOf(day, length))
            if (date in from..to) result += date
            year++
        }
        return result
    }
}
