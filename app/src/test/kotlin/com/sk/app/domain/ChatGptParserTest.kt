package com.sk.app.domain

import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Автоматические тесты парсера ответов ChatGPT.
 * Номера сценариев соответствуют таблице раздела 14 технического задания.
 */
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

    /** Минимальный корректный рецепт — используется как основа для проверок. */
    private val minimalJson = """
        {
          "name": "Гречка",
          "servings": 2,
          "ingredients": [{"name": "Гречка", "quantity": 200, "unit": "г"}],
          "steps": [{"description": "Отварить"}]
        }
    """.trimIndent()

    private fun success(result: ImportResult): ImportResult.Success {
        assertTrue("Ожидался успешный разбор, получено: $result", result is ImportResult.Success)
        return result as ImportResult.Success
    }

    private fun failure(result: ImportResult): ImportResult.Failure {
        assertTrue("Ожидалась ошибка разбора, получено: $result", result is ImportResult.Failure)
        return result as ImportResult.Failure
    }

    // ------------------------------------------------ сценарий 7: корректный JSON

    @Test
    fun `сценарий 7 - корректный json разбирается полностью`() {
        val draft = success(ChatGpt.parse(validJson)).draft
        assertEquals("Сливочная паста с курицей", draft.name)
        assertEquals("Паста с курицей и сливочным соусом", draft.description)
        assertEquals("Основные блюда", draft.category)
        assertEquals(4, draft.servings)
        assertEquals(10, draft.prep_time_minutes)
        assertEquals(25, draft.cook_time_minutes)
        assertEquals("easy", draft.difficulty)
        assertEquals(2, draft.ingredients.size)
        assertEquals("Куриное филе", draft.ingredients[0].name)
        assertEquals("ingredient_1", draft.ingredients[0].id)
        assertEquals("g", draft.ingredients[1].unit)
        assertEquals(2, draft.steps.size)
        assertEquals("Отварите макароны", draft.steps[1].description)
        assertEquals(600, draft.steps[1].timers[0].duration_seconds)
        assertEquals(listOf("паста", "курица"), draft.tags)
        assertEquals(listOf("Используйте свежемолотый перец"), draft.tips)
    }

    @Test
    fun `сценарий 7 - корректный json не изменяется нормализатором`() {
        val result = success(ChatGpt.parse(validJson))
        assertFalse("Корректный JSON не должен считаться восстановленным", result.repaired)
        assertTrue(result.repairs.isEmpty())
    }

    // ------------------------------------------- сценарий 8: JSON в markdown-блоке

    @Test
    fun `сценарий 8 - json внутри markdown блока распознаётся`() {
        val text = "Вот рецепт:\n```json\n$validJson\n```\nПриятного аппетита!"
        val draft = success(ChatGpt.parse(text)).draft
        assertEquals("Сливочная паста с курицей", draft.name)
    }

    @Test
    fun `сценарий 8 - markdown блок без указания языка тоже распознаётся`() {
        val text = "```\n$validJson\n```"
        assertEquals("Сливочная паста с курицей", success(ChatGpt.parse(text)).draft.name)
    }

    // -------------------------------- сценарий 9: JSON с окружающим текстом

    @Test
    fun `сценарий 9 - объект выделяется из текста с обвязкой`() {
        val text = "Конечно! Вот рецепт:\n$validJson\nНадеюсь, понравится."
        assertEquals("Сливочная паста с курицей", success(ChatGpt.parse(text)).draft.name)
    }

    @Test
    fun `сценарий 9 - выбирается объект-рецепт а не первый разобранный объект`() {
        val text = "Сначала пример структуры: {\"a\": 1}\nА вот настоящий рецепт:\n$validJson"
        assertEquals("Сливочная паста с курицей", success(ChatGpt.parse(text)).draft.name)
    }

    @Test
    fun `сценарий 9 - фигурные скобки внутри строки не путают выделение`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g", "note": "почистить {2 штуки}"}],
              "steps": [{"description": "Варить 40 минут"}]
            }
        """.trimIndent()
        val draft = success(ChatGpt.parse("Рецепт: $json")).draft
        assertEquals("почистить {2 штуки}", draft.ingredients[0].note)
    }

    @Test
    fun `сценарий 9 - json записанный в одну строку распознаётся`() {
        val single = validJson.replace(Regex("\\s*\\n\\s*"), " ")
        assertEquals("Сливочная паста с курицей", success(ChatGpt.parse(single)).draft.name)
    }

    // ------------------------------- сценарий 10: лишнее экранирование скобок

    @Test
    fun `сценарий 10 - экранированные квадратные скобки исправляются`() {
        val broken = """
            {
              "schema_version": 1,
              "name": "Борщ",
              "servings": 4,
              "ingredients": \[{"id": "ingredient_1", "name": "Свёкла", "quantity": 300, "unit": "g"}\],
              "steps": \[{"order": 1, "description": "Отварить"}\]
            }
        """.trimIndent()
        val result = success(ChatGpt.parse(broken))
        assertEquals("Борщ", result.draft.name)
        assertEquals(1, result.draft.ingredients.size)
        assertTrue("Исправление должно быть отмечено", result.repaired)
    }

    @Test
    fun `сценарий 10 - полностью экранированный json исправляется`() {
        val escaped = "{\\\"name\\\": \\\"Борщ\\\", \\\"servings\\\": 4, " +
            "\\\"ingredients\\\": [{\\\"name\\\": \\\"Свёкла\\\", \\\"quantity\\\": 300, \\\"unit\\\": \\\"g\\\"}], " +
            "\\\"steps\\\": [{\\\"description\\\": \\\"Отварить\\\"}]}"
        val result = success(ChatGpt.parse(escaped))
        assertEquals("Борщ", result.draft.name)
        assertEquals(1, result.draft.ingredients.size)
        assertEquals("Отварить", result.draft.steps[0].description)
    }

    @Test
    fun `сценарий 10 - ошибочная escape последовательность внутри строки исправляется`() {
        val broken = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g", "note": "порезать кубиками 2\3 см"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        val draft = success(ChatGpt.parse(broken)).draft
        assertEquals("порезать кубиками 2\\3 см", draft.ingredients[0].note)
    }

    // ------------------------------------- сценарий 11: двойная сериализация

    @Test
    fun `сценарий 11 - json упакованный в строку распознаётся`() {
        val serialized = kotlinx.serialization.json.Json.encodeToString(
            String.serializer(),
            validJson
        )
        val draft = success(ChatGpt.parse(serialized)).draft
        assertEquals("Сливочная паста с курицей", draft.name)
        assertEquals(2, draft.ingredients.size)
    }

    @Test
    fun `сценарий 11 - экранированная строка с json внутри блока кода распознаётся`() {
        val inner = validJson.replace("\"", "\\\"")
        val text = "```json\n\"$inner\"\n```"
        assertEquals("Сливочная паста с курицей", success(ChatGpt.parse(text)).draft.name)
    }

    // -------------------------- сценарий 12: корректные экранированные кавычки

    @Test
    fun `сценарий 12 - экранированные кавычки внутри строки не повреждаются`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"}],
              "steps": [{"description": "Он сказал: \"готовьте борщ\" и ушёл"}]
            }
        """.trimIndent()
        val result = success(ChatGpt.parse(json))
        assertEquals("Он сказал: \"готовьте борщ\" и ушёл", result.draft.steps[0].description)
        assertFalse("Законное экранирование не считается исправлением", result.repaired)
    }

    @Test
    fun `сценарий 12 - переносы строк и unicode внутри строки сохраняются`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"}],
              "steps": [{"description": "Первая строка\nВторая строка\tТабуляция"}]
            }
        """.trimIndent()
        val draft = success(ChatGpt.parse(json)).draft
        assertTrue(draft.steps[0].description.contains("Первая строка"))
        assertTrue(draft.steps[0].description.contains("Вторая строка"))
    }

    @Test
    fun `сценарий 12 - unicode escape последовательности сохраняются`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"}],
              "steps": [{"description": "Тест"}],
              "tips": ["\u0422\u0435\u0441\u0442"]
            }
        """.trimIndent()
        assertEquals(listOf("Тест"), success(ChatGpt.parse(json)).draft.tips)
    }

    // ------------------------------------------- сценарий 13: висячие запятые

    @Test
    fun `сценарий 13 - висячие запятые безопасно исправляются`() {
        val broken = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"},],
              "steps": [{"description": "Отварить"},],
              "tags": ["борщ",],
            }
        """.trimIndent()
        val result = success(ChatGpt.parse(broken))
        assertEquals("Борщ", result.draft.name)
        assertEquals(1, result.draft.ingredients.size)
        assertTrue(result.repaired)
    }

    @Test
    fun `сценарий 13 - запятая внутри строки не считается висячей`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g", "note": "порезать, помыть"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        assertEquals(
            "порезать, помыть",
            success(ChatGpt.parse(json)).draft.ingredients[0].note
        )
    }

    // ------------------------------ сценарий 14: кириллица, BOM и типографские кавычки

    @Test
    fun `сценарий 14 - кириллица и unicode сохраняются`() {
        val json = """
            {
              "name": "Ёлка с яблоками 🍎",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        assertEquals("Ёлка с яблоками 🍎", success(ChatGpt.parse(json)).draft.name)
    }

    @Test
    fun `сценарий 14 - json с символом bom в начале распознаётся`() {
        val draft = success(ChatGpt.parse("\uFEFF$validJson")).draft
        assertEquals("Сливочная паста с курицей", draft.name)
    }

    @Test
    fun `сценарий 14 - типографские кавычки в роли разделителей заменяются`() {
        val broken = """
            {
              «name»: «Борщ»,
              «servings»: 4,
              «ingredients»: [{«name»: «Свёкла», «quantity»: 300, «unit»: «g»}],
              «steps»: [{«description»: «Отварить»}]
            }
        """.trimIndent()
        val result = success(ChatGpt.parse(broken))
        assertEquals("Борщ", result.draft.name)
        assertEquals("Свёкла", result.draft.ingredients[0].name)
        assertTrue(result.repaired)
    }

    @Test
    fun `сценарий 14 - типографские кавычки внутри обычной строки сохраняются`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"}],
              "steps": [{"description": "Он сказал «борщ» и ушёл"}]
            }
        """.trimIndent()
        assertEquals(
            "Он сказал «борщ» и ушёл",
            success(ChatGpt.parse(json)).draft.steps[0].description
        )
    }

    // ------------------------- сценарий 15: необязательные поля отсутствуют

    @Test
    fun `сценарий 15 - необязательные поля могут отсутствовать`() {
        val draft = success(ChatGpt.parse(minimalJson)).draft
        assertEquals("Гречка", draft.name)
        assertEquals(2, draft.servings)
        assertEquals(1, draft.ingredients.size)
        assertEquals("g", draft.ingredients[0].unit)
        assertEquals(1, draft.steps.size)
        assertTrue(draft.tags.isEmpty())
        assertTrue(draft.tips.isEmpty())
        assertEquals("easy", draft.difficulty)
    }

    @Test
    fun `сценарий 15 - неизвестные дополнительные поля не мешают импорту`() {
        val json = """
            {
              "name": "Гречка",
              "servings": 2,
              "calories": 320,
              "author": "ChatGPT",
              "ingredients": [{"name": "Гречка", "quantity": 200, "unit": "г", "extra": "x"}],
              "steps": [{"description": "Отварить", "photo": "none"}]
            }
        """.trimIndent()
        assertEquals("Гречка", success(ChatGpt.parse(json)).draft.name)
    }

    @Test
    fun `сценарий 15 - числа переданные строками и десятичной запятой нормализуются`() {
        val json = """
            {
              "name": "Гречка",
              "servings": "2",
              "ingredients": [{"name": "Гречка", "quantity": "200,5", "unit": "г"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        val draft = success(ChatGpt.parse(json)).draft
        assertEquals(2, draft.servings)
        assertEquals(
            0,
            ChatGpt.quantityOf(draft.ingredients[0]).compareTo(BigDecimal("200.5"))
        )
    }

    @Test
    fun `сценарий 15 - логические поля принимают да и нет`() {
        val json = """
            {
              "name": "Гречка",
              "servings": 2,
              "ingredients": [{"name": "Гречка", "quantity": 200, "unit": "г", "optional": "да", "to_taste": "нет"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        val ingredient = success(ChatGpt.parse(json)).draft.ingredients[0]
        assertTrue(ingredient.optional)
        assertFalse(ingredient.toTaste)
    }

    // --------------------------- сценарий 16: обязательные поля отсутствуют

    @Test
    fun `сценарий 16 - отсутствие названия даёт понятное сообщение`() {
        val json = minimalJson.replace("\"name\": \"Гречка\"", "\"name\": \"\"")
        val error = failure(ChatGpt.parse(json)).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
        assertTrue(error.title.contains("название блюда"))
    }

    @Test
    fun `сценарий 16 - отсутствие порций даёт понятное сообщение`() {
        val error = failure(ChatGpt.parse(minimalJson.replace("\"servings\": 2", "\"servings\": 0"))).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
        assertTrue(error.title.contains("количество порций"))
    }

    @Test
    fun `сценарий 16 - отсутствие ингредиентов даёт понятное сообщение`() {
        val json = minimalJson.replace(
            Regex("\"ingredients\"\\s*:\\s*\\[[^\\]]*]"),
            "\"ingredients\": []"
        )
        val error = failure(ChatGpt.parse(json)).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
        assertTrue(error.title.contains("ингредиент"))
    }

    @Test
    fun `сценарий 16 - отсутствие шагов даёт понятное сообщение`() {
        val json = minimalJson.replace(
            Regex("\"steps\"\\s*:\\s*\\[[^\\]]*]"),
            "\"steps\": []"
        )
        val error = failure(ChatGpt.parse(json)).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
        assertTrue(error.title.contains("шаг"))
    }

    @Test
    fun `сценарий 16 - неподдерживаемая версия схемы сообщается отдельно`() {
        val json = "{\"schema_version\": 99," + minimalJson.substring(1)
        val error = failure(ChatGpt.parse(json)).error
        assertEquals(ImportErrorKind.UNSUPPORTED_VERSION, error.kind)
        assertTrue(error.title.contains("Версия формата"))
    }

    @Test
    fun `сценарий 16 - сообщения об ошибках не содержат технических исключений`() {
        val error = failure(ChatGpt.parse("{ это не json ")).error
        assertFalse(error.title.contains("kotlinx.serialization"))
        assertFalse(error.title.contains("SerializationException"))
        assertFalse(error.title.contains("JsonDecodingException"))
        assertTrue(error.title.isNotBlank())
    }

    // ------------------------ сценарий 17: обычный текст вместо технического JSON

    @Test
    fun `сценарий 17 - обычный текст даёт инструкцию по получению рецепта`() {
        val text = "Отлично! Предлагаю вам борщ. Возьмите свёклу, капусту и кастрюлю. " +
            "Утвердите блюдо, и я подготовлю технический код."
        val error = failure(ChatGpt.parse(text)).error
        assertEquals(ImportErrorKind.NOT_TECHNICAL, error.kind)
        assertTrue(error.title.contains("Утвердите блюдо"))
        assertTrue(error.details.isNotBlank())
    }

    @Test
    fun `сценарий 17 - пустой ответ сообщается отдельно`() {
        val error = failure(ChatGpt.parse("   ")).error
        assertEquals(ImportErrorKind.EMPTY, error.kind)
        assertTrue(error.title.contains("пустой"))
    }

    // ------------------------- сценарий 18: повреждённый ответ и запрос на исправление

    @Test
    fun `сценарий 18 - повреждённый ответ помечается как неисправимый`() {
        val broken = "{\"name\": \"Борщ\", \"ingredients\": [ {\"name\": \"Свёкла\""
        val error = failure(ChatGpt.parse(broken)).error
        assertEquals(ImportErrorKind.CORRUPTED, error.kind)
        assertTrue(error.details.isNotBlank())
    }

    @Test
    fun `сценарий 18 - запрос на исправление содержит ответ ошибку схему и требование`() {
        val broken = "{\"name\": \"Борщ\", \"ingredients\": [ {\"name\": \"Свёкла\""
        val error = failure(ChatGpt.parse(broken)).error
        val request = ChatGpt.buildRepairRequest(broken, error.details)

        assertTrue("Исходный ответ должен попасть в запрос", request.contains(broken))
        assertTrue("Описание ошибки должно попасть в запрос", request.contains(error.details.take(40)))
        assertTrue("Схема должна попасть в запрос", request.contains("schema_version"))
        assertTrue(request.contains("Не изменяй содержание рецепта"))
        assertTrue(request.contains("Не экранируй квадратные или фигурные скобки"))
        assertTrue(request.contains("Не превращай весь JSON-объект в строку"))
        assertTrue(request.contains("верни ТОЛЬКО один корректный JSON-объект"))
    }

    // ------------------------- сценарий 19: ошибка импорта не теряет ответ

    @Test
    fun `сценарий 19 - разбор не изменяет исходный ответ`() {
        val broken = "{\"name\": \"Борщ\", \"ingredients\": [ {\"name\": \"Свёкла\""
        val copy = broken
        failure(ChatGpt.parse(broken))
        assertEquals("Исходный ответ должен остаться неизменным", copy, broken)
    }

    // ------------------------------------------ сценарий 21: предпросмотр импорта

    @Test
    fun `сценарий 21 - черновик содержит все поля для предпросмотра`() {
        val draft = success(ChatGpt.parse(validJson)).draft
        assertTrue(draft.name.isNotBlank())
        assertTrue(draft.description.isNotBlank())
        assertTrue(draft.category.isNotBlank())
        assertTrue(draft.servings > 0)
        assertTrue(draft.ingredients.isNotEmpty())
        assertTrue(draft.ingredients.all { it.quantity > 0 })
        assertTrue(draft.ingredients.all { it.unit.isNotBlank() })
        assertTrue(draft.steps.isNotEmpty())
        assertTrue(draft.steps.all { it.description.isNotBlank() })
        assertTrue(draft.steps.any { it.timers.isNotEmpty() })
        assertTrue(draft.tips.isNotEmpty())
    }

    @Test
    fun `сценарий 21 - связи шагов с ингредиентами сохраняются`() {
        val draft = success(ChatGpt.parse(validJson)).draft
        assertEquals(listOf("ingredient_1"), draft.steps[0].ingredient_ids)
        assertEquals(listOf("ingredient_2"), draft.steps[1].ingredient_ids)
    }

    @Test
    fun `сценарий 21 - единицы измерения нормализуются`() {
        assertEquals("g", ChatGpt.normalizeUnit("гр"))
        assertEquals("pcs", ChatGpt.normalizeUnit("шт."))
        assertEquals("tbsp", ChatGpt.normalizeUnit("ст. л."))
        assertEquals("taste", ChatGpt.normalizeUnit("по вкусу"))
        assertEquals("ml", ChatGpt.normalizeUnit("мл"))
        assertEquals(null, ChatGpt.normalizeUnit("стаканов"))
    }

    // -------------------------------------------------- проверки целостности

    @Test
    fun `нарушение последовательности шагов считается ошибкой`() {
        val error = failure(ChatGpt.parse(validJson.replace("\"order\": 2", "\"order\": 5"))).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
        assertTrue(error.details.contains("последовательно"))
    }

    @Test
    fun `ссылка на неизвестный ингредиент считается ошибкой`() {
        val json = validJson.replace(
            "\"ingredient_ids\": [\"ingredient_1\"]",
            "\"ingredient_ids\": [\"ingredient_9\"]"
        )
        val error = failure(ChatGpt.parse(json)).error
        assertTrue(error.details.contains("неизвестный ингредиент"))
    }

    @Test
    fun `некорректная длительность таймера считается ошибкой`() {
        val error = failure(ChatGpt.parse(validJson.replace("\"duration_seconds\": 600", "\"duration_seconds\": 0"))).error
        assertTrue(error.details.contains("длительность"))
    }

    @Test
    fun `неподдерживаемая единица измерения считается ошибкой`() {
        val json = validJson.replaceFirst("\"unit\": \"g\"", "\"unit\": \"стаканов\"")
        val error = failure(ChatGpt.parse(json)).error
        assertTrue(error.details.contains("единица"))
    }

    @Test
    fun `повторяющийся идентификатор ингредиента считается ошибкой`() {
        val json = validJson.replace("\"id\": \"ingredient_2\"", "\"id\": \"ingredient_1\"")
        val error = failure(ChatGpt.parse(json)).error
        assertTrue(error.details.contains("Повторяющийся"))
    }

    @Test
    fun `результат разбора всегда содержит черновик или ошибку`() {
        assertNotNull(ChatGpt.parse(validJson))
        assertNotNull(ChatGpt.parse("просто текст"))
        assertNotNull(ChatGpt.parse(""))
    }

    @Test
    fun `пример схемы из промта не импортируется как рецепт`() {
        val prompt = ChatGpt.buildPrompt(PromptRequest(dish = "Борщ"))
        val error = failure(ChatGpt.parse(prompt)).error
        assertEquals("Неверный тип ошибки: ${error.kind}", ImportErrorKind.NOT_TECHNICAL, error.kind)
        assertTrue("Неверный текст ошибки: ${error.title}", error.title.contains("пример схемы"))
    }

    @Test
    fun `рецепт с реальными названиями импортируется несмотря на похожие формулировки`() {
        val json = """
            {
              "name": "Борщ",
              "servings": 4,
              "ingredients": [{"name": "Свёкла", "quantity": 300, "unit": "g"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        assertEquals("Борщ", success(ChatGpt.parse(json)).draft.name)
    }

    // ------------------------------------- регрессия на реальном ответе ChatGPT

    /** Настоящий ответ ChatGPT, полученный на устройстве по промту приложения. */
    private fun realChatGptAnswer(): String {
        val stream = javaClass.getResourceAsStream("/chatgpt_real_response.json")
            ?: error("не найден фикстур chatgpt_real_response.json")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun `реальный ответ chatgpt импортируется без ошибок`() {
        val result = success(ChatGpt.parse(realChatGptAnswer()))
        val draft = result.draft
        assertEquals("Классический домашний борщ с говядиной", draft.name)
        assertEquals("Супы", draft.category)
        assertEquals(4, draft.servings)
        assertEquals(20, draft.prep_time_minutes)
        assertEquals(120, draft.cook_time_minutes)
        assertEquals("medium", draft.difficulty)
        assertEquals(17, draft.ingredients.size)
        assertEquals(7, draft.steps.size)
        assertEquals(5, draft.tips.size)
    }

    @Test
    fun `реальный ответ chatgpt не требует исправлений`() {
        assertFalse(success(ChatGpt.parse(realChatGptAnswer())).repaired)
    }

    @Test
    fun `единицы из реального ответа chatgpt нормализуются`() {
        val draft = success(ChatGpt.parse(realChatGptAnswer())).draft
        val byName = draft.ingredients.associateBy { it.name }
        assertEquals("clove", byName["Чеснок"]?.unit)
        assertEquals("taste", byName["Соль"]?.unit)
        assertEquals("taste", byName["Чёрный перец"]?.unit)
        assertEquals("taste", byName["Свежая зелень"]?.unit)
        assertEquals("taste", byName["Сметана"]?.unit)
        assertEquals("l", byName["Вода"]?.unit)
        assertEquals("tbsp", byName["Томатная паста"]?.unit)
        assertEquals("tsp", byName["Сахар"]?.unit)
    }

    @Test
    fun `нулевое количество допустимо только для по вкусу`() {
        val draft = success(ChatGpt.parse(realChatGptAnswer())).draft
        val byName = draft.ingredients.associateBy { it.name }
        assertEquals(0.0, byName["Соль"]?.quantity ?: -1.0, 0.0001)
        assertTrue(byName["Соль"]?.toTaste == true)
        assertTrue(byName["Свежая зелень"]?.optional == true)
        assertEquals(2.5, byName["Вода"]?.quantity ?: -1.0, 0.0001)
    }

    @Test
    fun `таймеры реального ответа chatgpt сохраняются`() {
        val draft = success(ChatGpt.parse(realChatGptAnswer())).draft
        assertEquals(5400, draft.steps[0].timers[0].duration_seconds)
        assertEquals("Варка говядины", draft.steps[0].timers[0].name)
        assertEquals(2, draft.steps[3].timers.size)
        assertTrue(draft.steps[1].timers.isEmpty())
    }

    @Test
    fun `нулевое количество без признака по вкусу считается ошибкой`() {
        val json = """
            {
              "name": "Гречка",
              "servings": 2,
              "ingredients": [{"name": "Гречка", "quantity": 0, "unit": "g"}],
              "steps": [{"description": "Отварить"}]
            }
        """.trimIndent()
        val error = failure(ChatGpt.parse(json)).error
        assertTrue(error.details.contains("больше нуля"))
    }

    @Test
    fun `неподдерживаемая единица в реальном ответе чаще всего является опечаткой`() {
        assertEquals("clove", ChatGpt.normalizeUnit("cloves"))
        assertEquals("taste", ChatGpt.normalizeUnit("to_taste"))
        assertEquals("pack", ChatGpt.normalizeUnit("packs"))
        assertEquals("g", ChatGpt.normalizeUnit("g."))
        assertEquals("pcs", ChatGpt.normalizeUnit("sprigs"))
        assertEquals("pack", ChatGpt.normalizeUnit("банка"))
    }

    @Test
    fun `черновик реального рецепта кодируется и декодируется без потерь`() {
        val draft = success(ChatGpt.parse(realChatGptAnswer())).draft
        val encoded = com.sk.app.ui.create.encodeDraft(draft)
        val decoded = com.sk.app.ui.create.decodeDraft(encoded)
        assertEquals(draft, decoded)
        assertTrue("Длина черновика заметная: ${encoded.length}", encoded.length > 5000)
    }
}
