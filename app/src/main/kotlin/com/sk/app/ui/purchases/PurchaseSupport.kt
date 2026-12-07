package com.sk.app.ui.purchases

import com.sk.app.domain.PurchaseJson
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePrompt
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Мостик между доменными промтами и экраном помощника.
 *
 * Доменный слой ничего не знает о Compose, а экран — о формате ответа
 * ChatGPT. Этот объект связывает их.
 */
object PurchasePromptHolder {

    /** Сценарии помощи. */
    val SCENARIOS: List<PurchasePrompt.Scenario> = PurchasePrompt.Scenario.entries

    fun build(
        scenario: PurchasePrompt.Scenario,
        requirements: PurchasePrompt.Requirements,
        items: List<PurchasePrompt.ItemData>
    ): String = PurchasePrompt.build(scenario, requirements, items)

    fun buildStructured(titles: List<String>): String = PurchasePrompt.buildStructured(titles)

    fun parse(text: String): PurchaseJson.Result = PurchaseJson.parse(text)
}

/** Дата в формате «07.12.2026». */
fun Long.toDateText(): String =
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(this))

/** Дата и время в формате «07.12.2026 21:05». */
fun Long.toDateTimeText(): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(this))

/** Сумма с разделителями и символом валюты. */
fun BigDecimal.formatMoney(currency: String = "RUB"): String {
    val symbol = when (currency.uppercase(Locale.ROOT)) {
        "RUB", "₽" -> "₽"
        "USD", "$" -> "$"
        "EUR", "€" -> "€"
        else -> currency.uppercase(Locale.ROOT)
    }
    val whole = stripTrailingZeros().toPlainString()
    val grouped = whole.split('.', limit = 2).firstOrNull().orEmpty()
        .reversed()
        .chunked(3)
        .joinToString(" ")
        .reversed()
    val fraction = whole.substringAfter('.', "")
    return if (fraction.isEmpty()) "$grouped $symbol" else "$grouped,$fraction $symbol"
}

/** Цена с символом валюты; пустая строка, если цена неизвестна. */
fun PurchasePrice.formatPrice(): String =
    amount?.formatMoney(currency) ?: "Цена неизвестна"
