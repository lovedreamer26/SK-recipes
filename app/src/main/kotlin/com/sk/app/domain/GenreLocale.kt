package com.sk.app.domain

import java.util.Locale

object GenreLocale {
    private val translations = mapOf(
        "action" to "Боевик", "adventure" to "Приключения", "animation" to "Анимация",
        "biography" to "Биография", "comedy" to "Комедия", "crime" to "Криминал",
        "documentary" to "Документальный", "drama" to "Драма", "family" to "Семейный",
        "fantasy" to "Фэнтези", "history" to "Исторический", "horror" to "Ужасы",
        "mystery" to "Детектив", "romance" to "Мелодрама", "sci-fi" to "Фантастика",
        "thriller" to "Триллер", "war" to "Военный", "western" to "Вестерн",
        "sport" to "Спорт", "musical" to "Мюзикл"
    )

    fun russian(genre: String): String = translations[genre.trim().lowercase(Locale.ROOT)] ?: genre
}
