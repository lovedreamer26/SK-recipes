package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CostCalculatorTest {

    private fun product(
        id: Long = 1,
        packQuantity: String = "1000",
        packUnit: String = "g",
        packPrice: String = "150"
    ) = ProductPricing(
        id = id,
        name = "Рис",
        packQuantity = BigDecimal(packQuantity),
        packUnit = packUnit,
        packPrice = BigDecimal(packPrice),
        currency = "RUB"
    )

    private fun ingredient(
        id: Long = 1,
        quantity: String = "200",
        unit: String = "g",
        product: ProductPricing? = null,
        manualCost: BigDecimal? = null,
        toTaste: Boolean = false
    ) = IngredientPricing(
        id = id,
        name = "Рис",
        baseQuantity = BigDecimal(quantity),
        unit = unit,
        manualCost = manualCost,
        product = product,
        customFactor = null,
        isToTaste = toTaste
    )

    /** Сценарий 14: 200 г из упаковки 1 кг за 150 ₽ = 30 ₽. */
    @Test
    fun `стоимость ингредиента считается от цены упаковки`() {
        val cost = CostCalculator.ingredientCost(
            scaledQuantity = BigDecimal("200"),
            baseQuantity = BigDecimal("200"),
            unit = "g",
            product = product(),
            manualCost = null,
            scale = BigDecimal.ONE,
            customFactor = null,
            overrides = emptyMap()
        )
        assertNotNull(cost)
        assertEquals(BigDecimal("30.000000"), cost)
    }

    /** Сценарий 15: сумма 480 ₽ на 4 порции = 120 ₽ (пример из ТЗ). */
    @Test
    fun `стоимость порции делит блюдо на число порций`() {
        val input = RecipePricingInput(
            baseServings = 4,
            ingredients = listOf(
                ingredient(1, "500", "g", product(1, "1000", "g", "400")),   // 200 ₽
                ingredient(2, "400", "g", product(2, "1000", "g", "200")),    // 80 ₽
                ingredient(3, "200", "ml", product(3, "1000", "ml", "500")),  // 100 ₽
                ingredient(4, "200", "g", product(4, "1000", "g", "350")),    // 70 ₽
                ingredient(5, "30", "g", product = null, manualCost = BigDecimal("30")) // 30 ₽
            )
        )
        val cost = CostCalculator.calculate(input, servings = 4)
        assertEquals(BigDecimal("480.000000"), cost.totalCost)
        assertEquals(BigDecimal("120.000000"), cost.portionCost)
        assertTrue(cost.isComplete)
        assertEquals(0, cost.missingCount)
    }

    /** Сценарий 16: 500 г на 4 порции превращаются в 750 г на 6 порций. */
    @Test
    fun `масштабирование пересчитывает количество ингредиентов`() {
        val scaled = CostCalculator.scaleQuantity(BigDecimal("500"), baseServings = 4, newServings = 6)
        assertEquals(0, scaled.compareTo(BigDecimal("750")))

        val scaledMilk = CostCalculator.scaleQuantity(BigDecimal("200"), baseServings = 4, newServings = 6)
        assertEquals(0, scaledMilk.compareTo(BigDecimal("300")))
    }

    @Test
    fun `масштабирование порций сохраняет стоимость порции`() {
        val input = RecipePricingInput(
            baseServings = 4,
            ingredients = listOf(
                ingredient(1, "500", "g", product(1, "1000", "g", "400")),
                ingredient(2, "400", "g", product(2, "1000", "g", "200")),
                ingredient(3, "200", "ml", product(3, "1000", "ml", "500")),
                ingredient(4, "200", "g", product(4, "1000", "g", "350")),
                ingredient(5, "30", "g", product = null, manualCost = BigDecimal("30"))
            )
        )
        val base = CostCalculator.calculate(input, servings = 4)
        val scaled = CostCalculator.calculate(input, servings = 6)
        assertEquals(BigDecimal("480.000000"), base.totalCost)
        assertEquals(BigDecimal("720.000000"), scaled.totalCost)
        assertEquals(0, base.portionCost!!.compareTo(scaled.portionCost!!))
    }

    /** Сценарий 17: при отсутствии цены расчёт считается неполным. */
    @Test
    fun `неполный расчёт отмечается при отсутствии цены`() {
        val input = RecipePricingInput(
            baseServings = 4,
            ingredients = listOf(
                ingredient(1, "500", "g", product(1, "1000", "g", "400")),
                ingredient(2, "100", "g", product = null)
            )
        )
        val cost = CostCalculator.calculate(input, servings = 4)
        assertEquals(1, cost.missingCount)
        assertTrue(!cost.isComplete)
        assertEquals(BigDecimal("200.000000"), cost.totalCost)
    }

    /** Ингредиент «по вкусу» не получает нулевую стоимость автоматически. */
    @Test
    fun `по вкусу не считается нулевой стоимостью`() {
        val input = RecipePricingInput(
            baseServings = 2,
            ingredients = listOf(
                ingredient(1, "1", "taste", product = null, toTaste = true)
            )
        )
        val cost = CostCalculator.calculate(input, servings = 2)
        assertEquals(1, cost.missingCount)
        assertTrue(!cost.isComplete)
    }

    /** Ручная стоимость имеет приоритет над базой продуктов. */
    @Test
    fun `ручная стоимость приоритетнее цены из базы`() {
        val cost = CostCalculator.ingredientCost(
            scaledQuantity = BigDecimal("200"),
            baseQuantity = BigDecimal("200"),
            unit = "g",
            product = product(),
            manualCost = BigDecimal("42"),
            scale = BigDecimal.ONE,
            customFactor = null,
            overrides = emptyMap()
        )
        assertEquals(0, cost!!.compareTo(BigDecimal("42.000000")))
    }

    /** Сценарий 19: несовместимые единицы не конвертируются. */
    @Test
    fun `несовместимые единицы не дают цены`() {
        val cost = CostCalculator.ingredientCost(
            scaledQuantity = BigDecimal("200"),
            baseQuantity = BigDecimal("200"),
            unit = "g",
            product = product(packUnit = "ml"),
            manualCost = null,
            scale = BigDecimal.ONE,
            customFactor = null,
            overrides = emptyMap()
        )
        assertNull(cost)
    }

    /** Сценарий 22: 1200 г при упаковке 500 г = 3 упаковки. */
    @Test
    fun `количество упаковок округляется вверх`() {
        val purchase = CostCalculator.purchase(
            needed = BigDecimal("1200"),
            unit = "g",
            product = product(packQuantity = "500", packPrice = "200")
        )
        assertEquals(3, purchase.packsNeeded)
        assertEquals(0, purchase.purchasedQuantity!!.compareTo(BigDecimal("1500")))
        assertEquals(0, purchase.remainder!!.compareTo(BigDecimal("300")))
        assertEquals(0, purchase.expectedCost!!.compareTo(BigDecimal("600.000000")))
    }

    @Test
    fun `упаковки не покупаются если товара достаточно дома`() {
        val purchase = CostCalculator.purchase(
            needed = BigDecimal("100"),
            unit = "g",
            product = product(packQuantity = "1000", packPrice = "150")
        )
        assertEquals(1, purchase.packsNeeded)
    }

    @Test
    fun `количество порций не может быть нулевым`() {
        var failed = false
        try {
            CostCalculator.scaleFactor(0, 4)
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }
}
