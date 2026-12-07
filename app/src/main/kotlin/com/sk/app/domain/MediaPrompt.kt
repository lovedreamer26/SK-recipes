package com.sk.app.domain

/**
 * Промт подбора произведений для ChatGPT.
 *
 * Работа идёт в два этапа, как и в разделе кухни:
 * сначала ChatGPT показывает рекомендации обычным читаемым текстом,
 * затем — по команде пользователя — выдаёт технический JSON для импорта.
 */
object MediaPrompt {

    /** Служебный заголовок нашего промта: в ответе ChatGPT его не бывает. */
    const val MARKER = "ПОДБОР ТАЙЛОВ ДЛЯ SK"

    /** Версия схемы ответа. */
    const val SCHEMA_VERSION = 1

    /** Параметры подбора. Все поля необязательны. */
    data class Request(
        val types: List<MediaType> = emptyList(),
        val genres: List<String> = emptyList(),
        val excludedGenres: List<String> = emptyList(),
        val count: Int = 10,
        val period: String = "",
        val wishes: String = "",
        val useHistory: Boolean = true,
        val usePlanned: Boolean = false,
        val useWatching: Boolean = false
    )

    /** Данные коллекции, которые видны модели. */
    data class Context(
        /** Названия тайтлов, которые уже есть в коллекции: их не предлагать. */
        val existingTitles: List<String> = emptyList(),
        /** Просмотренные: название, год, тип, жанры, оценка, комментарий. */
        val watched: List<String> = emptyList(),
        /** Запланированные. */
        val planned: List<String> = emptyList(),
        /** Текущие просмотры. */
        val watching: List<String> = emptyList()
    )

    /** Инструкция первого этапа: читаемый список рекомендаций. */
    private const val INSTRUCTIONS = """Ты — подборщик произведений для личной коллекции «Что посмотреть?».

Подбери произведения, которые пользователю понравятся, и оформи их обычным читаемым текстом — так, как это сделал бы хороший собеседник.

ПРИНЦИПЫ
1. По каждому произведению укажи: название, год выпуска, тип, жанры, краткое описание БЕЗ спойлеров и одну фразу о том, почему это стоит посмотреть именно этому человеку.
2. Пиши на русском языке, официальное название сохраняй в скобках, если оно отличается.
3. Не выдумывай произведения: если не знаешь точно — не упоминай.
4. Не повторяй то, что уже есть в коллекции пользователя.
5. Рекомендаций должно быть столько, сколько просил пользователь.

ОТВЕТ
Сначала выдай рекомендации обычным текстом, без технической разметки.
Технический JSON в этом ответе не нужен — он понадобится на втором шаге."""

    /** Инструкция второго этапа: технический JSON выбранных произведений. */
    private const val IMPORT_INSTRUCTIONS = """Пользователь выбрал произведения из твоих рекомендаций и просит технический ответ для импорта в приложение.

Верни один корректный JSON-объект в отдельном блоке кода json, строго по схеме ниже.
Включи только те произведения, которые выбрал пользователь.

Не экранируй квадратные или фигурные скобки.
Не добавляй обратные слеши перед структурными кавычками.
Не превращай весь JSON-объект в строку.
Не используй комментарии внутри JSON.
Не используй висячие запятые.
Числовые значения передавай числами.
Перед выводом проверь корректность структуры JSON."""

    /** Схема ответа — она же попадает во второй промт. */
    fun schemaJson(): String = buildString {
        appendLine("""{""")
        appendLine("""  "schema_version": $SCHEMA_VERSION,""")
        appendLine("""  "titles": [""")
        appendLine("""    {""")
        appendLine("""      "title": "Интерстеллар",""")
        appendLine("""      "original_title": "Interstellar",""")
        appendLine("""      "type": "movie",""")
        appendLine("""      "year": 2014,""")
        appendLine("""      "genres": ["фантастика", "драма"],""")
        appendLine("""      "description": "Астронавты отправляются сквозь червоточину времени.",""")
        appendLine("""      "reason": "Похоже на то, что вам понравилось в «Гравитации»."""")
        appendLine("""    }""")
        appendLine("""  ]""")
        appendLine("""}""")
    }

    /**
     * Промт первого этапа.
     *
     * @param request пожелания пользователя — все необязательны.
     * @param context данные коллекции: история просмотров, планы и текущие просмотры.
     */
    fun buildPrompt(request: Request, context: Context): String = buildString {
        appendLine(INSTRUCTIONS)
        appendLine()
        appendLine(MARKER)
        appendLine("- Нужно рекомендаций: ${request.count.coerceIn(1, 50)}")
        if (request.types.isNotEmpty()) {
            appendLine("- Тип произведений: ${request.types.joinToString(", ") { it.title.lowercase() }}")
        }
        if (request.genres.isNotEmpty()) {
            appendLine("- Желаемые жанры: ${request.genres.joinToString(", ")}")
        }
        if (request.excludedGenres.isNotEmpty()) {
            appendLine("- Нежелательные жанры: ${request.excludedGenres.joinToString(", ")}")
        }
        if (request.period.isNotBlank()) {
            appendLine("- Предпочтительный период выпуска: ${request.period.trim()}")
        }
        if (request.wishes.isNotBlank()) {
            appendLine("- Дополнительные пожелания: ${request.wishes.trim()}")
        }

        appendLine()
        appendLine("ЧТО УЧИТЫВАТЬ")
        if (request.useHistory) {
            appendLine("- Историю просмотров с оценками и комментариями — по ней определяй вкус пользователя.")
        }
        if (request.usePlanned) {
            appendLine("- Запланированные произведения — не предлагай то, что уже запланировано.")
        }
        if (request.useWatching) {
            appendLine("- Текущие просмотры — не предлагай продолжения того, что уже смотрится.")
        }
        if (!request.useHistory && !request.usePlanned && !request.useWatching) {
            appendLine("- Ничего: об истории пользователя не известно, подбирай по пожеланиям.")
        }

        if (context.watched.isNotEmpty() && request.useHistory) {
            appendLine()
            appendLine("ИСТОРИЯ ПРОСМОТРОВ (с оценками и комментариями)")
            context.watched.forEach { appendLine("- $it") }
        }
        if (context.planned.isNotEmpty() && request.usePlanned) {
            appendLine()
            appendLine("ЗАПЛАНИРОВАНО")
            context.planned.forEach { appendLine("- $it") }
        }
        if (context.watching.isNotEmpty() && request.useWatching) {
            appendLine()
            appendLine("СЕЙЧАС СМОТРИТ")
            context.watching.forEach { appendLine("- $it") }
        }
        if (context.existingTitles.isNotEmpty()) {
            appendLine()
            appendLine("УЖЕ ЕСТЬ В КОЛЛЕКЦИИ — НЕ ПРЕДЛАГАЙ ЭТИ")
            context.existingTitles.forEach { appendLine("- $it") }
        }
    }

    /**
     * Промт второго этапа: технический JSON для импорта.
     *
     * @param chosen названия произведений, которые пользователь выбрал.
     */
    fun buildImportPrompt(chosen: List<String>): String = buildString {
        appendLine(IMPORT_INSTRUCTIONS)
        appendLine()
        appendLine(MARKER)
        if (chosen.isNotEmpty()) {
            appendLine("- Выбранные произведения:")
            chosen.forEach { appendLine("  - $it") }
        }
        appendLine()
        appendLine("СХЕМА JSON")
        append(schemaJson())
    }

    /** Типы произведений для выбора в настройках подбора. */
    val TYPES: List<MediaType> = MediaType.entries.toList()
}
