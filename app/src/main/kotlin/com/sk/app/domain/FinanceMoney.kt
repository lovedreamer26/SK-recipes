package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Денежные суммы раздела «Финансы».
 *
 * Суммы хранятся в целых минимальных единицах валюты — копейках. Ни Float,
 * ни Double в расчётах не участвуют: округление всегда явное.
 */
object FinanceMoney {

    const val RUB = "RUB"

    /** Сколько мин. единиц в одной основной единице валюты. */
    const val UNITS_PER_MAJOR = 100L

    fun symbol(currency: String): String = Money.symbol(currency)

    /** 4850000 → "48 500 ₽". Копейки показываются, только если они есть. */
    fun format(minor: Long, currency: String): String {
        val negative = minor < 0
        val abs = if (negative) -minor else minor
        val major = abs / UNITS_PER_MAJOR
        val fraction = (abs % UNITS_PER_MAJOR).toInt()
        val grouped = group(major)
        val sign = if (negative) "-" else ""
        return if (fraction == 0) {
            "$sign$grouped ${symbol(currency)}"
        } else {
            "$sign$grouped,${fraction.toString().padStart(2, '0')} ${symbol(currency)}"
        }
    }

    /** 4850050 → "48 500,50 ₽". Всегда с копейками. */
    fun formatExact(minor: Long, currency: String): String {
        val negative = minor < 0
        val abs = if (negative) -minor else minor
        val major = abs / UNITS_PER_MAJOR
        val fraction = (abs % UNITS_PER_MAJOR).toInt()
        val sign = if (negative) "-" else ""
        return "$sign${group(major)},${fraction.toString().padStart(2, '0')} ${symbol(currency)}"
    }

    /**
     * Компактная запись для календаря и подписей: 350000 → "+3,5к",
     * 1250000 → "+1,3млн".
     */
    fun formatCompact(minor: Long, withSign: Boolean = true): String {
        val negative = minor < 0
        val abs = if (negative) -minor else minor
        val sign = when {
            negative -> "−"
            withSign -> "+"
            else -> ""
        }
        val major = abs / UNITS_PER_MAJOR
        val text = when {
            major >= 1_000_000 -> trimZero(major / 1_000_000.0) + "млн"
            major >= 1_000 -> trimZero(major / 1_000.0) + "к"
            else -> group(major)
        }
        return sign + text
    }

    /**
     * Разбор суммы, введённой пользователем.
     *
     * Понимает "48 500", "48500,50", "48 500,50 ₽", "-1 200". Возвращает
     * мин. единицы или null, если строка не число.
     */
    fun parse(text: String): Long? {
        val cleaned = text.trim()
            .replace("\u00A0", "")
            .replace(" ", "")
            .replace(" ", "")
            .replace("₽", "")
            .replace("€", "")
            .replace("$", "")
            .replace("kr", "")
            .replace(",", ".")
        if (cleaned.isEmpty()) return null
        if (!cleaned.matches(Regex("^[+-]?\\d*(\\.\\d*)?$"))) return null
        if (cleaned.toDoubleOrNull() == null && !cleaned.matches(Regex("^[+-]?\\d+(\\.\\d*)?$"))) return null
        return runCatching {
            BigDecimal(cleaned)
                .multiply(BigDecimal(UNITS_PER_MAJOR))
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
        }.getOrNull()
    }

    /** BigDecimal → мин. единицы. */
    fun fromDecimal(value: BigDecimal): Long =
        value.multiply(BigDecimal(UNITS_PER_MAJOR)).setScale(0, RoundingMode.HALF_UP).toLong()

    /** Мин. единицы → BigDecimal. */
    fun toDecimal(minor: Long): BigDecimal =
        BigDecimal.valueOf(minor, 2)

    private fun group(value: Long): String =
        value.toString().reversed().chunked(3).joinToString(" ").reversed()

    private fun trimZero(value: Double): String {
        val rounded = Math.round(value * 10.0) / 10.0
        val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else {
            val raw = String.format(java.util.Locale.US, "%.1f", rounded)
            raw.trimEnd('0').trimEnd('.')
        }
        return text.replace('.', ',')
    }
}
