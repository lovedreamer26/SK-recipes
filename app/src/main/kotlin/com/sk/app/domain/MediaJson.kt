package com.sk.app.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Разбор ответа ChatGPT со списком тайтлов.
 *
 * Формат ответа — отдельная версионируемая схема `sk-media`, она не смешана
 * со схемой импорта рецептов: у тайтла нет ингредиентов, шагов и таймеров.
 *
 * Разбор снисходительный: принимается и чистый JSON, и JSON в блоке кода,
 * и JSON с текстом вокруг. Ошибка в одной записи не отменяет остальные —
 * она возвращается отдельным списком.
 */
object MediaJson {

    /** Версия схемы ответа. */
    const val SCHEMA_VERSION = 1

    /** Служебный заголовок нашего промта: в ответе ChatGPT его не бывает. */
    const val MARKER = "ПОДБОР ТАЙЛОВ ДЛЯ SK"

    /** Ключи, под которыми может лежать список произведений. */
    private val LIST_KEYS = listOf("titles", "items", "recommendations", "results", "media")

    /** Результат разбора. */
    sealed interface Result {
        /** Разбор удался хотя бы частично. */
        data class Success(val titles: List<MediaDraft>, val errors: List<String>) : Result

        /** Разобрать не удалось. */
        data class Failure(val message: String) : Result
    }

    /**
     * Разбор ответа.
     *
     * @param text ответ ChatGPT целиком.
     */
    fun parse(text: String): Result {
        val cleaned = RecipeJson.clean(text)
        if (cleaned.isBlank()) {
            return Result.Failure("Вставьте ответ ChatGPT со списком произведений.")
        }

        // Сначала пробуем разобрать как есть, затем — блок кода, затем — фрагменты.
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
        // Последняя попытка: починить типичные огрехи формата.
        val repaired = RecipeJson.normalize(cleaned)
        directCandidates(repaired.text).forEach { element ->
            fromElement(element)?.let { return it }
        }

        return Result.Failure(
            "Не удалось разобрать ответ. Ожидается JSON со списком произведений " +
                "по схеме sk-media — например {\"schema_version\": 1, \"titles\": [{\"title\": \"…\"}]}."
        )
    }

    /** Возможные корни ответа: целиком, блок кода, фрагменты. */
    private fun directCandidates(text: String): List<JsonElement> {
        val element = RecipeJson.parseOrNull(text) ?: return emptyList()
        return listOf(element)
    }

    /** Превращение разобранного JSON в список заготовок. */
    private fun fromElement(element: JsonElement): Result.Success? = when (element) {
        is JsonObject -> {
            val list = LIST_KEYS.firstNotNullOfOrNull { key -> (element[key] as? JsonArray) }
            if (list != null) {
                fromArray(list)
            } else if (element.containsKey("title")) {
                fromArray(JsonArray(listOf(element)))
            } else {
                null
            }
        }

        is JsonArray -> fromArray(element)
        else -> null
    }

    /** Разбор массива записей: ошибки отдельных записей не отменяют остальные. */
    private fun fromArray(array: JsonArray): Result.Success? {
        val drafts = mutableListOf<MediaDraft>()
        val errors = mutableListOf<String>()

        array.forEachIndexed { index, item ->
            val obj = item as? JsonObject
            if (obj == null) {
                errors += "Запись ${index + 1}: ожидался объект с описанием произведения"
                return@forEachIndexed
            }
            val title = string(obj, "title", "name", "название")?.trim().orEmpty()
            if (title.isEmpty()) {
                errors += "Запись ${index + 1}: не указано название — запись пропущена"
                return@forEachIndexed
            }
            drafts += MediaDraft(
                title = title,
                originalTitle = string(obj, "original_title", "originalTitle", "original_name"),
                type = parseType(string(obj, "type", "kind", "тип")),
                year = parseYear(obj),
                genres = parseGenres(obj),
                description = string(obj, "description", "summary", "описание").orEmpty(),
                reason = string(obj, "reason", "why", "причина").orEmpty(),
                rating = parseRating(obj)
            )
        }

        if (drafts.isEmpty()) return null
        return Result.Success(drafts, errors)
    }

    /** Чтение строкового поля по списку возможных имён. */
    private fun string(obj: JsonObject, vararg keys: String): String? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonNull) return@forEach
            if (value is JsonPrimitive && value.isString) return value.content
            if (value is JsonPrimitive) return value.content
            if (value is JsonArray) {
                val first = value.firstOrNull()
                if (first is JsonPrimitive) return first.content
            }
        }
        return null
    }

    /** Тип произведения: код из схемы или русское название. */
    private fun parseType(value: String?): MediaType {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return MediaType.OTHER
        MediaType.entries.firstOrNull { it.code.equals(raw, ignoreCase = true) }?.let { return it }
        return when (raw.lowercase()) {
            "фильм", "кино", "movie" -> MediaType.MOVIE
            "сериал", "сериалы", "series", "tv show", "tv series" -> MediaType.SERIES
            "аниме", "anime" -> MediaType.ANIME
            "мультфильм", "мульт", "cartoon", "animated movie" -> MediaType.CARTOON
            "мультсериал", "animated series" -> MediaType.ANIMATED_SERIES
            else -> MediaType.OTHER
        }
    }

    /** Год выпуска — число в разумных пределах. */
    private fun parseYear(obj: JsonObject): Int? {
        val primitive = obj["year"] ?: obj["release_year"] ?: return null
        val year = (primitive as? JsonPrimitive)?.intOrNull ?: return null
        return if (year in 1888..2100) year else null
    }

    /** Жанры — массив строк или одна строка через запятую. */
    private fun parseGenres(obj: JsonObject): List<String> {
        val value = obj["genres"] ?: obj["genre"] ?: return emptyList()
        val raw = when (value) {
            is JsonArray -> value.filterIsInstance<JsonPrimitive>().map { it.content }
            is JsonPrimitive -> listOf(value.content)
            else -> emptyList()
        }
        return raw
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    /** Личная оценка — целое число от 1 до 10. */
    private fun parseRating(obj: JsonObject): Int? {
        val value = obj["rating"] ?: obj["score"] ?: return null
        val number = (value as? JsonPrimitive)?.intOrNull
            ?: (value as? JsonPrimitive)?.content?.trim()?.toDoubleOrNull()?.toInt()
            ?: return null
        return if (number in 1..10) number else null
    }

    /**
     * Является ли текст нашим же промтом.
     *
     * Ответом ChatGPT промт быть не может: системная клавиатура умеет
     * вставлять буфер в пустое поле, и без проверки промт попал бы в поле ответа.
     */
    fun isOwnPrompt(text: String, prompt: String?): Boolean {
        val copied = prompt?.trim().orEmpty()
        if (copied.isNotEmpty() && text.trim() == copied) return true
        return text.contains(MARKER)
    }
}
