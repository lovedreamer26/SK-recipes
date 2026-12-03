package com.sk.app.domain

import com.sk.app.ui.nav.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Тесты промта и маршрутов.
 * Номера сценариев соответствуют таблице раздела 14 технического задания.
 */
class ChatGptPromptTest {

    /** Системные инструкции раздела 6 задания — дословно. */
    private val systemInstructions = """Ты — кулинарный помощник приложения SK.

Твоя задача — помочь пользователю выбрать, обсудить и согласовать рецепт.

Сначала общайся обычным человеческим языком. Красиво оформляй предложения блюд. Не показывай технические данные, JSON, идентификаторы ингредиентов или структуру базы данных.

Если пользователь ещё не выбрал блюдо, предложи подходящие варианты.

Если пользователь хочет изменить ингредиенты, количество порций, способ приготовления или другие параметры, продолжай обсуждение.

Только после явного утверждения окончательного рецепта подготовь его для импорта в SK.

Верни один корректный JSON-объект в отдельном блоке кода json, строго соответствующий предоставленной схеме.

Не экранируй квадратные или фигурные скобки.

Не добавляй обратные слеши перед структурными кавычками.

Не превращай весь JSON-объект в строку.

Не используй комментарии внутри JSON.

Не используй висячие запятые.

Числовые значения передавай числами.

Не придумывай фактические магазинные цены.

Сохраняй все согласованные ингредиенты, количества, порции, инструкции и таймеры.

Перед выводом проверь корректность структуры JSON."""

    private val fullRequest = PromptRequest(
        dish = "Борщ",
        availableProducts = "Свёкла, капуста, картофель",
        excludedProducts = "Грибы",
        budget = "500 рублей",
        wishes = "Быстро и просто"
    )

    // -------------------------------- сценарий 1: только необходимые поля

    @Test
    fun `сценарий 1 - в запросе ровно пять полей`() {
        val names = PromptRequest::class.java.declaredFields
            .map { it.name }
            .filterNot { it.startsWith("$") }
            .toSet()
        assertEquals(
            setOf("dish", "availableProducts", "excludedProducts", "budget", "wishes"),
            names
        )
    }

