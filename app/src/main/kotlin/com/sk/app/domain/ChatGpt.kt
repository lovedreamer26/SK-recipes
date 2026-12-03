package com.sk.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode

/** Параметры запроса рецепта в ChatGPT. */
data class PromptRequest(
    val dish: String = "",
    val availableProducts: String = "",
    val excludedProducts: String = "",
    val budget: String = "",
    val wishes: String = ""
)

/**
 * Служебный заголовок нашего промта. В ответе ChatGPT его не бывает.
 */
private const val PROMPT_MARKER = "ПАРАМЕТРЫ ЗАПРОСА"

/**
 * Является ли текст тем самым промтом, который приложение скопировало.
 *
 * Ответом ChatGPT промт быть не может. Такая проверка нужна, потому что после
 * копирования промта в буфер обмена системная клавиатура (или сама система)
 * может вставить содержимое буфера в пустое поле ответа — а ответом это
 * не является, и импорт такого текста бессмыслен.
 */
fun isOwnPrompt(text: String, prompt: String?): Boolean {
    val copied = prompt?.trim().orEmpty()
    if (copied.isNotEmpty() && text.trim() == copied) return true
    // Служебный заголовок есть только у нашего промта — так распознаётся
    // и промт, скопированный в предыдущей версии приложения.
    return text.contains(PROMPT_MARKER)
}

@Serializable
data class DraftIngredient(
    val id: String = "",
    val name: String = "",
    val quantity: Double = 0.0,
    val unit: String = "",
    val note: String = "",
    val optional: Boolean = false,
    @SerialName("to_taste") val toTaste: Boolean = false
)

@Serializable
data class DraftTimer(
    val name: String = "",
    val duration_seconds: Int = 0
)

@Serializable
data class DraftStep(
    val order: Int = 0,
    val title: String = "",
    val description: String = "",
    val ingredient_ids: List<String> = emptyList(),
    val timers: List<DraftTimer> = emptyList()
)

/** Разобранный рецепт — черновик для предпросмотра импорта. */
@Serializable
data class RecipeDraft(
    val schema_version: Int = 1,
    val name: String = "",
    val description: String = "",
    val category: String = "",
    val tags: List<String> = emptyList(),
    val difficulty: String = "easy",
    val servings: Int = 0,
    val prep_time_minutes: Int = 0,
    val cook_time_minutes: Int = 0,
    val ingredients: List<DraftIngredient> = emptyList(),
    val steps: List<DraftStep> = emptyList(),
    val tips: List<String> = emptyList()
)

/** Тип ошибки импорта — определяет, что показать пользователю. */
enum class ImportErrorKind {
    /** Ответ пустой. */
    EMPTY,

    /** Вместо технического рецепта пришёл обычный текст диалога. */
    NOT_TECHNICAL,

    /** Структуру рецепта распознать не удалось. */
    STRUCTURE,

    /** В ответе есть повреждённые символы, которые нельзя исправить безопасно. */
    CORRUPTED,

    /** Нет обязательного поля рецепта. */
    MISSING_FIELD,

    /** Версия формата не поддерживается. */
    UNSUPPORTED_VERSION
}

/** Ошибка импорта: понятный текст для пользователя и технические подробности. */
data class ImportError(
    val kind: ImportErrorKind,
    val title: String,
    val details: String
)

/** Результат разбора ответа ChatGPT. */
sealed interface ImportResult {
    data class Success(
        val draft: RecipeDraft,
        val repaired: Boolean = false,
        val repairs: List<String> = emptyList()
    ) : ImportResult

    data class Failure(val error: ImportError) : ImportResult
}

object ChatGpt {

    const val SUPPORTED_SCHEMA_VERSION = 1

    /** Единицы, которые приложение умеет считать. */
    val SUPPORTED_UNITS = listOf(
        "g", "kg", "mg", "ml", "l", "pcs", "pack", "bunch", "clove", "tsp", "tbsp", "cup", "pinch", "taste"
    )

