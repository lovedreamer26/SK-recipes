package com.sk.app.domain

import java.net.URI
import java.util.Locale

data class MoviePlatform(val name: String, val domain: String, val description: String) {
    val url get() = "https://$domain/"
    fun matches(host: String) = host == domain || host.endsWith(".$domain")
}

object MoviePlatforms {
    val all = listOf(
        MoviePlatform("IMDb", "imdb.com", "Рейтинги, фильмы и сериалы"),
        MoviePlatform("Rotten Tomatoes", "rottentomatoes.com", "Оценки критиков и зрителей"),
        MoviePlatform("Metacritic", "metacritic.com", "Профессиональные рецензии"),
        MoviePlatform("Letterboxd", "letterboxd.com", "Отзывы и подборки"),
        MoviePlatform("TMDB", "themoviedb.org", "Каталог фильмов и сериалов"),
        MoviePlatform("Trakt", "trakt.tv", "Популярные фильмы и сериалы"),
        MoviePlatform("JustWatch", "justwatch.com", "Где посмотреть произведение"),
        MoviePlatform("FilmAffinity", "filmaffinity.com", "Рейтинги и рекомендации"),
        MoviePlatform("TasteDive", "tastedive.com", "Поиск похожих произведений"),
        MoviePlatform("AllMovie", "allmovie.com", "Тематический каталог кино"),
        MoviePlatform("TV Time", "tvtime.com", "Сериалы и шоу"),
        MoviePlatform("MovieLens", "movielens.org", "Рекомендации фильмов")
    )
    private val urlPattern = Regex("""https?://[^\s<>]+""", RegexOption.IGNORE_CASE)

    fun url(text: String): String? = urlPattern.find(text)?.value?.trimEnd('.', ',', ')', ']', '"')
        ?.takeIf { approvedUrl(it) }

    fun approvedUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return uri.scheme in listOf("https", "http") && uri.userInfo == null && all.any { it.matches(host) }
    }

    fun imdbId(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!all.first().matches(uri.host?.lowercase(Locale.ROOT).orEmpty())) return null
        return Regex("""^/title/(tt\d{7,10})(?:/|$)""").find(uri.path)?.groupValues?.get(1)
    }

    fun sharedTitle(text: String): String = urlPattern.replace(text, "").trim(' ', '\n', '\r', '-', '–')
}
