package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptParserTest {

    private val validJson = """
        {
          "schema_version": 1,
          "name": "Сливочная паста с курицей",
          "description": "Паста с курицей и сливочным соусом",
          "category": "Основные блюда",
          "tags": ["паста", "курица"],
          "difficulty": "easy",
          "servings": 4,
          "prep_time_minutes": 10,
          "cook_time_minutes": 25,
          "ingredients": [
            {"id": "ingredient_1", "name": "Куриное филе", "quantity": 500, "unit": "g", "note": "", "optional": false, "to_taste": false},
            {"id": "ingredient_2", "name": "Макароны", "quantity": 400, "unit": "g", "note": "", "optional": false, "to_taste": false}
          ],
          "steps": [
            {"order": 1, "title": "Подготовка", "description": "Нарежьте филе", "ingredient_ids": ["ingredient_1"], "timers": []},
            {"order": 2, "title": "Варка", "description": "Отварите макароны", "ingredient_ids": ["ingredient_2"], "timers": [{"name": "Варка макарон", "duration_seconds": 600}]}
          ],
          "tips": ["Используйте свежемолотый перец"]
        }
    """.trimIndent()

    /** Сценарий 8: чистый JSON корректно распределяется по полям. */
    @Test
    fun `чистый json разбирается полностью`() {
        val result = ChatGpt.parse(validJson)
        assertTrue(result is ImportResult.Success)
        val draft = (result as ImportResult.Success).draft
        assertEquals("Сливочная паста с курицей", draft.name)
        assertEquals("Основные блюда", draft.category)
        assertEquals(4, draft.servings)
        assertEquals(10, draft.prep_time_minutes)
        assertEquals(25, draft.cook_time_minutes)
        assertEquals(2, draft.ingredients.size)
        assertEquals("Куриное филе", draft.ingredients[0].name)
        assertEquals("g", draft.ingredients[1].unit)
        assertEquals(2, draft.steps.size)
        assertEquals(600, draft.steps[1].timers[0].duration_seconds)
        assertEquals(listOf("паста", "курица"), draft.tags)
        assertEquals(listOf("Используйте свежемолотый перец"), draft.tips)
    }

    /** Сценарий 10: JSON внутри markdown-блока распознаётся. */
    @Test
    fun `json внутри markdown блока распознаётся`() {
        val text = "Вот рецепт:\n```json\n$validJson\n```\nПриятного аппетита!"
        val result = ChatGpt.parse(text)
        assertTrue(result is ImportResult.Success)
        assertEquals("Сливочная паста с курицей", (result as ImportResult.Success).draft.name)
    }

    /** JSON с дополнительным текстом до и после — объект выделяется однозначно. */
    @Test
    fun `объект выделяется из текста с обвязкой`() {
        val text = "Конечно! Вот рецепт: $validJson Надеюсь, понравится."
        val result = ChatGpt.parse(text)
        assertTrue(result is ImportResult.Success)
    }

    /** Сценарий 9: некорректный JSON — понятная ошибка без сбоя. */
    @Test
    fun `некорректный json возвращает понятную ошибку`() {
        val result = ChatGpt.parse("{ это не json ")
        assertTrue(result is ImportResult.Failure)
        assertTrue((result as ImportResult.Failure).message.isNotBlank())
    }

    @Test
    fun `пустой ответ возвращает ошибку`() {
        val result = ChatGpt.parse("   ")
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `отсутствие названия считается ошибкой`() {
        val json = validJson.replace("\"name\": \"Сливочная паста с курицей\"", "\"name\": \"\"")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `нулевое количество порций считается ошибкой`() {
        val json = validJson.replace("\"servings\": 4", "\"servings\": 0")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `пустой список ингредиентов считается ошибкой`() {
        val json = validJson.replace(
            Regex("\"ingredients\"\\s*:\\s*\\[[^\\]]*]"),
            "\"ingredients\": []"
        )
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `неподдерживаемая единица измерения считается ошибкой`() {
        val json = validJson.replaceFirst("\"unit\": \"g\"", "\"unit\": \"стаканов\"")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `нарушение последовательности шагов считается ошибкой`() {
        val json = validJson.replace("\"order\": 2", "\"order\": 5")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `ссылка на неизвестный ингредиент считается ошибкой`() {
        val json = validJson.replace("\"ingredient_ids\": [\"ingredient_1\"]", "\"ingredient_ids\": [\"ingredient_9\"]")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    @Test
    fun `некорректная длительность таймера считается ошибкой`() {
        val json = validJson.replace("\"duration_seconds\": 600", "\"duration_seconds\": 0")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Failure)
    }

    /** Кириллица и дробные количества поддерживаются. */
    @Test
    fun `кириллица и дробные количества поддерживаются`() {
        val json = validJson.replace("\"quantity\": 500", "\"quantity\": 500.5")
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Success)
        assertEquals(0, ChatGpt.quantityOf((result as ImportResult.Success).draft.ingredients[0]).compareTo(java.math.BigDecimal("500.5")))
    }

    /** Необязательные поля могут отсутствовать. */
    @Test
    fun `необязательные поля могут отсутствовать`() {
        val json = """
            {"name": "Гречка", "servings": 2, "ingredients": [
              {"name": "Гречка", "quantity": 200, "unit": "г"}
            ], "steps": [{"description": "Варить"}]}
        """.trimIndent()
        val result = ChatGpt.parse(json)
        assertTrue(result is ImportResult.Success)
        val draft = (result as ImportResult.Success).draft
        assertEquals("Гречка", draft.name)
        assertEquals(1, draft.ingredients.size)
        assertEquals("g", draft.ingredients[0].unit)
        assertEquals(1, draft.steps.size)
    }

    @Test
    fun `единицы нормализуются`() {
        assertEquals("g", ChatGpt.normalizeUnit("гр"))
        assertEquals("pcs", ChatGpt.normalizeUnit("шт."))
        assertEquals("tbsp", ChatGpt.normalizeUnit("ст. л."))
        assertEquals("taste", ChatGpt.normalizeUnit("по вкусу"))
        assertEquals(null, ChatGpt.normalizeUnit("стаканов"))
    }

    /** Промт должен требовать русский язык, JSON без лишнего текста и без придуманных цен. */
    @Test
    fun `промт содержит обязательные требования`() {
        val prompt = ChatGpt.buildPrompt(PromptRequest(dish = "Борщ", servings = 4))
        assertTrue(prompt.contains("на русском языке"))
        assertTrue(prompt.contains("ТОЛЬКО JSON"))
        assertTrue(prompt.contains("Не придумывай магазинные цены"))
        assertTrue(prompt.contains("schema_version"))
        assertTrue(prompt.contains("Борщ"))
    }
}