    private val UNIT_ALIASES = mapOf(
        "г" to "g", "гр" to "g", "грамм" to "g", "граммы" to "g", "граммов" to "g",
        "кг" to "kg", "килограмм" to "kg", "килограмма" to "kg",
        "мг" to "mg", "миллиграмм" to "mg",
        "мл" to "ml", "миллилитр" to "ml", "миллилитра" to "ml",
        "л" to "l", "л." to "l", "литр" to "l", "литра" to "l",
        "шт" to "pcs", "шт." to "pcs", "штука" to "pcs", "штуки" to "pcs", "штук" to "pcs",
        "уп" to "pack", "уп." to "pack", "упаковка" to "pack", "упаковки" to "pack", "упаковку" to "pack",
        "пучок" to "bunch", "пучки" to "bunch", "пучка" to "bunch",
        "зубчик" to "clove", "зубчики" to "clove", "зубчика" to "clove",
        "ч.л." to "tsp", "ч.л" to "tsp", "ч. л." to "tsp", "ч. л" to "tsp",
        "чайная ложка" to "tsp", "чайные ложки" to "tsp",
        "ст.л." to "tbsp", "ст.л" to "tbsp", "ст. л." to "tbsp", "ст. л" to "tbsp",
        "столовая ложка" to "tbsp", "столовые ложки" to "tbsp",
        "стакан" to "cup", "стаканы" to "cup", "стак." to "cup",
        "щепотка" to "pinch", "щепотки" to "pinch",
        "по вкусу" to "taste",
        // Обозначения, которые часто встречаются в ответах ChatGPT.
        "cloves" to "clove", "to_taste" to "taste", "to taste" to "taste",
        "null" to "taste", "нет" to "taste",
        "sprig" to "pcs", "sprigs" to "pcs", "leaf" to "pcs", "leaves" to "pcs",
        "piece" to "pcs", "pieces" to "pcs", "slice" to "pcs", "slices" to "pcs",
        "handful" to "pcs", "кусок" to "pcs", "ломтик" to "pcs", "пучок зелени" to "bunch",
        "can" to "pack", "cans" to "pack", "jar" to "pack", "jars" to "pack",
        "bottle" to "pack", "bottles" to "pack", "банка" to "pack", "бутылка" to "pack",
        "stick" to "pcs", "dash" to "tsp", "dashes" to "tsp",
        "drop" to "tsp", "drops" to "tsp", "капля" to "tsp"
    )

    /**
     * Приводит единицу к поддерживаемому коду.
     * Поддерживаются распространённые обозначения, множественные формы
     * и русские названия в родительном падеже.
     */
    fun normalizeUnit(raw: String): String? {
        var value = raw.trim().lowercase()
        while (value.isNotEmpty() && (value.endsWith('.') || value.endsWith(','))) {
            value = value.dropLast(1).trim()
        }
        if (value.isEmpty()) return null
        UNIT_ALIASES[value]?.let { return it }
        if (SUPPORTED_UNITS.contains(value)) return value
        // Множественная форма: cloves → clove, packs → pack.
        if (value.endsWith("s")) {
            val singular = value.dropLast(1)
            if (SUPPORTED_UNITS.contains(singular)) return singular
            if (singular.endsWith("es")) {
                val short = singular.dropLast(2)
                if (SUPPORTED_UNITS.contains(short)) return short
            }
        }
        return null
    }

    // ---------------------------------------------------------------- промт

    /**
     * Проверка минимально необходимых данных.
     * Обязательно хотя бы одно: желаемое блюдо или имеющиеся продукты.
     * Остальные поля необязательны.
     */
    fun validateRequest(request: PromptRequest): String? =
        if (request.dish.isBlank() && request.availableProducts.isBlank()) {
            "Укажите, что хотите приготовить, или перечислите имеющиеся продукты."
        } else {
            null
        }

    /** Запрос готов к формированию промта. */
    fun isRequestReady(request: PromptRequest): Boolean = validateRequest(request) == null

