package com.sk.app.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Разбор ответа ChatGPT со списком покупок.
 *
 * Формат ответа — отдельная версионируемая схема `sk-purchase`: у товара
 * есть цены, ссылки и характеристики, которых нет у рецепта, поэтому
 * схема импорта кухни не переиспользуется.
 *
 * Разбор снисходительный: принимается и чистый JSON, и JSON в блоке кода,
 * и JSON с текстом вокруг. Ошибка в одной записи не отменяет остальные.
 */
object PurchaseJson {

    /** Версия схемы ответа. */
    const val SCHEMA_VERSION = 1

    /** Служебный заголовок нашего промта: в ответе ChatGPT его не бывает. */
    const val MARKER = "ПОДБОР ПОКУПОК ДЛЯ SK"

    /** Ключи, под которыми может лежать список товаров. */
    private val LIST_KEYS = listOf("items", "products", "purchases", "recommendations", "results")

    /** Товар из ответа ChatGPT: рекомендация, а не данные магазина. */
    data class Draft(
        val title: String,
        val url: String = "",
        val shop: String = "",
        val price: java.math.BigDecimal? = null,
        val currency: String = "RUB",
        val sku: String? = null,
        val description: String = "",
        val characteristics: Map<String, String> = emptyMap(),
        val pros: List<String> = emptyList(),
        val cons: List<String> = emptyList(),
        val reason: String = "",
        val rating: Double? = null,
        val reviews: Int? = null,
        val quantity: Int = 1
    )

    /** Результат разбора. */
    sealed interface Result {
        /** Разбор удался хотя бы частично. */
        data class Success(val drafts: List<Draft>, val errors: List<String>) : Result

        /** Разобрать не удалось. */
        data class Failure(val message: String) : Result
    }

    /** Разбор ответа. */
    fun parse(text: String): Result {
        val cleaned = RecipeJson.clean(text)
        if (cleaned.isBlank()) {
            return Result.Failure("Вставьте ответ ChatGPT со списком товаров.")
        }
        directCandidates(cleaned).forEach { element ->
            fromElement(element)?.let { return it }
        }
        RecipeJson.fencedBlock(cleaned)?.let { fenced ->
            val target = RecipeJson.unwrapSerialized(fenced) ?: fenced
            directCandidates(target).forEach { element ->
                fromElement(element)?.let { return it }
            }
        }
        for (candidate in RecipeJson.candidates(cleaned)) {
            directCandidates(candidate).forEach { element ->
                fromElement(element)?.let { return it }
            }
        }
        val repaired = RecipeJson.normalize(cleaned)
        directCandidates(repaired.text).forEach { element ->
            fromElement(element)?.let { return it }
        }
        return Result.Failure(
            "Не удалось разобрать ответ. Ожидается JSON по схеме sk-purchase — например " +
                "{\"schema_version\": 1, \"items\": [{\"title\": \"…\", \"url\": \"…\"}]}."
        )
    }

    private fun directCandidates(text: String): List<JsonElement> {
        val element = RecipeJson.parseOrNull(text) ?: return emptyList()
        return listOf(element)
    }

    private fun fromElement(element: JsonElement): Result.Success? = when (element) {
        is JsonObject -> {
            val list = LIST_KEYS.firstNotNullOfOrNull { key -> (element[key] as? JsonArray) }
            if (list != null) {
                fromArray(list)
            } else if (element.containsKey("title") || element.containsKey("name")) {
                fromArray(JsonArray(listOf(element)))
            } else {
                null
            }
        }

        is JsonArray -> fromArray(element)
        else -> null
    }

