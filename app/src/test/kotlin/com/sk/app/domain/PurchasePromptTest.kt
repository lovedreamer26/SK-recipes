package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Промты помощника ChatGPT по покупкам.
 *
 * Проверяется, что в промт попадают требования пользователя и сохранённые
 * карточки, а машинная схема предлагается только на втором этапе.
 */
class PurchasePromptTest {

    private val requirements = PurchasePrompt.Requirements(
        what = "кофемолка",
        maxBudget = "5000",
        requiredSpecs = "мощность от 100 Вт",
        preferredBrands = "Бразилия",
        unwantedBrands = "неизвестные",
        notes = "чтобы помещалась на полке"
    )

    private val items = listOf(
        PurchasePrompt.ItemData(
            title = "Кофемолка ZX",
            url = "https://www.ozon.ru/product/1234567-a/",
            shop = "Ozon",
            price = "4500",
            priceDate = "07.12.2026",
            characteristics = mapOf("Мощность" to "150 Вт"),
            comment = "взял как запасной вариант"
        )
    )

    @Test
    fun вПромтеЕстьТребования() {
        val prompt = PurchasePrompt.build(PurchasePrompt.Scenario.BUDGET, requirements, items)

        assertTrue(prompt.contains("кофемолка"))
        assertTrue(prompt.contains("5000"))
        assertTrue(prompt.contains("мощность от 100 Вт"))
        assertTrue(prompt.contains("Бразилия"))
        assertTrue(prompt.contains("чтобы помещалась на полке"))
    }

    @Test
    fun вПромтеЕстьСохранённыеКарточки() {
        val prompt = PurchasePrompt.build(PurchasePrompt.Scenario.COMPARE, requirements, items)

        assertTrue(prompt.contains("Кофемолка ZX"))
        assertTrue(prompt.contains("https://www.ozon.ru/product/1234567-a/"))
        assertTrue(prompt.contains("4500"))
        assertTrue(prompt.contains("Мощность"))
    }

    @Test
    fun пустоеТребованиеЗаменяетсяПояснением() {
        val prompt = PurchasePrompt.build(PurchasePrompt.Scenario.WORTH_IT, PurchasePrompt.Requirements(), emptyList())

        assertTrue(prompt.contains("не указано"))
        assertTrue(prompt.contains("нет"))
    }

    @Test
    fun всеШестьСценариевДаютПромт() {
        assertEquals(6, PurchasePrompt.Scenario.entries.size)
        PurchasePrompt.Scenario.entries.forEach { scenario ->
            val prompt = PurchasePrompt.build(scenario, requirements, items)
            assertTrue(prompt.isNotBlank())
            assertTrue(prompt.contains(scenario.title))
        }
    }

    @Test
    fun второйЭтапПроситСтруктурированныйОтвет() {
        val prompt = PurchasePrompt.buildStructured(listOf("Кофемолка ZX"))

        assertTrue(prompt.contains("sk-purchase"))
        assertTrue(prompt.contains("schema_version"))
        assertTrue(prompt.contains("Кофемолка ZX"))
    }

    @Test
    fun вПромтеНетГотовогоJsonСоСпискомТоваровНаПервомЭтапе() {
        val prompt = PurchasePrompt.build(PurchasePrompt.Scenario.BUDGET, requirements, items)

        // На первом этапе ChatGPT отвечает по-человечески; машинный формат —
        // только по отдельной просьбе.
        assertTrue(prompt.contains("Ответь по-человечески"))
        assertTrue(prompt.contains("я дам JSON по схеме sk-purchase"))
    }

    @Test
    fun маркерПомогаетУзнатьСвойПромт() {
        val prompt = PurchasePrompt.build(PurchasePrompt.Scenario.SPECS, requirements, emptyList())

        assertTrue(PurchaseJson.isOwnPrompt(prompt, prompt))
        assertTrue(!PurchaseJson.isOwnPrompt("просто ответ", prompt))
    }
}