    /**
     * Системные инструкции для ChatGPT.
     * Общение с пользователем идёт обычным языком, технический JSON — только
     * после явного утверждения рецепта.
     */
    private const val SYSTEM_INSTRUCTIONS = """Ты — кулинарный помощник приложения SK.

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

    /** Описание первого этапа — живое общение о блюде. */
    private const val STAGE_A = """ЭТАП A. КУЛИНАРНАЯ КОНСУЛЬТАЦИЯ
- общайся с пользователем на русском языке;
- предлагай блюда в красивом, понятном человеку формате;
- учитывай имеющиеся продукты и пожелания;
- при необходимости задавай уточняющие вопросы;
- предлагай несколько вариантов блюд, если пользователь ещё не определился;
- показывай названия блюд, описания, ингредиенты и особенности приготовления;
- позволяй изменять рецепт, обсуждать количество порций и заменять ингредиенты;
- учитывай пожелания по стоимости и сложности;
- не выводи JSON и техническую информацию до утверждения рецепта;
- если пользователь запросил конкретное блюдо, не заставляй выбирать между вариантами без необходимости."""

    /** Описание второго этапа — технический экспорт согласованного рецепта. */
    private const val STAGE_B = """ЭТАП B. ЭКСПОРТ СОГЛАСОВАННОГО РЕЦЕПТА
- только после явного утверждения рецепта пользователем подготовь технический ответ;
- естественные команды утверждения: «Утверждаю», «Подходит», «Сохрани рецепт», «Экспортируй в SK», «Подготовь рецепт для SK», «Дай код для приложения»;
- выбор одного из предложенных блюд сам по себе не завершает обсуждение, если рецепт ещё не согласован;
- верни строго один JSON-объект в отдельном блоке кода json;
- не добавляй пояснений до или после блока;
- JSON должен содержать окончательную согласованную версию рецепта."""

    /** Схема импорта — она же попадает в промт и в запрос на исправление. */
    fun schemaJson(): String = buildString {
        appendLine("""{""")
        appendLine("""  "schema_version": 1,""")
        appendLine("""  "name": "Название блюда",""")
        appendLine("""  "description": "Краткое описание",""")
        appendLine("""  "category": "Одна из категорий: Завтраки, Супы, Салаты, Основные блюда, Гарниры, Мясные блюда, Рыбные блюда, Выпечка, Десерты, Напитки, Закуски, Соусы, Семейные рецепты, Другое",""")
        appendLine("""  "tags": ["тег1", "тег2"],""")
        appendLine("""  "difficulty": "easy | medium | hard",""")
        appendLine("""  "servings": 4,""")
        appendLine("""  "prep_time_minutes": 10,""")
        appendLine("""  "cook_time_minutes": 25,""")
        appendLine("""  "ingredients": [""")
        appendLine("""    {""")
        appendLine("""      "id": "ingredient_1",""")
        appendLine("""      "name": "Название ингредиента",""")
        appendLine("""      "quantity": 500,""")
        appendLine("""      "unit": "g",""")
        appendLine("""      "note": "",""")
        appendLine("""      "optional": false,""")
        appendLine("""      "to_taste": false""")
        appendLine("""    }""")
        appendLine("""  ],""")
        appendLine("""  "steps": [""")
        appendLine("""    {""")
        appendLine("""      "order": 1,""")
        appendLine("""      "title": "Краткий заголовок шага",""")
        appendLine("""      "description": "Подробное описание действия",""")
        appendLine("""      "ingredient_ids": ["ingredient_1"],""")
        appendLine("""      "timers": [""")
        appendLine("""        { "name": "Название таймера", "duration_seconds": 600 }""")
        appendLine("""      ]""")
        appendLine("""    }""")
        appendLine("""  ],""")
        appendLine("""  "tips": ["Совет по приготовлению"]""")
        appendLine("""}""")
    }

    /** Формирует технический промт для ChatGPT. */
    fun buildPrompt(request: PromptRequest): String = buildString {
        appendLine(SYSTEM_INSTRUCTIONS)
        appendLine()
        appendLine(STAGE_A)
        appendLine()
        appendLine(STAGE_B)
        appendLine()
        appendLine("ПАРАМЕТРЫ ЗАПРОСА")
        if (request.dish.isNotBlank()) appendLine("- Что приготовить: ${request.dish.trim()}")
        if (request.availableProducts.isNotBlank()) {
            appendLine("- Имеющиеся продукты: ${request.availableProducts.trim()}")
        }
        if (request.excludedProducts.isNotBlank()) {
            appendLine("- Исключаемые продукты: ${request.excludedProducts.trim()}")
        }
        if (request.budget.isNotBlank()) appendLine("- Желаемый бюджет: ${request.budget.trim()}")
        if (request.wishes.isNotBlank()) {
            appendLine("- Дополнительные пожелания: ${request.wishes.trim()}")
        }
        appendLine()
        appendLine("СХЕМА JSON")
        append(schemaJson())
    }

    /**
     * Запрос на исправление: исходный ответ, найденная ошибка, схема и требование
     * вернуть корректный JSON, не меняя содержание рецепта.
     */
    fun buildRepairRequest(originalAnswer: String, details: String): String = buildString {
        appendLine("Ты — технический исправитель рецептов приложения SK.")
        appendLine()
        appendLine("Мой ответ не импортируется приложением.")
        appendLine("Обнаруженная ошибка:")
        appendLine(details.trim())
        appendLine()
        appendLine("Исправь ответ и верни ТОЛЬКО один корректный JSON-объект в отдельном блоке кода json.")
        appendLine()
        appendLine("ТРЕБОВАНИЯ")
        appendLine("1. Не изменяй содержание рецепта: ингредиенты, количества, порции, шаги и таймеры остаются как есть.")
        appendLine("2. Не экранируй квадратные или фигурные скобки.")
        appendLine("3. Не добавляй обратные слеши перед структурными кавычками.")
        appendLine("4. Не превращай весь JSON-объект в строку.")
        appendLine("5. Не используй комментарии внутри JSON и висячие запятые.")
        appendLine("6. Числовые значения передавай числами.")
        appendLine("7. Не придумывай магазинные цены.")
        appendLine("8. Перед выводом проверь корректность структуры JSON.")
        appendLine()
        appendLine("СХЕМА JSON")
        append(schemaJson())
        appendLine()
        appendLine("ИСХОДНЫЙ ОТВЕТ (исправь его, ничего не потеряв)")
        appendLine("---")
        appendLine(originalAnswer.trim())
        appendLine("---")
    }

    // ------------------------------------------------------------ разбор ответа

    /**
     * Разбор ответа ChatGPT.
     *
     * Порядок обработки: очистка → двойная сериализация → прямой разбор →
     * блок кода → объект внутри окружающего текста → ограниченная нормализация →
     * повторный строгий разбор → проверка модели рецепта.
     */
    fun parse(raw: String): ImportResult {
        if (raw.isBlank()) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.EMPTY,
                    "Ответ пустой. Скопируйте рецепт из ChatGPT и вставьте сюда.",
                    "Вставленный текст пустой."
                )
            )
        }

        val repairs = mutableListOf<String>()
        var text = RecipeJson.clean(raw)

        // Двойная сериализация: весь ответ пришёл одной строкой.
        RecipeJson.unwrapSerialized(text)?.let { text = it }

        // Прямой разбор.
        RecipeJson.parseOrNull(text)?.let { return validateDraft(it, repairs) }

        // JSON внутри блока кода.
        RecipeJson.fencedBlock(text)?.let { fenced ->
            // Ответ-строка внутри блока кода тоже распаковывается.
            val target = RecipeJson.unwrapSerialized(fenced) ?: fenced
            RecipeJson.parseOrNull(target)?.let { return validateDraft(it, repairs) }
            val repair = RecipeJson.normalize(target)
            RecipeJson.parseOrNull(repair.text)?.let {
                return validateDraft(it, repairs + repair.notes, repaired = repair.changed)
            }
        }

        // Объект внутри окружающего текста: выбирается именно рецепт,
        // а не первый попавшийся разобранный объект.
        val candidates = RecipeJson.candidates(text)
        var fallback: ImportResult.Failure? = null
        for (candidate in candidates) {
            when (val attempt = attemptCandidate(candidate)) {
                is ImportResult.Success -> return attempt
                is ImportResult.Failure -> if (fallback == null) fallback = attempt
            }
        }
        if (fallback != null) return fallback

        // Последняя попытка — нормализация всего текста.
        val repair = RecipeJson.normalize(text)
        RecipeJson.parseOrNull(repair.text)?.let {
            return validateDraft(it, repairs + repair.notes, repaired = repair.changed)
        }
        return brokenAnswer(text, raw)
    }

    /** Разбор одного выделенного фрагмента: сначала как есть, затем с нормализацией. */
    private fun attemptCandidate(candidate: String): ImportResult {
        RecipeJson.parseOrNull(candidate)?.let { return validateDraft(it, emptyList()) }
        val repair = RecipeJson.normalize(candidate)
        RecipeJson.parseOrNull(repair.text)?.let {
            return validateDraft(it, repair.notes, repaired = repair.changed)
        }
        return brokenAnswer(candidate, candidate)
    }

    /** Проверка структуры и полей рецепта. */
    private fun validateDraft(
        element: JsonElement,
        repairs: List<String>,
        repaired: Boolean = false
    ): ImportResult {
        val obj = element as? JsonObject
            ?: return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.STRUCTURE,
                    "Не удалось распознать структуру рецепта.",
                    "Ожидался JSON-объект рецепта, получено: ${element.javaClass.simpleName}."
                )
            )

        val version = obj.intValue("schema_version") ?: 1
        if (version > SUPPORTED_SCHEMA_VERSION) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.UNSUPPORTED_VERSION,
                    "Версия формата рецепта не поддерживается.",
                    "Версия структуры $version не поддерживается приложением " +
                        "(поддерживается $SUPPORTED_SCHEMA_VERSION)."
                )
            )
        }

        val name = obj.textValue("name")
        if (name.isEmpty()) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "В ответе отсутствует название блюда.",
                    "Поле name пустое или не найдено."
                )
            )
        }

        // Пример из схемы импорта — не рецепт: его нельзя импортировать.
        if (isSchemaTemplate(name, obj)) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.NOT_TECHNICAL,
                    "Похоже, вставлен пример схемы, а не готовый рецепт.",
                    "Название «$name» совпадает с примером из схемы импорта SK. " +
                        "Нужен ответ ChatGPT с заполненным рецептом."
                )
            )
        }

        val servings = obj.intValue("servings") ?: 0
        if (servings <= 0) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "В ответе отсутствует количество порций.",
                    "Поле servings должно быть положительным целым числом, получено: " +
                        "${obj.textValue("servings").ifEmpty { "ничего" }}."
                )
            )
        }

        val rawIngredients = obj["ingredients"] as? JsonArray
        if (rawIngredients == null) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "В ответе отсутствует список ингредиентов.",
                    "Поле ingredients не найдено или имеет другой тип."
                )
            )
        }
        if (rawIngredients.isEmpty()) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "Список ингредиентов пуст.",
                    "Поле ingredients — пустой массив."
                )
            )
        }

        val ingredients = mutableListOf<DraftIngredient>()
        val seenIds = mutableSetOf<String>()
        try {
            rawIngredients.forEachIndexed { index, element ->
                val io = element as? JsonObject ?: throw ImportFailure(
                    "Ингредиент №${index + 1} записан не как объект."
                )
                val ingId = io.textValue("id").ifEmpty { "ingredient_${index + 1}" }
                val ingName = io.textValue("name")
                if (ingName.isEmpty()) {
                    throw ImportFailure("Ингредиент №${index + 1} без названия.")
                }
                val toTaste = io.boolValue("to_taste") ?: false
                val rawUnit = io.textValue("unit")
                val unit = normalizeUnit(rawUnit)
                    ?: throw ImportFailure(
                        "У ингредиента «$ingName» неподдерживаемая единица: «$rawUnit». " +
                            "Допустимые: ${SUPPORTED_UNITS.joinToString(", ")}."
                    )
                val quantity = io.doubleValue("quantity") ?: 0.0
                // Ноль допустим только для «по вкусу»: соль, перец, зелень.
                if (quantity <= 0.0 && !toTaste && unit != "taste") {
                    throw ImportFailure(
                        "У ингредиента «$ingName» количество должно быть больше нуля."
                    )
                }
                if (!seenIds.add(ingId)) {
                    throw ImportFailure("Повторяющийся идентификатор ингредиента: $ingId.")
                }
                ingredients += DraftIngredient(
                    id = ingId,
                    name = ingName,
                    quantity = quantity,
                    unit = unit,
                    note = io.textValue("note"),
                    optional = io.boolValue("optional") ?: false,
                    toTaste = toTaste
                )
            }
        } catch (failure: ImportFailure) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "Не удалось разобрать список ингредиентов.",
                    failure.message ?: "Неизвестная ошибка разбора ингредиентов."
                )
            )
        }

        val rawSteps = obj["steps"] as? JsonArray
        if (rawSteps == null) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "В ответе отсутствуют шаги приготовления.",
                    "Поле steps не найдено или имеет другой тип."
                )
            )
        }
        if (rawSteps.isEmpty()) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "Список шагов приготовления пуст.",
                    "Поле steps — пустой массив."
                )
            )
        }

        val steps = mutableListOf<DraftStep>()
        try {
            rawSteps.forEachIndexed { index, element ->
                val so = element as? JsonObject
                    ?: throw ImportFailure("Шаг №${index + 1} записан не как объект.")
                val order = so.intValue("order") ?: (index + 1)
                if (order != index + 1) {
                    throw ImportFailure(
                        "Шаги должны идти последовательно: ожидался номер ${index + 1}, получен $order."
                    )
                }
                val title = so.textValue("title")
                val description = so.textValue("description")
                if (description.isEmpty()) {
                    throw ImportFailure("У шага №$order отсутствует описание (description).")
                }
                val refs = (so["ingredient_ids"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }
                    ?: emptyList()
                refs.forEach { ref ->
                    if (ref !in seenIds) {
                        throw ImportFailure("Шаг №$order ссылается на неизвестный ингредиент «$ref».")
                    }
                }
                val timers = (so["timers"] as? JsonArray)?.map { t ->
                    val to = t as? JsonObject
                        ?: throw ImportFailure("У таймера шага №$order неверная запись.")
                    val timerName = to.textValue("name").ifEmpty { "Таймер" }
                    val seconds = to.intValue("duration_seconds") ?: 0
                    if (seconds <= 0) {
                        throw ImportFailure("У таймера «$timerName» некорректная длительность.")
                    }
                    DraftTimer(name = timerName, duration_seconds = seconds)
                } ?: emptyList()
                steps += DraftStep(
                    order = order,
                    title = title,
                    description = description,
                    ingredient_ids = refs,
                    timers = timers
                )
            }
        } catch (failure: ImportFailure) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "Не удалось разобрать шаги приготовления.",
                    failure.message ?: "Неизвестная ошибка разбора шагов."
                )
            )
        }

        val tips = (obj["tips"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }
            ?.filter { it.isNotEmpty() } ?: emptyList()
        val tags = (obj["tags"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }
            ?.filter { it.isNotEmpty() } ?: emptyList()
        val difficulty = obj.textValue("difficulty").lowercase()
            .let { if (it in setOf("easy", "medium", "hard")) it else "easy" }

        return ImportResult.Success(
            RecipeDraft(
                schema_version = version,
                name = name,
                description = obj.textValue("description"),
                category = obj.textValue("category"),
                tags = tags,
                difficulty = difficulty,
                servings = servings,
                prep_time_minutes = (obj.intValue("prep_time_minutes") ?: 0).coerceAtLeast(0),
                cook_time_minutes = (obj.intValue("cook_time_minutes") ?: 0).coerceAtLeast(0),
                ingredients = ingredients,
                steps = steps,
                tips = tips
            ),
            repaired = repaired || repairs.isNotEmpty(),
            repairs = repairs
        )
    }

    /**
     * Признаки примера из схемы импорта: такие значения не встречаются в готовом рецепте.
     * Пример нужен в промте, но импортировать его как рецепт нельзя.
     */
    private val SCHEMA_PLACEHOLDERS = setOf(
        "Название блюда",
        "Название ингредиента",
        "Краткий заголовок шага",
        "Подробное описание действия",
        "Название таймера"
    )

    /** Похоже ли содержимое на пример схемы, а не на рецепт. */
    private fun isSchemaTemplate(name: String, obj: JsonObject): Boolean {
        if (name.trim() in SCHEMA_PLACEHOLDERS) return true
        val ingredients = obj["ingredients"] as? JsonArray ?: return false
        return ingredients.any { element ->
            val ingredient = element as? JsonObject ?: return@any false
            ingredient.textValue("name").trim() in SCHEMA_PLACEHOLDERS
        }
    }

    /** Ответ не удалось распознать: понятное сообщение и технические подробности. */    private fun brokenAnswer(candidate: String, raw: String): ImportResult.Failure {
        val repair = RecipeJson.normalize(candidate)
        val error = RecipeJson.tryParse(repair.text).second ?: "структура не соответствует схеме рецепта"
        val looksLikeText = !candidate.contains('"')
        if (looksLikeText) {
            return ImportResult.Failure(
                ImportError(
                    ImportErrorKind.NOT_TECHNICAL,
                    "Вы ещё не получили технический рецепт. Утвердите блюдо в ChatGPT " +
                        "и попросите экспортировать его в SK.",
                    "В ответе нет JSON-объекта рецепта. Первые символы ответа: " +
                        raw.trim().take(120).replace("\n", " ")
                )
            )
        }
        return ImportResult.Failure(
            ImportError(
                ImportErrorKind.CORRUPTED,
                "В ответе обнаружены повреждённые символы, которые невозможно безопасно исправить.",
                buildString {
                    appendLine(error)
                    if (repair.notes.isNotEmpty()) {
                        appendLine("Попытки исправления: ${repair.notes.joinToString("; ")}.")
                    }
                    append("Исправленный фрагмент: ").append(repair.text.take(200))
                }
            )
        )
    }

    /** Перевод количества из JSON в точный десятичный вид. */
    fun quantityOf(draft: DraftIngredient): BigDecimal =
        BigDecimal.valueOf(draft.quantity).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()

    private class ImportFailure(message: String) : Exception(message)
}

// ------------------------------------------------------------- чтение полей

/** Текстовое поле: строка обрезается, нечисловые значения игнорируются. */
private fun JsonObject.textValue(key: String): String =
    (this[key] as? JsonPrimitive)?.content?.trim().orEmpty()

/** Числовое поле: принимается и число, и строка с числом (в том числе с запятой). */
private fun JsonObject.doubleValue(key: String): Double? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    val raw = primitive.content.trim()
    if (raw.isEmpty()) return null
    return raw.replace(',', '.').toDoubleOrNull()
}

/** Целочисленное поле. */
private fun JsonObject.intValue(key: String): Int? = doubleValue(key)?.toInt()

/** Логическое поле: принимается и флаг, и строка «да»/«нет». */
private fun JsonObject.boolValue(key: String): Boolean? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (!primitive.isString) return primitive.content.toBooleanStrictOrNull()
    return when (primitive.content.trim().lowercase()) {
        "true", "да", "yes", "1" -> true
        "false", "нет", "no", "0" -> false
        else -> null
    }
}
