package com.sk.app.data.share

import com.sk.app.domain.CostCalculator
import com.sk.app.domain.Money
import com.sk.app.domain.ProductPricing
import com.sk.app.domain.ShoppingMerger
import com.sk.app.domain.Units
import java.math.BigDecimal

/**
 * Текст сообщения для получателя.
 *
 * Сверху идёт понятная человеку часть: список покупок, рецепт или цены.
 * Ниже — маркер и машинный код, который разбирает приложение.
 */
object ShareMessage {

    /** Подпись-приглашение в конце человекочитаемой части. */
    const val HINT =
        "Отправлено из SK Recipes. Чтобы получить это у себя, откройте SK Recipes → " +
            "«Получить из сообщения» и вставьте текст."

    /** Собирает полное сообщение: превью и машинный код. */
    fun render(packet: SharePacket, currency: String = "RUB"): String {
        val preview = preview(packet, currency)
        return buildString {
            appendLine(preview.trimEnd())
            appendLine()
            appendLine("────────────")
            append(ShareCodec.encode(packet))
        }
    }

    /** Только человекочитаемая часть — для предпросмотра в приложении. */
    fun preview(packet: SharePacket, currency: String = "RUB"): String = when (packet.kindValue) {
        ShareKind.SHOPPING -> shoppingPreview(packet, currency)
        ShareKind.RECIPE -> recipesPreview(packet, currency)
        ShareKind.PRICES -> pricesPreview(packet, currency)
        null -> packet.title
    }

    /** Краткое описание содержимого — одна строка для предпросмотра импорта. */
    fun summary(packet: SharePacket): String = when (packet.kindValue) {
        ShareKind.SHOPPING -> {
            val count = packet.shopping?.items?.size ?: 0
            "Список покупок «${packet.title.ifBlank { "Без названия" }}», позиций: $count"
        }
        ShareKind.RECIPE -> {
            val count = packet.recipes.size
            if (count == 1) {
                "Рецепт «${packet.recipes.firstOrNull()?.name.orEmpty()}»"
            } else {
                "Рецепты: $count"
            }
        }
        ShareKind.PRICES -> "Цены на продукты: ${packet.prices.size}"
        null -> "Неизвестное содержимое"
    }

    // ------------------------------------------------------------- список покупок

    private fun shoppingPreview(packet: SharePacket, currency: String): String {
        val shopping = packet.shopping ?: return packet.title
        val sb = StringBuilder()
        sb.appendLine("Список покупок «${shopping.name.ifBlank { packet.title }}»")
        val bought = shopping.items.count { it.bought }
        sb.appendLine(
            buildString {
                append("позиций: ${shopping.items.size}")
                if (bought > 0) append(" · куплено: $bought")
                val total = expectedTotal(shopping)
                if (total != null) append(" · ожидаемые расходы: ${Money.format(total, currency)}")
            }
        )
        sb.appendLine()
        shopping.items.forEach { item ->
            val mark = if (item.bought) "[x]" else "[ ]"
            val quantity = ShareCodec.parseQuantity(item.quantity) ?: BigDecimal.ZERO
            val atHome = ShareCodec.parseQuantity(item.atHome) ?: BigDecimal.ZERO
            val toBuy = ShoppingMerger.toBuy(quantity, atHome)
            sb.appendLine("$mark ${item.name} — ${ShoppingMerger.prettyQuantity(toBuy)} ${Units.title(item.unit)}")
            item.note.takeIf { it.isNotBlank() }?.let { sb.appendLine("     ($it)") }
        }
        if (shopping.recipes.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Из рецептов: ${shopping.recipes.joinToString(", ") { it.name }}")
        }
        sb.appendLine()
        sb.append(HINT)
        return sb.toString()
    }

