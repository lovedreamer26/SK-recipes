package com.sk.app.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Разбор чека, распознанного ChatGPT.
 *
 * Формат ответа — тот же технический JSON, что и у рецептов, но с другой
 * схемой: вместо ингредиентов приходят позиции чека, разложенные по
 * принципам работы программы (упаковка, единица измерения, цена упаковки).
 *
 * Разбор устойчив к типичным дефектам ответа модели: двойная сериализация,
 * экранирование, типографские кавычки, висячие запятые, JSON внутри
 * блока кода и объект внутри окружающего текста.
 */
object ReceiptJson {

    /** Версия схемы, которую понимает приложение. */
    const val SUPPORTED_SCHEMA_VERSION = 1

    /** Позиция чека в терминах программы SK. */
    data class Item(
        val name: String,
        val category: String = "",
        /** Сколько упаковок в позиции чека. */
        val quantity: BigDecimal = BigDecimal.ONE,
        /** Единица измерения товара: g, kg, ml, l, pcs, pack. */
        val unit: String = "pcs",
        /** Сколько товара в одной упаковке. */
        val packQuantity: BigDecimal = BigDecimal.ONE,
        /** Единица измерения упаковки. */
        val packUnit: String = "pcs",
        /** Цена одной упаковки. */
        val price: BigDecimal = BigDecimal.ZERO
    ) {
        /** Сумма позиции: цена упаковки × количество упаковок. */
        val lineTotal: BigDecimal
            get() = price.multiply(quantity).setScale(2, RoundingMode.HALF_UP)
    }

    /** Разобранный чек. */
    data class Receipt(
        val schemaVersion: Int = 1,
        val store: String = "",
        /** Дата покупки в формате ISO (yyyy-MM-dd), если её удалось разобрать. */
        val date: String = "",
        val currency: String = "RUB",
        val total: BigDecimal? = null,
        val items: List<Item> = emptyList(),
        /** Позиции, которые не удалось разобрать: они не импортируются. */
        val skipped: List<String> = emptyList()
    )

    /** Результат разбора ответа ChatGPT. */
    sealed interface Result {
        data class Success(
            val receipt: Receipt,
            val repaired: Boolean = false,
            val repairs: List<String> = emptyList()
        ) : Result

        data class Failure(val error: ImportError) : Result
    }

    /**
     * Разбор ответа ChatGPT с распознанным чеком.
     */
    fun parse(raw: String): Result {
        if (raw.isBlank()) {
            return Result.Failure(
                ImportError(
                    ImportErrorKind.EMPTY,
                    "Ответ пустой. Скопируйте распознанный чек из ChatGPT и вставьте сюда.",
                    "Вставленный текст пустой."
                )
            )
        }

        val repairs = mutableListOf<String>()
        var text = RecipeJson.clean(raw)

        // Двойная сериализация: весь ответ пришёл одной строкой.
        RecipeJson.unwrapSerialized(text)?.let { text = it }

        // Прямой разбор.
        RecipeJson.parseOrNull(text)?.let { return validate(it, repairs) }

        // JSON внутри блока кода.
        RecipeJson.fencedBlock(text)?.let { fenced ->
            val target = RecipeJson.unwrapSerialized(fenced) ?: fenced
            RecipeJson.parseOrNull(target)?.let { return validate(it, repairs) }
            val repair = RecipeJson.normalize(target)
            RecipeJson.parseOrNull(repair.text)?.let {
                return validate(it, repairs + repair.notes, repaired = repair.changed)
            }
        }

        // Объект внутри окружающего текста.
        var fallback: Result.Failure? = null
        for (candidate in RecipeJson.candidates(text)) {
            when (val attempt = attemptCandidate(candidate)) {
                is Result.Success -> return attempt
                is Result.Failure -> if (fallback == null) fallback = attempt
            }
        }
        if (fallback != null) return fallback

        // Последняя попытка — нормализация всего текста.
        val repair = RecipeJson.normalize(text)
        RecipeJson.parseOrNull(repair.text)?.let {
            return validate(it, repairs + repair.notes, repaired = repair.changed)
        }
        return brokenAnswer(text, raw)
    }

    /** Разбор одного выделенного фрагмента: сначала как есть, затем с нормализацией. */
    private fun attemptCandidate(candidate: String): Result {
        RecipeJson.parseOrNull(candidate)?.let { return validate(it, emptyList()) }
        val repair = RecipeJson.normalize(candidate)
        RecipeJson.parseOrNull(repair.text)?.let {
            return validate(it, repair.notes, repaired = repair.changed)
        }
        return brokenAnswer(candidate, candidate)
    }

