package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Единицы измерения в списке покупок.
 *
 * Проверяются без базы: на устройстве те же правила сверяются с настоящей
 * базой и с интерфейсом.
 */
class ShoppingUnitsTest {

    @Test
    fun шестьЕдиницДляБыстрогоВыбора() {
        assertEquals(6, ShoppingUnits.QUICK.size)
        assertEquals(
            listOf("pcs", "pack", "kg", "g", "l", "ml"),
            ShoppingUnits.QUICK.map { it.code }
        )
    }

    @Test
    fun поУмолчаниюШтуки() {
        assertEquals("pcs", ShoppingUnits.DEFAULT_CODE)
        assertEquals("Штуки (шт.)", ShoppingUnits.fullTitle(ShoppingUnits.DEFAULT_CODE))
        assertEquals("шт.", ShoppingUnits.title("pcs"))
    }

    @Test
    fun подписиЕдиниц() {
        assertEquals("пач.", ShoppingUnits.title("pack"))
        assertEquals("кг", ShoppingUnits.title("kg"))
        assertEquals("г", ShoppingUnits.title("g"))
        assertEquals("л", ShoppingUnits.title("l"))
        assertEquals("мл", ShoppingUnits.title("ml"))
    }

    @Test
    fun стараяЕдиницаОстаётсяКакБыла() {
        // Единицы, которых нет в коротком списке, показываются по-старому.
        assertEquals("пучок", ShoppingUnits.title("bunch"))
        assertEquals("ч.л.", ShoppingUnits.title("tsp"))
    }

    @Test
    fun дляЦелыхЕдиницТолькоЦелыеЧисла() {
        assertFalse(ShoppingUnits.allowsFractional("pcs"))
        assertFalse(ShoppingUnits.allowsFractional("pack"))
        assertNull(ShoppingUnits.parseQuantity("0,5", "pcs"))
        assertNull(ShoppingUnits.parseQuantity("1,5", "pack"))
        assertEquals(BigDecimal("2"), ShoppingUnits.parseQuantity("2", "pcs"))
    }

    @Test
    fun дляВесаИОбъемаДробныеДопустимы() {
        assertTrue(ShoppingUnits.allowsFractional("kg"))
        assertTrue(ShoppingUnits.allowsFractional("l"))
        assertTrue(ShoppingUnits.allowsFractional("g"))
        assertTrue(ShoppingUnits.allowsFractional("ml"))
        assertEquals("0.5", ShoppingUnits.parseQuantity("0,5", "kg")?.toPlainString())
        assertEquals("1.5", ShoppingUnits.parseQuantity("1,5", "l")?.toPlainString())
        assertEquals("300", ShoppingUnits.parseQuantity("300", "g")?.toPlainString())
    }

    @Test
    fun нольИМусорОтклоняются() {
        assertNull(ShoppingUnits.parseQuantity("0", "kg"))
        assertNull(ShoppingUnits.parseQuantity("-1", "kg"))
        assertNull(ShoppingUnits.parseQuantity("", "kg"))
        assertNull(ShoppingUnits.parseQuantity("много", "kg"))
    }

    @Test
    fun запасСкладываетсяВОднойЕдинице() {
        assertEquals(
            BigDecimal("5"),
            ShoppingUnits.addStock(BigDecimal("3"), "pcs", BigDecimal("2"), "pcs")
        )
    }

    @Test
    fun пустойЗапасБерётЕдиницуПозиции() {
        assertEquals(
            BigDecimal("2"),
            ShoppingUnits.addStock(BigDecimal.ZERO, "", BigDecimal("2"), "kg")
        )
    }

    @Test
    fun несовместимыеЕдиницыНеОбъединяются() {
        assertNull(ShoppingUnits.addStock(BigDecimal("3"), "pcs", BigDecimal("2"), "kg"))
    }

    @Test
    fun совместимыеЕдиницыПереводятся() {
        // 500 г и 1 кг — одно семейство: запас переводится в граммы.
        assertEquals(
            BigDecimal("1500"),
            ShoppingUnits.addStock(BigDecimal("500"), "g", BigDecimal("1"), "kg")
        )
    }
}