    private fun fromArray(array: JsonArray): Result.Success? {
        val drafts = mutableListOf<Draft>()
        val errors = mutableListOf<String>()

        array.forEachIndexed { index, item ->
            val obj = item as? JsonObject
            if (obj == null) {
                errors += "Запись ${index + 1}: ожидался объект с описанием товара"
                return@forEachIndexed
            }
            val title = string(obj, "title", "name", "название", "наименование")?.trim().orEmpty()
            if (title.isEmpty()) {
                errors += "Запись ${index + 1}: не указано название — запись пропущена"
                return@forEachIndexed
            }
            drafts += Draft(
                title = title,
                url = string(obj, "url", "link", "ссылка").orEmpty(),
                shop = string(obj, "shop", "store", "магазин", "площадка").orEmpty(),
                price = decimal(obj, "price", "цена", "cost", "amount"),
                currency = string(obj, "currency", "валюта") ?: "RUB",
                sku = string(obj, "sku", "артикул", "id"),
                description = string(obj, "description", "описание").orEmpty(),
                characteristics = characteristics(obj),
                pros = strings(obj, "pros", "advantages", "плюсы", "преимущества"),
                cons = strings(obj, "cons", "disadvantages", "минусы", "недостатки"),
                reason = string(obj, "reason", "why", "причина").orEmpty(),
                rating = double(obj, "rating", "рейтинг"),
                reviews = int(obj, "reviews", "reviewCount", "отзывы"),
                quantity = int(obj, "quantity", "count", "количество") ?: 1
            )
        }

        if (drafts.isEmpty()) return null
        return Result.Success(drafts, errors)
    }

    /** Характеристики: объект «ключ — значение» либо список объектов. */
    private fun characteristics(obj: JsonObject): Map<String, String> {
        val out = linkedMapOf<String, String>()
        when (val value = obj["characteristics"] ?: obj["specs"] ?: obj["характеристики"]) {
            is JsonObject -> value.forEach { (key, element) ->
                val text = when (element) {
                    is JsonPrimitive -> element.content
                    is JsonArray -> element.filterIsInstance<JsonPrimitive>().joinToString(", ") { it.content }
                    else -> null
                }
                if (!text.isNullOrBlank()) out[key] = text
            }

            is JsonArray -> value.forEach { element ->
                val entry = element as? JsonObject ?: return@forEach
                val name = string(entry, "name", "key", "название", "характеристика")
                val text = string(entry, "value", "значение")
                if (!name.isNullOrBlank() && !text.isNullOrBlank()) out[name] = text
            }

            else -> Unit
        }
        return out
    }

    private fun string(obj: JsonObject, vararg keys: String): String? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonNull) return@forEach
            if (value is JsonPrimitive) return value.content.takeIf { it.isNotBlank() }
            if (value is JsonArray) {
                val first = value.firstOrNull()
                if (first is JsonPrimitive) return first.content
            }
        }
        return null
    }

    private fun strings(obj: JsonObject, vararg keys: String): List<String> {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonArray) {
                return value.filterIsInstance<JsonPrimitive>().map { it.content.trim() }
                    .filter { it.isNotEmpty() }
            }
            if (value is JsonPrimitive) {
                return value.content.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
        return emptyList()
    }

    private fun decimal(obj: JsonObject, vararg keys: String): java.math.BigDecimal? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonPrimitive) {
                val cleaned = value.content.replace(" ", "").replace(" ", "").replace(",", ".")
                    .filter { it.isDigit() || it == '.' }
                if (cleaned.isNotEmpty()) {
                    runCatching { java.math.BigDecimal(cleaned) }.getOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun double(obj: JsonObject, vararg keys: String): Double? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonPrimitive) {
                value.content.replace(',', '.').toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun int(obj: JsonObject, vararg keys: String): Int? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonPrimitive) {
                value.content.trim().toIntOrNull()?.let { return it }
                value.doubleOrNull?.let { return it.toInt() }
            }
        }
        return null
    }

    /** Является ли текст нашим же промтом. */
    fun isOwnPrompt(text: String, prompt: String?): Boolean {
        val copied = prompt?.trim().orEmpty()
        if (copied.isNotEmpty() && text.trim() == copied) return true
        return text.contains(MARKER)
    }
}