    /** Ожидаемые расходы по позициям — если цен хватает на весь список. */
    private fun expectedTotal(shopping: ShareShopping): BigDecimal? {
        var total = BigDecimal.ZERO
        shopping.items.forEach { item ->
            val price = ShareCodec.parseQuantity(item.packPrice) ?: return null
            val packQuantity = ShareCodec.parseQuantity(item.packQuantity) ?: return null
            val quantity = ShareCodec.parseQuantity(item.quantity) ?: BigDecimal.ZERO
            val atHome = ShareCodec.parseQuantity(item.atHome) ?: BigDecimal.ZERO
            val toBuy = ShoppingMerger.toBuy(quantity, atHome)
            val purchase = CostCalculator.purchase(
                needed = toBuy,
                unit = item.unit,
                product = ProductPricing(
                    id = 0,
                    name = item.name,
                    packQuantity = packQuantity,
                    packUnit = item.packUnit ?: item.unit,
                    packPrice = price,
                    currency = "RUB"
                )
            )
            val cost = purchase.expectedCost ?: return null
            total = total.add(cost)
        }
        return total
    }

    // ------------------------------------------------------------------ рецепты

    private fun recipesPreview(packet: SharePacket, currency: String): String {
        val sb = StringBuilder()
        packet.recipes.forEachIndexed { index, recipe ->
            if (index > 0) sb.appendLine()
            sb.appendLine("Рецепт «${recipe.name}»")
            val facts = buildList {
                val minutes = recipe.prepMinutes + recipe.cookMinutes
                if (minutes > 0) add("$minutes мин")
                if (recipe.servings > 0) add("${recipe.servings} порц.")
                recipe.category?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (facts.isNotEmpty()) sb.appendLine(facts.joinToString(" · "))
            recipe.description.takeIf { it.isNotBlank() }?.let {
                sb.appendLine(it)
                sb.appendLine()
            }
            if (recipe.ingredients.isNotEmpty()) {
                sb.appendLine("Ингредиенты:")
                recipe.ingredients.forEach { ingredient ->
                    val quantity = ShareCodec.parseQuantity(ingredient.quantity) ?: BigDecimal.ZERO
                    val mark = if (ingredient.toTaste) "" else "• "
                    val tail = if (ingredient.toTaste) " — по вкусу" else ""
                    sb.appendLine(
                        "$mark${ingredient.name} — ${ShoppingMerger.prettyQuantity(quantity)} " +
                            "${Units.title(ingredient.unit)}$tail"
                    )
                }
                sb.appendLine()
            }
            if (recipe.steps.isNotEmpty()) {
                sb.appendLine("Шаги:")
                recipe.steps.forEachIndexed { stepIndex, step ->
                    val title = step.title.takeIf { it.isNotBlank() }
                    sb.appendLine("${stepIndex + 1}. ${title ?: step.description}")
                    if (!title.isNullOrBlank() && step.description.isNotBlank()) {
                        sb.appendLine("   ${step.description}")
                    }
                }
                sb.appendLine()
            }
            recipe.tips.filter { it.isNotBlank() }.forEach { sb.appendLine("Совет: $it") }
        }
        sb.appendLine()
        sb.append(HINT)
        return sb.toString()
    }

    // -------------------------------------------------------------------- цены

    private fun pricesPreview(packet: SharePacket, currency: String): String {
        val sb = StringBuilder()
        sb.appendLine("Цены на продукты (${packet.prices.size})")
        packet.prices.forEach { price ->
            val amount = ShareCodec.parseQuantity(price.packPrice)
            val packQuantity = ShareCodec.parseQuantity(price.packQuantity) ?: BigDecimal.ONE
            val line = buildString {
                append("• ${price.name}")
                if (amount != null) {
                    append(" — ${Money.format(amount, price.currency.ifBlank { currency })}")
                    append(" за ${ShoppingMerger.prettyQuantity(packQuantity)} ${Units.title(price.packUnit)}")
                }
                price.store?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                price.manufacturer?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
            }
            sb.appendLine(line)
        }
        sb.appendLine()
        sb.append(HINT)
        return sb.toString()
    }
}