    /** Проверка структуры чека и его позиций. */
    private fun validate(
        element: JsonElement,
        repairs: List<String>,
        repaired: Boolean = false
    ): Result {
        val obj = element as? JsonObject
            ?: return Result.Failure(
                ImportError(
                    ImportErrorKind.STRUCTURE,
                    "Не удалось распознать структуру чека.",
                    "Ожидался JSON-объект чека, получено: ${element.javaClass.simpleName}."
                )
            )

        val version = obj.intValue("schema_version") ?: 1
        if (version > SUPPORTED_SCHEMA_VERSION) {
            return Result.Failure(
                ImportError(
                    ImportErrorKind.UNSUPPORTED_VERSION,
                    "Версия формата чека не поддерживается.",
                    "Версия структуры $version не поддерживается приложением " +
                        "(поддерживается $SUPPORTED_SCHEMA_VERSION)."
                )
            )
        }

        val rawItems = obj["items"] as? JsonArray
        if (rawItems == null) {
            return Result.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "В ответе отсутствует список позиций чека.",
                    "Поле items не найдено или имеет другой тип."
                )
            )
        }
        if (rawItems.isEmpty()) {
            return Result.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "Список позиций чека пуст.",
                    "Поле items — пустой массив."
                )
            )
        }

        val items = mutableListOf<Item>()
        val skipped = mutableListOf<String>()
        rawItems.forEachIndexed { index, element ->
            val io = element as? JsonObject
            if (io == null) {
                skipped += "Позиция №${index + 1}: записана не как объект"
                return@forEachIndexed
            }
            val name = io.textValue("name")
            if (name.isEmpty()) {
                skipped += "Позиция №${index + 1}: без названия"
                return@forEachIndexed
            }
            val price = io.decimalValue("price") ?: BigDecimal.ZERO
            if (price.signum() <= 0) {
                skipped += "Позиция «$name»: без цены"
                return@forEachIndexed
            }
            val unit = ChatGpt.normalizeUnit(io.textValue("unit")) ?: "pcs"
            val packUnit = ChatGpt.normalizeUnit(io.textValue("pack_unit")) ?: unit
            val quantity = io.decimalValue("quantity")?.takeIf { it.signum() > 0 } ?: BigDecimal.ONE
            val packQuantity = io.decimalValue("pack_quantity")?.takeIf { it.signum() > 0 }
                ?: quantity
            items += Item(
                name = name,
                category = io.textValue("category"),
                quantity = quantity,
                unit = unit,
                packQuantity = packQuantity,
                packUnit = packUnit,
                price = price.setScale(2, RoundingMode.HALF_UP)
            )
        }

        if (items.isEmpty()) {
            return Result.Failure(
                ImportError(
                    ImportErrorKind.MISSING_FIELD,
                    "Не удалось разобрать ни одной позиции чека.",
                    "В ответе есть только позиции без названия или без цены: " +
                        skipped.joinToString("; ")
                )
            )
        }

        val currency = obj.textValue("currency").ifBlank { "RUB" }.uppercase()
        val total = obj.decimalValue("total")
            ?: items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.lineTotal) }

        return Result.Success(
            Receipt(
                schemaVersion = version,
                store = obj.textValue("store"),
                date = obj.textValue("date"),
                currency = currency,
                total = total.setScale(2, RoundingMode.HALF_UP),
                items = items,
                skipped = skipped
            ),
            repaired = repaired || repairs.isNotEmpty(),
            repairs = repairs
        )
    }

    /** Ответ не удалось распознать: понятное сообщение и технические подробности. */
    private fun brokenAnswer(candidate: String, raw: String): Result.Failure {
        val repair = RecipeJson.normalize(candidate)
        val error = RecipeJson.tryParse(repair.text).second ?: "структура не соответствует схеме чека"
        val looksLikeText = !candidate.contains('"')
        if (looksLikeText) {
            return Result.Failure(
                ImportError(
                    ImportErrorKind.NOT_TECHNICAL,
                    "Похоже, вставлен не распознанный чек, а обычный текст.",
                    "В ответе нет JSON-объекта чека. Первые символы ответа: " +
                        raw.trim().take(120).replace("\n", " ")
                )
            )
        }
        return Result.Failure(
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
}

// ------------------------------------------------------------- чтение полей

/** Текстовое поле: строка обрезается, нечисловые значения игнорируются. */
private fun JsonObject.textValue(key: String): String =
    (this[key] as? JsonPrimitive)?.content?.trim().orEmpty()

/**
 * Денежное поле: принимается и число, и строка с числом (в том числе с запятой).
 * Деньги не терпят приближений — значение остаётся точным десятичным числом.
 */
private fun JsonObject.decimalValue(key: String): BigDecimal? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    val raw = primitive.content.trim()
    if (raw.isEmpty()) return null
    val normalized = raw.replace(" ", "").replace(',', '.').replace("\u00A0", "")
    return runCatching { BigDecimal(normalized) }.getOrNull()
}

/** Целочисленное поле. */
private fun JsonObject.intValue(key: String): Int? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    val raw = primitive.content.trim()
    if (raw.isEmpty()) return null
    return raw.replace(',', '.').toDoubleOrNull()?.toInt()
}
