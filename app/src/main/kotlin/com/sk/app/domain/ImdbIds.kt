package com.sk.app.domain

/**
 * Работа с идентификаторами IMDb.
 *
 * IMDb ID выглядит как `tt` и семь-десять цифр: `tt0111161`. Именно он
 * служит основным внешним идентификатором произведения: по нему карточка
 * узнаётся однозначно, в отличие от совпадения названий.
 */
object ImdbIds {

    /** Шаблон IMDb ID в любом тексте. */
    private val PATTERN = Regex("tt\\d{6,10}", RegexOption.IGNORE_CASE)

    /** Схема ссылки IMDb: `https://www.imdb.com/title/tt0111161/`. */
    private val LINK = Regex("imdb\\.com/title/(tt\\d{6,10})", RegexOption.IGNORE_CASE)

    /**
     * Извлекает IMDb ID из текста или ссылки.
     *
     * Поддерживаются: голый идентификатор `tt0111161`, ссылка на IMDb и любой
     * текст, в который ссылка вставлена.
     */
    fun extract(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        LINK.find(raw)?.let { return it.groupValues[1].lowercase() }
        PATTERN.find(raw)?.let { return it.value.lowercase() }
        return null
    }

    /** Похоже ли значение на IMDb ID. */
    fun isValid(value: String?): Boolean {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return false
        return PATTERN.matches(raw)
    }

    /** Ссылка на страницу IMDb. */
    fun link(imdbId: String): String = "https://www.imdb.com/title/${imdbId.trim()}/"
}
