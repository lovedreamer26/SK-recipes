package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Цена позиции чека, приведённая к упаковке продукта.
 *
 * Цена в чеке — это цена **одной упаковки**, как она напечатана. Продукт в
 * каталоге тоже описывается упаковкой: сколько товара в ней и в каких
 * единицах. Поэтому цена чека и упаковка продукта должны быть приведены
 * к одному виду.
 *
 * Важный случай — продукты, созданные из ингредиентов рецепта. Их упаковка
 * «1 г», «1 мл» — это мера, а не розничная упаковка: пересчитывать в неё
 * цену чека бессмысленно (из 146,73 ₽ за килограмм яблок получалось
 * 0,15 ₽ за грамм). Для таких продуктов чек знает настоящий размер
 * упаковки, поэтому упаковка и цена берутся из чека как есть.
 */
object ReceiptPricing {

    /** Упаковка продукта: размер, единица измерения и известная цена. */
    data class Pack(
        val quantity: BigDecimal,
        val unit: String,
        val price: BigDecimal?
    )

    /** Результат: новая цена и новая упаковка продукта. */
    data class Result(
        val price: BigDecimal,
        val packQuantity: BigDecimal,
        val packUnit: String,
        /** Упаковка продукта меняется на упаковку из чека. */
        val packChanged: Boolean
    )

    /**
     * Упаковка задана по умолчанию: продукт создан из ингредиента рецепта,
     * поэтому размер упаковки — это мера, а не то, что продают в магазине.
     */
    fun isDefaultPack(pack: Pack): Boolean =
        pack.price == null && pack.quantity.compareTo(BigDecimal.ONE) == 0

    /**
     * План изменения продукта под позицию чека.
     *
     * @param item позиция чека: цена — за одну упаковку чека.
     * @param pack упаковка найденного продукта; `null` — продукта нет в базе.
     */
    fun plan(item: ReceiptJson.Item, pack: Pack?): Result {
        val receiptPrice = item.price.setScale(2, RoundingMode.HALF_UP)
        if (pack == null) {
            return Result(
                price = receiptPrice,
                packQuantity = item.packQuantity,
                packUnit = item.packUnit,
                packChanged = false
            )
        }
        // Упаковка по умолчанию: настоящий размер упаковки известен из чека.
        if (isDefaultPack(pack)) {
            return Result(
                price = receiptPrice,
                packQuantity = item.packQuantity,
                packUnit = item.packUnit,
                packChanged = true
            )
        }
        // Упаковка задана: цена чека пересчитывается под неё.
        return Result(
            price = priceForPack(item, pack),
            packQuantity = pack.quantity,
            packUnit = pack.unit,
            packChanged = false
        )
    }

    /**
     * Цена чека, пересчитанная под упаковку продукта.
     *
     * Цена в чеке относится к упаковке из чека. Если упаковки измеряются
     * той же величиной (например, в граммах), цена переводится через цену
     * за базовую единицу. Иначе цена чека берётся как есть.
     */
    private fun priceForPack(item: ReceiptJson.Item, pack: Pack): BigDecimal {
        val receiptUnit = Units.byCode(item.packUnit) ?: return item.price
        val productUnit = Units.byCode(pack.unit) ?: return item.price
        if (receiptUnit.family != productUnit.family) return item.price

        val receiptBase = Units.convert(
            item.packQuantity,
            item.packUnit,
            Units.baseUnitOf(receiptUnit.family)
        ) ?: return item.price
        if (receiptBase.signum() <= 0) return item.price

        val productBase = Units.convert(
            pack.quantity,
            pack.unit,
            Units.baseUnitOf(productUnit.family)
        ) ?: return item.price
        if (productBase.signum() <= 0) return item.price

        val pricePerBase = item.price.divide(receiptBase, 6, RoundingMode.HALF_UP)
        return pricePerBase.multiply(productBase).setScale(2, RoundingMode.HALF_UP)
    }
}
