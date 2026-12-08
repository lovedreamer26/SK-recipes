package com.sk.app.data.import

/**
 * Мета-теги страницы.
 *
 * Мета-теги нужны как запасной источник данных: если подсказки из отрисованной
 * страницы получить не удалось, название, описание, фотография и цена всё
 * равно берутся из разметки.
 */
object HtmlMetas {

    private val META_TAG = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)

    /** Все мета-теги страницы: имя или свойство — значение. */
    fun extract(html: String): Map<String, String> {
        if (html.isBlank()) return emptyMap()
        val map = linkedMapOf<String, String>()
        for (tag in META_TAG.findAll(html).map { it.value }) {
            val key = attr(tag, "property") ?: attr(tag, "name") ?: attr(tag, "itemprop") ?: continue
            val value = attr(tag, "content") ?: continue
            map.putIfAbsent(key.lowercase(), value)
        }
        return map
    }

    private fun attr(tag: String, name: String): String? {
        val pattern = Regex("""\b$name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        return pattern.find(tag)?.groupValues?.get(1)
    }
}
