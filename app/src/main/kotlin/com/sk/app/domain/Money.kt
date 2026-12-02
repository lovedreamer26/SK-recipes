package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Денежные значения хранятся и считаются в BigDecimal — без Float/Double. */
object Money {

    const val DEFAULT_SCALE = 2

    val RUB = "RUB"
    val EUR = "EUR"
    val USD = "USD"
    val SEK = "SEK"

    val BUILT_IN_CURRENCIES = listOf(RUB, EUR, USD, SEK)

    fun symbol(currency: String): String = when (currency.uppercase()) {
        RUB -> "₽"
        EUR -> "€"
        USD -> "$"
        SEK -> "kr"
        else -> currency.uppercase()
    }

    fun round(value: BigDecimal, scale: Int = DEFAULT_SCALE): BigDecimal =
        value.setScale(scale, RoundingMode.HALF_UP)

    /** 120.5 → "120,50 ₽" */
    fun format(value: BigDecimal?, currency: String, scale: Int = DEFAULT_SCALE): String {
        if (value == null) return "—"
        val rounded = round(value, scale)
        val sign = if (rounded.signum() < 0) "-" else ""
        val plain = rounded.abs().toPlainString()
        val parts = plain.split(".")
        val intPart = parts[0].reversed().chunked(3).joinToString(" ").reversed()
        val frac = if (parts.size > 1) parts[1].take(scale).padEnd(scale, '0') else "0".repeat(scale)
        return "$sign$intPart,$frac ${symbol(currency)}"
    }

    /** 120.5 → "120,5 ₽" (без хвостовых нулей) — для компактных подписей. */
    fun formatShort(value: BigDecimal?, currency: String, scale: Int = DEFAULT_SCALE): String {
        if (value == null) return "—"
        val rounded = round(value, scale).stripTrailingZeros()
        val plain = rounded.toPlainString()
        val parts = plain.split(".")
        val intPart = parts[0].reversed().chunked(3).joinToString(" ").reversed()
        val frac = if (parts.size > 1) "." + parts[1] else ""
        return "$intPart$frac ${symbol(currency)}"
    }

    fun parse(text: String): BigDecimal? =
        text.trim().replace(" ", "").replace(',', '.').takeIf { it.isNotEmpty() }
            ?.let { runCatching { BigDecimal(it) }.getOrNull() }

    fun isValidCurrency(code: String): Boolean =
        code.trim().isNotEmpty() && code.trim().length <= 6 && code.trim().all { it.isLetter() }
}
