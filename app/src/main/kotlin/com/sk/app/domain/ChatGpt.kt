package com.sk.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode

/** Запрос на генерацию рецепта в ChatGPT. */
data class PromptRequest(
    val dish: String = "",
    val servings: Int = 0,
    val difficulty: String = "",
    val maxMinutes: Int = 0,
    val availableProducts: String = "",
    val excludedProducts: String = "",
    val budget: String = "",
    val cuisine: String = "",
    val wishes: String = ""
)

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

/** Результат разбора ответа ChatGPT. */
sealed interface ImportResult {
    data class Success(val draft: RecipeDraft) : ImportResult
    data class Failure(val message: String) : ImportResult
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
        "по вкусу" to "taste"
    )

    /** Приводит единицу к поддерживаемому коду. */
    fun normalizeUnit(raw: String): String? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return null
        UNIT_ALIASES[value]?.let { return it }
        if (SUPPORTED_UNITS.contains(value)) return value
        return null
    }

    // ---------------------------------------------------------------- промт

    fun buildPrompt(request: PromptRequest): String = buildString {
        appendLine("Составь рецепт блюда на русском языке в формате JSON по схеме ниже.")
        appendLine()
        appendLine("ПАРАМЕТРЫ ЗАПРОСА")
        appendLine("- Блюдо: ${request.dish.ifBlank { "на твоё усмотрение" }}")
        if (request.servings > 0) appendLine("- Количество порций: ${request.servings}")
        if (request.difficulty.isNotBlank()) appendLine("- Желаемая сложность: ${request.difficulty}")
        if (request.maxMinutes > 0) appendLine("- Максимальное время приготовления: ${request.maxMinutes} мин")
        if (request.availableProducts.isNotBlank()) appendLine("- Имеющиеся продукты: ${request.availableProducts}")
        if (request.excludedProducts.isNotBlank()) appendLine("- Исключить продукты: ${request.excludedProducts}")
        if (request.budget.isNotBlank()) appendLine("- Желаемый бюджет: ${request.budget}")
        if (request.cuisine.isNotBlank()) appendLine("- Предпочтительная кухня: ${request.cuisine}")
        if (request.wishes.isNotBlank()) appendLine("- Дополнительные пожелания: ${request.wishes}")
        appendLine()
        appendLine("ТРЕБОВАНИЯ К ОТВЕТУ")
        appendLine("1. Весь текст ответа — на русском языке.")
        appendLine("2. Верни ТОЛЬКО JSON-объект по схеме ниже, без пояснений до или после.")
        appendLine("3. Указывай точные количества ингредиентов (числа), когда это возможно.")
        appendLine("4. Используй только эти единицы измерения: ${SUPPORTED_UNITS.joinToString(", ")}.")
        appendLine("5. Разделяй подготовку (prep_time_minutes) и приготовление (cook_time_minutes).")
        appendLine("6. Шаги должны идти последовательно, поле order — от 1 и без пропусков.")
        appendLine("7. Указывай таймеры для действий, требующих ожидания (duration_seconds).")
        appendLine("8. Обязательно укажи количество порций (servings).")
        appendLine("9. Не придумывай магазинные цены — в JSON нет поля цены.")
        appendLine("10. Поле ingredients[].id — уникальный идентификатор вида ingredient_1;")
        appendLine("    в steps[].ingredient_ids указывай только эти идентификаторы.")
        appendLine()
        appendLine("СХЕМА JSON")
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

    // ------------------------------------------------------------ разбор ответа

    /** Вырезает JSON-объект из произвольного текста. */
    fun extractJson(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        val fenced = Regex("```(?:json)?\\s*(.*?)```", RegexOption.DOT_MATCHES_ALL)
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        val source = fenced ?: text

        val start = source.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until source.length) {
            val c = source[i]
            when {
                escaped -> escaped = false
                c == '\\' && inString -> escaped = true
                c == '"' -> inString = !inString
                !inString && c == '{' -> depth++
                !inString && c == '}' -> {
                    depth--
                    if (depth == 0) return source.substring(start, i + 1)
                }
            }
        }
        return null
    }

    /** Разбор и проверка ответа ChatGPT. */
    fun parse(raw: String): ImportResult {
        if (raw.isBlank()) return ImportResult.Failure("Ответ пустой. Вставьте текст, полученный от ChatGPT.")

        val jsonText = extractJson(raw)
            ?: return ImportResult.Failure("В ответе не найден JSON-объект. Попросите ChatGPT вернуть рецепт строго в указанном формате.")

        val element: JsonElement = try {
            Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(jsonText)
        } catch (e: Exception) {
            return ImportResult.Failure("JSON повреждён: ${e.message ?: "не удалось разобрать структуру"}.")
        }

        val obj = element as? JsonObject
            ?: return ImportResult.Failure("Ожидался JSON-объект рецепта.")

        val version = obj["schema_version"]?.jsonPrimitive?.intOrNull ?: 1
        if (version > SUPPORTED_SCHEMA_VERSION) {
            return ImportResult.Failure("Версия структуры $version не поддерживается приложением (поддерживается $SUPPORTED_SCHEMA_VERSION).")
        }

        val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (name.isEmpty()) return ImportResult.Failure("В рецепте отсутствует название (поле name).")

        val servings = obj["servings"]?.jsonPrimitive?.intOrNull ?: 0
        if (servings <= 0) return ImportResult.Failure("Не указано корректное количество порций (servings).")

        val rawIngredients = obj["ingredients"]?.jsonArray ?: return ImportResult.Failure("В рецепте отсутствует список ингредиентов.")
        if (rawIngredients.isEmpty()) return ImportResult.Failure("Список ингредиентов пуст.")

        try {
        val ingredients = mutableListOf<DraftIngredient>()
        val seenIds = mutableSetOf<String>()
        rawIngredients.forEachIndexed { index, element ->
            val io = element.jsonObject
            val ingId = io["id"]?.jsonPrimitive?.content?.trim().orEmpty().ifEmpty { "ingredient_${index + 1}" }
            val ingName = io["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (ingName.isEmpty()) {
                throw ImportFailure("Ингредиент №${index + 1} без названия.")
            }
            val quantity = io["quantity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            if (quantity <= 0.0) {
                throw ImportFailure("У ингредиента «$ingName» количество должно быть больше нуля.")
            }
            val rawUnit = io["unit"]?.jsonPrimitive?.content?.trim().orEmpty()
            val unit = normalizeUnit(rawUnit)
                ?: throw ImportFailure("У ингредиента «$ingName» неподдерживаемая единица: «$rawUnit». Допустимые: ${SUPPORTED_UNITS.joinToString(", ")}.")
            if (!seenIds.add(ingId)) {
                throw ImportFailure("Повторяющийся идентификатор ингредиента: $ingId.")
            }
            ingredients += DraftIngredient(
                id = ingId,
                name = ingName,
                quantity = quantity,
                unit = unit,
                note = io["note"]?.jsonPrimitive?.content?.trim().orEmpty(),
                optional = io["optional"]?.jsonPrimitive?.booleanOrNull ?: false,
                toTaste = io["to_taste"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }

        val rawSteps = obj["steps"]?.jsonArray ?: return ImportResult.Failure("В рецепте отсутствуют шаги приготовления.")
        if (rawSteps.isEmpty()) return ImportResult.Failure("Список шагов приготовления пуст.")

        val steps = mutableListOf<DraftStep>()
        rawSteps.forEachIndexed { index, element ->
            val so = element.jsonObject
            val order = so["order"]?.jsonPrimitive?.intOrNull ?: (index + 1)
            if (order != index + 1) {
                throw ImportFailure("Шаги должны идти последовательно: ожидался номер ${index + 1}, получен $order.")
            }
            val title = so["title"]?.jsonPrimitive?.content?.trim().orEmpty()
            val description = so["description"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (description.isEmpty()) {
                throw ImportFailure("У шага №$order отсутствует описание (description).")
            }
            val refs = so["ingredient_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.trim() } ?: emptyList()
            refs.forEach { ref ->
                if (ref !in seenIds) {
                    throw ImportFailure("Шаг №$order ссылается на неизвестный ингредиент «$ref».")
                }
            }
            val timers = so["timers"]?.jsonArray?.map { t ->
                val to = t.jsonObject
                val timerName = to["name"]?.jsonPrimitive?.content?.trim().orEmpty().ifEmpty { "Таймер" }
                val seconds = to["duration_seconds"]?.jsonPrimitive?.intOrNull ?: 0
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

        val tips = obj["tips"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val tags = obj["tags"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val difficulty = obj["difficulty"]?.jsonPrimitive?.content?.trim()?.lowercase()?.let {
            if (it in setOf("easy", "medium", "hard")) it else "easy"
        } ?: "easy"

        return ImportResult.Success(
            RecipeDraft(
                schema_version = version,
                name = name,
                description = obj["description"]?.jsonPrimitive?.content?.trim().orEmpty(),
                category = obj["category"]?.jsonPrimitive?.content?.trim().orEmpty(),
                tags = tags,
                difficulty = difficulty,
                servings = servings,
                prep_time_minutes = obj["prep_time_minutes"]?.jsonPrimitive?.intOrNull?.coerceAtLeast(0) ?: 0,
                cook_time_minutes = obj["cook_time_minutes"]?.jsonPrimitive?.intOrNull?.coerceAtLeast(0) ?: 0,
                ingredients = ingredients,
                steps = steps,
                tips = tips
            )
        )
        } catch (e: ImportFailure) {
            return ImportResult.Failure(e.message ?: "Ответ не прошёл проверку.")
        }
    }

    private class ImportFailure(message: String) : Exception(message)

    /** Перевод количества из JSON в точный десятичный вид. */
    fun quantityOf(draft: DraftIngredient): BigDecimal =
        BigDecimal.valueOf(draft.quantity).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
}
