package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Позиция списка покупок в виде, пригодном для объединения. */
data class MergeItem(
    val productId: Long?,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val packQuantity: BigDecimal? = null,
    val packUnit: String? = null,
    val packPrice: BigDecimal? = null
)

object ShoppingMerger {

    /**
     * Объединение одинаковых продуктов.
     * Объединяются только однозначно сопоставленные позиции с совместимыми единицами.
     */
    fun merge(existing: List<MergeItem>, incoming: List<MergeItem>): List<MergeItem> {
        val result = existing.map { it.copy() }.toMutableList()
        for (item in incoming) {
            val index = result.indexOfFirst { canMerge(it, item) }
            if (index >= 0) {
                val target = result[index]
                val converted = Units.convert(item.quantity, item.unit, target.unit)
                val total = if (converted != null) target.quantity.add(converted) else target.quantity.add(item.quantity)
                result[index] = target.copy(
                    quantity = total,
                    packPrice = item.packPrice ?: target.packPrice,
                    packQuantity = item.packQuantity ?: target.packQuantity,
                    packUnit = item.packUnit ?: target.packUnit
                )
            } else {
                result += item
            }
        }
        return result
    }

    /** Пригодны ли позиции для объединения. */
    fun canMerge(a: MergeItem, b: MergeItem): Boolean {
        val sameProduct = a.productId != null && b.productId != null && a.productId == b.productId
        val sameName = a.productId == null && b.productId == null &&
            ProductMatcher.normalize(a.name) == ProductMatcher.normalize(b.name)
        val nameLink = (a.productId == null || b.productId == null) &&
            ProductMatcher.normalize(a.name) == ProductMatcher.normalize(b.name)
        if (!sameProduct && !sameName && !nameLink) return false
        return Units.compatible(a.unit, b.unit)
    }

    /** Количество, которое нужно купить: минус то, что уже есть дома. */
    fun toBuy(needed: BigDecimal, atHome: BigDecimal): BigDecimal {
        val diff = needed.subtract(atHome)
        return if (diff.signum() < 0) BigDecimal.ZERO else diff
    }

    /** Округление количества до «человеческого» вида: 1.5 кг → 1,5 кг. */
    fun prettyQuantity(quantity: BigDecimal): String =
        quantity.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}
