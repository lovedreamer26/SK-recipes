package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class UnitsTest {

    @Test
    fun `килограмм переводится в граммы`() {
        val result = Units.convert(BigDecimal("1"), "kg", "g")
        assertEquals(0, result!!.compareTo(BigDecimal("1000")))
    }

    @Test
    fun `литр переводится в миллилитры`() {
        val result = Units.convert(BigDecimal("1"), "l", "ml")
        assertEquals(0, result!!.compareTo(BigDecimal("1000")))
    }

    @Test
    fun `миллиграммы переводятся в граммы`() {
        val result = Units.convert(BigDecimal("500"), "mg", "g")
        assertEquals(0, result!!.compareTo(BigDecimal("0.5")))
    }

    @Test
    fun `масса не переводится в объём`() {
        assertNull(Units.convert(BigDecimal("100"), "g", "ml"))
        assertFalse(Units.compatible("g", "ml"))
    }

    @Test
    fun `штуки не переводятся в упаковки`() {
        assertNull(Units.convert(BigDecimal("2"), "pcs", "pack"))
    }

    @Test
    fun `кулинарные меры переводятся в миллилитры`() {
        val result = Units.convert(BigDecimal("1"), "tbsp", "ml")
        assertEquals(0, result!!.compareTo(BigDecimal("15")))
    }

    @Test
    fun `пользовательский коэффициент переопределяет пересчёт`() {
        val result = Units.convert(BigDecimal("1"), "tbsp", "ml", mapOf("tbsp" to BigDecimal("20")))
        assertEquals(0, result!!.compareTo(BigDecimal("20")))
    }

    @Test
    fun `по вкусу не конвертируется`() {
        assertNull(Units.convert(BigDecimal("1"), "taste", "g"))
        assertFalse(Units.compatible("taste", "g"))
    }

    @Test
    fun `поддерживаются все единицы из технического задания`() {
        val required = listOf(
            "g", "kg", "mg", "ml", "l", "pcs", "pack", "bunch", "clove",
            "tsp", "tbsp", "cup", "pinch", "taste"
        )
        required.forEach { assertTrue("Нет единицы $it", Units.isValid(it)) }
    }

    @Test
    fun `базовая единица определяется по семейству`() {
        assertEquals("g", Units.baseUnitOf(UnitFamily.MASS))
        assertEquals("ml", Units.baseUnitOf(UnitFamily.VOLUME))
    }
}

class MoneyTest {

    @Test
    fun `деньги округляются до двух знаков`() {
        assertEquals(0, Money.round(BigDecimal("120.456")).compareTo(BigDecimal("120.46")))
        assertEquals(0, Money.round(BigDecimal("120.454")).compareTo(BigDecimal("120.45")))
    }

    @Test
    fun `форматирование с разделителем разрядов`() {
        assertEquals("1 234,50 ₽", Money.format(BigDecimal("1234.5"), "RUB"))
        assertEquals("—", Money.format(null, "RUB"))
    }

    @Test
    fun `парсинг принимает запятую как разделитель`() {
        assertEquals(0, Money.parse("1234,5")!!.compareTo(BigDecimal("1234.5")))
        assertNull(Money.parse("abc"))
    }
}
