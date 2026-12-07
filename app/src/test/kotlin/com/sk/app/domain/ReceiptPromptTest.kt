package com.sk.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Автоматические тесты промта распознавания чека.
 */
class ReceiptPromptTest {

    @Test
    fun промтСодержитСхемуОтвета() {
        val prompt = ReceiptPrompt.buildPrompt()
        assertTrue(prompt.contains("\"schema_version\""))
        assertTrue(prompt.contains("\"items\""))
        assertTrue(prompt.contains("\"pack_quantity\""))
        assertTrue(prompt.contains("\"pack_unit\""))
        assertTrue(prompt.contains("\"price\""))
    }

    @Test
    fun промтОбъясняетПринципыРазбора() {
        val prompt = ReceiptPrompt.buildPrompt().lowercase()
        assertTrue(prompt.contains("каждая строка чека"))
        assertTrue(prompt.contains("цена одной упаковки"))
        assertTrue(prompt.contains("не выдумывай"))
    }

    @Test
    fun промтПеречисляетЕдиницыИКатегории() {
        val prompt = ReceiptPrompt.buildPrompt()
        ReceiptPrompt.UNITS.forEach { unit ->
            assertTrue("В промте должны быть единицы: $unit", prompt.contains(unit))
        }
        assertTrue(prompt.contains("Молочные продукты"))
        assertTrue(prompt.contains("Крупы"))
    }

    @Test
    fun магазинПопадаетВПромт() {
        val prompt = ReceiptPrompt.buildPrompt(store = "Пятёрочка")
        assertTrue(prompt.contains("Пятёрочка"))
    }

    @Test
    fun существующиеПродуктыПопадаютВПромт() {
        val prompt = ReceiptPrompt.buildPrompt(existingProducts = listOf("Молоко 3,2%", "Хлеб ржаной"))
        assertTrue(prompt.contains("Молоко 3,2%"))
        assertTrue(prompt.contains("Хлеб ржаной"))
        assertTrue(prompt.contains("ПРОДУКТЫ, КОТОРЫЕ УЖЕ ЕСТЬ В ПРИЛОЖЕНИИ"))
    }

    @Test
    fun безПродуктовБлокСпискаНеДобавляется() {
        val prompt = ReceiptPrompt.buildPrompt()
        assertFalse(prompt.contains("ПРОДУКТЫ, КОТОРЫЕ УЖЕ ЕСТЬ В ПРИЛОЖЕНИИ"))
    }

    @Test
    fun маркерПромтаНеПопадаетВОтвет() {
        val prompt = ReceiptPrompt.buildPrompt()
        assertTrue(prompt.contains(ReceiptPrompt.MARKER))
    }

    @Test
    fun свойПромтРаспознаётся() {
        val prompt = ReceiptPrompt.buildPrompt(store = "Магазин")
        assertTrue(ReceiptPrompt.isOwnPrompt(prompt, prompt))
        assertTrue(ReceiptPrompt.isOwnPrompt(prompt, null))
    }

    @Test
    fun чужойОтветНеСчитаетсяПромтом() {
        val answer = """{"schema_version": 1, "items": [{"name": "Молоко", "price": 100}]}"""
        assertFalse(ReceiptPrompt.isOwnPrompt(answer, ReceiptPrompt.buildPrompt()))
    }

    @Test
    fun схемаПарситсяТемЖеПарсером() {
        // Схема из промта должна быть разбираемой: иначе модель получит
        // нерабочий пример и ответ не будет импортирован.
        val json = ReceiptPrompt.schemaJson()
        val result = ReceiptJson.parse(json)
        assertTrue("Схема из промта должна разбираться, получено: $result", result is ReceiptJson.Result.Success)
    }
}
