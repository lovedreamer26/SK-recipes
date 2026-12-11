package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

/**
 * Денежные суммы раздела «Финансы».
 *
 * Суммы хранятся в целых мин. единицах: проверяем разбор, формат и то, что
 * дробная часть не теряется.
 */
class FinanceMoneyTest {

    @Test
    fun `разбирает целую сумму`() {
        assertEquals(4850000L, FinanceMoney.parse("48500"))
        assertEquals(4850000L, FinanceMoney.parse("48 500"))
        assertEquals(4850000L, FinanceMoney.parse("48 500 ₽"))
    }

    @Test
    fun `разбирает сумму с копейками`() {
        assertEquals(4850050L, FinanceMoney.parse("48 500,50"))
        assertEquals(4850050L, FinanceMoney.parse("48500.50"))
    }

    @Test
    fun `разбирает отрицательную сумму`() {
        assertEquals(-120000L, FinanceMoney.parse("-1200"))
        assertEquals(-120050L, FinanceMoney.parse("-1 200,50"))
    }

    @Test
    fun `не разбирает мусор`() {
        assertNull(FinanceMoney.parse(""))
        assertNull(FinanceMoney.parse("abc"))
        assertNull(FinanceMoney.parse("1 2 3 x"))
    }

    @Test
    fun `округляет копейки в большую сторону`() {
        assertEquals(101L, FinanceMoney.parse("1,005"))
        assertEquals(100L, FinanceMoney.parse("1,004"))
    }

    @Test
    fun `форматирует сумму без копеек`() {
        assertEquals("48 500 ₽", FinanceMoney.format(4850000L, "RUB"))
    }

    @Test
    fun `форматирует сумму с копейками`() {
        assertEquals("48 500,50 ₽", FinanceMoney.format(4850050L, "RUB"))
    }

    @Test
    fun `форматирует отрицательную сумму`() {
        assertEquals("-1 200 ₽", FinanceMoney.format(-120000L, "RUB"))
    }

    @Test
    fun `переводит десятичную дробь в мин единицы без потерь`() {
        assertEquals(123456L, FinanceMoney.fromDecimal(BigDecimal("1234.56")))
        assertEquals(BigDecimal("1234.56"), FinanceMoney.toDecimal(123456L))
    }

    @Test
    fun `компактная запись укладывается в короткую подпись`() {
        assertEquals("+3,5к", FinanceMoney.formatCompact(350000L))
        assertEquals("+60к", FinanceMoney.formatCompact(6000000L))
        assertEquals("+1,3млн", FinanceMoney.formatCompact(125000000L))
        assertEquals("+500", FinanceMoney.formatCompact(50000L))
    }
}
