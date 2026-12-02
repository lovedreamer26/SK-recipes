package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Товарные данные, нужные для расчёта цены. */
data class ProductPricing(
    val id: Long,
    val name: String,
    val packQuantity: BigDecimal,
    val packUnit: String,
    val packPrice: BigDecimal?,
    val currency: String
)

/** Ингредиент рецепта в виде, пригодном для расчёта. */
data class IngredientPricing(
    val id: Long,
    val name: String,
    val baseQuantity: BigDecimal,
    val unit: String,
    /** Ручная стоимость ингредиента (имеет приоритет над базой продуктов). */
    val manualCost: BigDecimal?,
    val product: ProductPricing?,
    /** Пользовательский коэффициент: 1 единица ингредиента = N единиц упаковки продукта. */
    val customFactor: BigDecimal?,
    val isToTaste: Boolean = false
)

data class RecipePricingInput(
    val baseServings: Int,
    val ingredients: List<IngredientPricing>
)

/** Ингредиент после масштабирования. */
data class ScaledIngredient(
    val id: Long,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val cost: BigDecimal?,
    val isToTaste: Boolean,
    val hasProduct: Boolean,
    val isOptional: Boolean
)

/** Результат расчёта себестоимости блюда. */
data class RecipeCost(
    val totalCost: BigDecimal,
    val missingCount: Int,
    val isComplete: Boolean,
    val servings: Int,
    val portionCost: BigDecimal?,
    val items: List<ScaledIngredient>
) {
    val hasAnyCost: Boolean get() = items.any { it.cost != null }
}

/** Расчёт закупки целых упаковок. */
data class PurchaseInfo(
    val packsNeeded: Int,
    val purchasedQuantity: BigDecimal?,
    val remainder: BigDecimal?,
    val expectedCost: BigDecimal?,
    val unit: String,
    val compatible: Boolean
)

object CostCalculator {

    private val QUANTITY_SCALE = 4
    private val MONEY_SCALE = 6

    /** Коэффициент масштабирования: newServings / baseServings. */
    fun scaleFactor(baseServings: Int, newServings: Int): BigDecimal {
        require(baseServings > 0) { "baseServings must be > 0" }
        require(newServings > 0) { "newServings must be > 0" }
        return BigDecimal(newServings).divide(BigDecimal(baseServings), 8, RoundingMode.HALF_UP)
    }

    /** Масштабированное количество ингредиента. */
    fun scaleQuantity(quantity: BigDecimal, baseServings: Int, newServings: Int): BigDecimal {
        val factor = scaleFactor(baseServings, newServings)
        return quantity.multiply(factor).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP).stripTrailingZeros()
    }

    /**
     * Стоимость ингредиента.
     *
     * Приоритеты:
     *  1. Ручная стоимость ингредиента (масштабируется вместе с порциями).
     *  2. Цена упаковки продукта: цена × используемое количество / количество в упаковке.
     *  3. null — цена неизвестна, расчёт считается неполным.
     */
    fun ingredientCost(
        scaledQuantity: BigDecimal,
        baseQuantity: BigDecimal,
        unit: String,
        product: ProductPricing?,
        manualCost: BigDecimal?,
        scale: BigDecimal,
        customFactor: BigDecimal?,
        overrides: Map<String, BigDecimal>
    ): BigDecimal? {
        manualCost?.let { return it.multiply(scale).setScale(MONEY_SCALE, RoundingMode.HALF_UP) }
        if (product == null) return null
        val packPrice = product.packPrice ?: return null
        if (product.packQuantity.signum() <= 0) return null

        val converted = Units.convert(scaledQuantity, unit, product.packUnit, overrides)
        val quantityInPackUnits = converted ?: customFactor?.let { scaledQuantity.multiply(it) } ?: return null
        if (quantityInPackUnits.signum() < 0) return null

        return packPrice.multiply(quantityInPackUnits)
            .divide(product.packQuantity, MONEY_SCALE, RoundingMode.HALF_UP)
    }

    /** Полный расчёт блюда на указанное количество порций. */
    fun calculate(
        input: RecipePricingInput,
        servings: Int,
        overrides: Map<String, BigDecimal> = emptyMap()
    ): RecipeCost {
        val base = input.baseServings.coerceAtLeast(1)
        val scale = scaleFactor(base, servings.coerceAtLeast(1))

        var total = BigDecimal.ZERO
        var missing = 0
        val items = input.ingredients.map { ing ->
            val scaled = scaleQuantity(ing.baseQuantity, base, servings)
            val cost = if (ing.isToTaste) null else ingredientCost(
                scaledQuantity = scaled,
                baseQuantity = ing.baseQuantity,
                unit = ing.unit,
                product = ing.product,
                manualCost = ing.manualCost,
                scale = scale,
                customFactor = ing.customFactor,
                overrides = overrides
            )
            if (cost == null) missing++ else total = total.add(cost)
            ScaledIngredient(
                id = ing.id,
                name = ing.name,
                quantity = scaled,
                unit = ing.unit,
                cost = cost,
                isToTaste = ing.isToTaste,
                hasProduct = ing.product != null,
                isOptional = false
            )
        }

        val portion = if (servings > 0) total.divide(BigDecimal(servings), MONEY_SCALE, RoundingMode.HALF_UP) else null
        return RecipeCost(
            totalCost = total,
            missingCount = missing,
            isComplete = missing == 0,
            servings = servings,
            portionCost = portion,
            items = items
        )
    }

    /**
     * Стоимость закупки целых упаковок.
     * needed — требуемое количество, unit — его единица, product — данные о продукте.
     */
    fun purchase(
        needed: BigDecimal,
        unit: String,
        product: ProductPricing?,
        overrides: Map<String, BigDecimal> = emptyMap()
    ): PurchaseInfo {
        if (product == null || product.packQuantity.signum() <= 0) {
            return PurchaseInfo(0, null, null, null, unit, compatible = false)
        }
        val packPrice = product.packPrice
        val converted = Units.convert(needed, unit, product.packUnit, overrides)
        if (converted == null) {
            return PurchaseInfo(0, null, null, null, unit, compatible = false)
        }
        val packs = ceilDiv(converted, product.packQuantity)
        val purchased = product.packQuantity.multiply(BigDecimal(packs))
        val remainder = purchased.subtract(converted)
        val expected = packPrice?.let { it.multiply(BigDecimal(packs)).setScale(MONEY_SCALE, RoundingMode.HALF_UP) }
        return PurchaseInfo(
            packsNeeded = packs,
            purchasedQuantity = purchased,
            remainder = remainder,
            expectedCost = expected,
            unit = product.packUnit,
            compatible = true
        )
    }

    /** Количество целых упаковок с округлением вверх. */
    fun ceilDiv(needed: BigDecimal, packQuantity: BigDecimal): Int {
        if (packQuantity.signum() <= 0) return 0
        val ratio = needed.divide(packQuantity, 6, RoundingMode.HALF_UP)
        return ratio.setScale(0, RoundingMode.CEILING).toInt().coerceAtLeast(0)
    }
}
