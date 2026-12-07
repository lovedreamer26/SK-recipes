package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор ответа ChatGPT со списком покупок.
 *
 * Формат ответа — отдельная схема `sk-purchase`. Разбор снисходительный:
 * принимается и чистый JSON, и JSON в блоке кода, и JSON с текстом вокруг.
 */
class PurchaseJsonTest {

    @Test
    fun разбираетсяСписокТоваров() {
        val json = """
            {"schema_version": 1, "items": [
              {"title": "Кофе зерновой", "url": "https://www.ozon.ru/product/1234567-a/", "shop": "Ozon",
               "price": 1290.50, "currency": "RUB", "characteristics": {"Обжарка": "Средняя"},
               "pros": ["свежий"], "cons": ["дорого"], "reason": "подходит по вкусу"}
            ]}
        """.trimIndent()

        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        val drafts = (result as PurchaseJson.Result.Success).drafts
        assertEquals(1, drafts.size)
        assertEquals("Кофе зерновой", drafts.first().title)
        assertEquals("https://www.ozon.ru/product/1234567-a/", drafts.first().url)
        assertEquals("Ozon", drafts.first().shop)
        assertEquals("1290.50", drafts.first().price?.toPlainString())
        assertEquals("RUB", drafts.first().currency)
        assertEquals(mapOf("Обжарка" to "Средняя"), drafts.first().characteristics)
        assertEquals(listOf("свежий"), drafts.first().pros)
        assertEquals(listOf("дорого"), drafts.first().cons)
        assertEquals("подходит по вкусу", drafts.first().reason)
    }

    @Test
    fun принимаетсяКлючRecommendations() {
        val json = """{"recommendations": [{"title": "Товар", "price": 100}]}"""
        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        assertEquals(1, (result as PurchaseJson.Result.Success).drafts.size)
    }

    @Test
    fun принимаетсяОдиночныйОбъект() {
        val json = """{"title": "Один товар", "price": 500}"""
        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        assertEquals("Один товар", (result as PurchaseJson.Result.Success).drafts.first().title)
    }

    @Test
    fun принимаетсяМассив() {
        val json = """[{"title": "Первый"}, {"title": "Второй"}]"""
        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        assertEquals(2, (result as PurchaseJson.Result.Success).drafts.size)
    }

    @Test
    fun принимаетсяJsonВБлокеКода() {
        val text = """
            Вот ответ:
            ```json
            {"items": [{"title": "Чай", "price": 300}]}
            ```
            Если что — пишите.
        """.trimIndent()

        val result = PurchaseJson.parse(text)
        assertTrue(result is PurchaseJson.Result.Success)
        assertEquals("Чай", (result as PurchaseJson.Result.Success).drafts.first().title)
    }

    @Test
    fun записьБезНазванияПропускаетсяНоОстальныеОстаются() {
        val json = """{"items": [{"price": 100}, {"title": "Нормальный", "price": 200}]}"""
        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        val success = result as PurchaseJson.Result.Success
        assertEquals(1, success.drafts.size)
        assertEquals(1, success.errors.size)
    }

    @Test
    fun мусорРазбираетсяКакОшибка() {
        val result = PurchaseJson.parse("здесь нет json")
        assertTrue(result is PurchaseJson.Result.Failure)
        assertTrue((result as PurchaseJson.Result.Failure).message.isNotBlank())
    }

    @Test
    fun пустойОтветДаётОшибку() {
        assertTrue(PurchaseJson.parse("") is PurchaseJson.Result.Failure)
    }

    @Test
    fun ценаСЗапятойРазбирается() {
        val json = """{"items": [{"title": "Товар", "price": "1 290,50"}]}"""
        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        assertEquals("1290.50", (result as PurchaseJson.Result.Success).drafts.first().price?.toPlainString())
    }

    @Test
    fun характеристикиСпискомОбъектов() {
        val json = """
            {"items": [{"title": "Товар", "characteristics": [{"name": "Цвет", "value": "красный"}]}]}
        """.trimIndent()
        val result = PurchaseJson.parse(json)
        assertTrue(result is PurchaseJson.Result.Success)
        assertEquals(
            mapOf("Цвет" to "красный"),
            (result as PurchaseJson.Result.Success).drafts.first().characteristics
        )
    }

    @Test
    fun версияСхемыИзвестна() {
        assertEquals(1, PurchaseJson.SCHEMA_VERSION)
    }
}
