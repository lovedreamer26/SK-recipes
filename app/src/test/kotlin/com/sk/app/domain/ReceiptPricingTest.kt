package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Приведение цены чека к упаковке продукта.
 *
 * Главный случай: продукт создан из ингредиента рецепта, поэтому его упаковка —
 * «1 г», «1 мл». Это мера, а не розничная упаковка. Пересчитывать в неё цену
 * чека бессмысленно: из 146,73 ₽ за килограмм яблок получалось 0,15 ₽.
 * Для таких продуктов чек знает настоящий размер упаковки.
 */
class ReceiptPricingTest {

    private fun item(
        price: String,
        packQuantity: String = "1",
        packUnit: String = "pcs",
        quantity: String = "1"
    ) = ReceiptJson.Item(
        name = "Товар",
        quantity = BigDecimal(quantity),
        unit = packUnit,
        packQuantity = BigDecimal(packQuantity),
        packUnit = packUnit,
        price = BigDecimal(price)
    )

    private fun pack(
        quantity: String,
        unit: String,
        price: String? = null
    ) = ReceiptPricing.Pack(
        quantity = BigDecimal(quantity),
        unit = unit,
        price = price?.let { BigDecimal(it) }
    )

    @Test
    fun упаковкаПоУмолчаниюОпределяетсяПоОтсутствиюЦены() {
        assertTrue(ReceiptPricing.isDefaultPack(pack("1", "g")))
        assertFalse("С ценой упаковка задана явно", ReceiptPricing.isDefaultPack(pack("1", "g", "12.00")))
        assertFalse("Размер больше единицы — упаковка задана", ReceiptPricing.isDefaultPack(pack("2", "g")))
    }

    @Test
    fun упаковкаПоУмолчаниюЗаменяетсяУпаковкойЧека() {
        // Продукт из рецепта: «Яблоко», упаковка 1 г, цены нет.
        val plan = ReceiptPricing.plan(
            item = item(price = "146.73", packQuantity = "1", packUnit = "kg"),
            pack = pack("1", "g")
        )

        assertEquals(0, plan.price.compareTo(BigDecimal("146.73")))
        assertEquals(0, plan.packQuantity.compareTo(BigDecimal("1")))
        assertEquals("kg", plan.packUnit)
        assertTrue("Упаковка должна обновиться", plan.packChanged)
    }

    @Test
    fun явнаяУпаковкаПересчитываетЦенуЧека() {
        // В базе молоко в литровой упаковке, в чеке — 900 мл за 179,80.
        val plan = ReceiptPricing.plan(
            item = item(price = "179.80", packQuantity = "900", packUnit = "ml"),
            pack = pack("1000", "ml", "190.00")
        )

        assertEquals(0, plan.price.compareTo(BigDecimal("199.78")))
        assertEquals(0, plan.packQuantity.compareTo(BigDecimal("1000")))
        assertEquals("ml", plan.packUnit)
        assertFalse("Упаковка задана явно — менять её нельзя", plan.packChanged)
    }

    @Test
    fun несовместимыеЕдиницыОставляютЦенуЧека() {
        val plan = ReceiptPricing.plan(
            item = item(price = "146.73", packQuantity = "1", packUnit = "kg"),
            pack = pack("1", "pcs", "45.00")
        )

        assertEquals(0, plan.price.compareTo(BigDecimal("146.73")))
        assertEquals("pcs", plan.packUnit)
        assertFalse(plan.packChanged)
    }

    @Test
    fun новыйПродуктБерётУпаковкуИЦенуЧека() {
        val plan = ReceiptPricing.plan(
            item = item(price = "74.69", packQuantity = "5", packUnit = "l"),
            pack = null
        )

        assertEquals(0, plan.price.compareTo(BigDecimal("74.69")))
        assertEquals(0, plan.packQuantity.compareTo(BigDecimal("5")))
        assertEquals("l", plan.packUnit)
    }

    @Test
    fun упаковкаПоУмолчаниюМеняетЦенуНаЦенуЧека() {
        // Вода в базе: упаковка 1 л по умолчанию. В чеке — 5 л за 74,69.
        val plan = ReceiptPricing.plan(
            item = item(price = "74.69", packQuantity = "5", packUnit = "l"),
            pack = pack("1", "l")
        )

        assertEquals(0, plan.price.compareTo(BigDecimal("74.69")))
        assertEquals(0, plan.packQuantity.compareTo(BigDecimal("5")))
        assertEquals("l", plan.packUnit)
        assertTrue(plan.packChanged)
    }

    @Test
    fun ценаОкругляетсяДоКопеек() {
        val plan = ReceiptPricing.plan(
            item = item(price = "74.699", packQuantity = "1", packUnit = "pcs"),
            pack = null
        )

        assertEquals(0, plan.price.compareTo(BigDecimal("74.70")))
    }
}