    @Test
    fun `сценарий 1 - в промт не попадают удалённые параметры`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertFalse(prompt.contains("- Количество порций"))
        assertFalse(prompt.contains("- Сложность"))
        assertFalse(prompt.contains("- Максимальное время"))
        assertFalse(prompt.contains("- Предпочтительная кухня"))
    }

    @Test
    fun `сценарий 1 - удалённые поля остаются в схеме импорта`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertTrue(prompt.contains("\"servings\""))
        assertTrue(prompt.contains("\"difficulty\""))
        assertTrue(prompt.contains("\"prep_time_minutes\""))
        assertTrue(prompt.contains("\"cook_time_minutes\""))
        assertTrue(prompt.contains("\"schema_version\": 1"))
    }

    @Test
    fun `сценарий 1 - обязательно блюдо или имеющиеся продукты`() {
        assertNotNull(ChatGpt.validateRequest(PromptRequest()))
        assertNotNull(ChatGpt.validateRequest(PromptRequest(wishes = "Побыстрее")))
        assertEquals(null, ChatGpt.validateRequest(PromptRequest(dish = "Борщ")))
        assertEquals(
            null,
            ChatGpt.validateRequest(PromptRequest(availableProducts = "Свёкла"))
        )
        assertFalse(ChatGpt.isRequestReady(PromptRequest()))
        assertTrue(ChatGpt.isRequestReady(PromptRequest(dish = "Борщ")))
        assertTrue(ChatGpt.isRequestReady(PromptRequest(availableProducts = "Свёкла")))
    }

    // ------------------------------------------ сценарий 2: промт копируется

    @Test
    fun `сценарий 2 - промт собирается автоматически из заполненных полей`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertTrue(prompt.contains("Борщ"))
        assertTrue(prompt.contains("Свёкла, капуста, картофель"))
        assertTrue(prompt.contains("Грибы"))
        assertTrue(prompt.contains("500 рублей"))
        assertTrue(prompt.contains("Быстро и просто"))
        assertTrue(prompt.contains("СХЕМА JSON"))
        assertTrue(prompt.length > 500)
    }

    @Test
    fun `сценарий 2 - незаполненные поля не попадают в промт`() {
        val prompt = ChatGpt.buildPrompt(PromptRequest(dish = "Борщ"))
        assertFalse(prompt.contains("- Имеющиеся продукты"))
        assertFalse(prompt.contains("- Исключаемые продукты"))
        assertFalse(prompt.contains("- Желаемый бюджет"))
        assertFalse(prompt.contains("- Дополнительные пожелания"))
    }

    // ------------------------------ сценарий 3: маршрут экрана вставки ответа

    @Test
    fun `сценарий 3 - существует отдельный маршрут экрана вставки ответа`() {
        assertEquals("chatgpt", Routes.CHATGPT)
        assertEquals("chatgpt_response", Routes.CHATGPT_RESPONSE)
        assertFalse(Routes.CHATGPT_RESPONSE == Routes.CHATGPT)
    }

    // ------------------------------ сценарий 5: этап A — кулинарная консультация

    @Test
    fun `сценарий 5 - этап A запрещает технический вывод до утверждения`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertTrue(prompt.contains("ЭТАП A. КУЛИНАРНАЯ КОНСУЛЬТАЦИЯ"))
        assertTrue(prompt.contains("не выводи JSON и техническую информацию до утверждения рецепта"))
        assertTrue(prompt.contains("при необходимости задавай уточняющие вопросы"))
        assertTrue(prompt.contains("предлагай несколько вариантов блюд"))
        assertTrue(prompt.contains("учитывай пожелания по стоимости и сложности"))
        assertTrue(
            prompt.contains(
                "если пользователь запросил конкретное блюдо, не заставляй выбирать между вариантами без необходимости"
            )
        )
    }

    // ------------------------------- сценарий 6: этап B — экспорт согласованного рецепта

    @Test
    fun `сценарий 6 - этап B перечисляет естественные команды утверждения`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertTrue(prompt.contains("ЭТАП B. ЭКСПОРТ СОГЛАСОВАННОГО РЕЦЕПТА"))
        listOf(
            "Утверждаю",
            "Подходит",
            "Сохрани рецепт",
            "Экспортируй в SK",
            "Подготовь рецепт для SK",
            "Дай код для приложения"
        ).forEach { command ->
            assertTrue("В промте нет команды «$command»", prompt.contains(command))
        }
        assertTrue(
            prompt.contains(
                "выбор одного из предложенных блюд сам по себе не завершает обсуждение"
            )
        )
    }

    @Test
    fun `сценарий 6 - этап B требует строго один json блок без пояснений`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertTrue(prompt.contains("верни строго один JSON-объект в отдельном блоке кода json"))
        assertTrue(prompt.contains("не добавляй пояснений до или после блока"))
    }

    @Test
    fun `сценарий 6 - системный промт дословно соответствует разделу 6`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        assertTrue(
            "Системные инструкции не совпадают с разделом 6 задания",
            prompt.contains(systemInstructions)
        )
    }

    @Test
    fun `сценарий 6 - схема импорта добавляется после инструкций`() {
        val prompt = ChatGpt.buildPrompt(fullRequest)
        val instructionsEnd = prompt.indexOf("Перед выводом проверь корректность структуры JSON")
        val schemaStart = prompt.indexOf("СХЕМА JSON")
        assertTrue(instructionsEnd > 0)
        assertTrue(schemaStart > instructionsEnd)
        assertTrue(prompt.indexOf("ПАРАМЕТРЫ ЗАПРОСА") > instructionsEnd)
    }

    // ---------------------------------- сценарий 25: данные рецептов не теряются

    @Test
    fun `сценарий 25 - модель рецепта сохраняет порции сложность и время`() {
        val fields = RecipeDraft::class.java.declaredFields.map { it.name }.toSet()
        assertTrue(fields.contains("servings"))
        assertTrue(fields.contains("difficulty"))
        assertTrue(fields.contains("prep_time_minutes"))
        assertTrue(fields.contains("cook_time_minutes"))
        assertTrue(fields.contains("ingredients"))
        assertTrue(fields.contains("steps"))
        assertTrue(fields.contains("tips"))
    }

    @Test
    fun `сценарий 25 - версия формата обмена не менялась`() {
        assertEquals(1, ChatGpt.SUPPORTED_SCHEMA_VERSION)
        assertTrue(ChatGpt.schemaJson().contains("\"schema_version\": 1"))
    }

    // ------------------------------- промт не принимается за ответ

    @Test
    fun `скопированный промт распознаётся как промт а не как ответ`() {
        val prompt = ChatGpt.buildPrompt(PromptRequest(dish = "Борщ"))
        assertTrue(isOwnPrompt(prompt, prompt))
        assertTrue(isOwnPrompt("  $prompt\n", prompt))
    }

    @Test
    fun `ответ chatgpt не путается с промтом`() {
        val prompt = ChatGpt.buildPrompt(PromptRequest(dish = "Борщ"))
        val answer = """{"schema_version": 1, "name": "Борщ"}"""
        assertFalse(isOwnPrompt(answer, prompt))
        assertFalse(isOwnPrompt("", prompt))
    }

    @Test
    fun `без скопированного промта проверка не срабатывает`() {
        assertFalse(isOwnPrompt("Любой текст", null))
        assertFalse(isOwnPrompt("Любой текст", ""))
    }

    @Test
    fun `промт предыдущей версии распознаётся по служебному заголовку`() {
        val oldPrompt = "СХЕМА JSON\n{}\nПАРАМЕТРЫ ЗАПРОСА\n- Что приготовить: Борщ"
        assertTrue(isOwnPrompt(oldPrompt, null))
    }
}
