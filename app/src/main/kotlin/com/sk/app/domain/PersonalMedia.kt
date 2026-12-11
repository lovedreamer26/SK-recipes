package com.sk.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

enum class PreferenceTier { S, A, B, C, D, E, F;
    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
    }
}

enum class MediaCategory(val label: String) {
    FILM("Фильмы"), SERIES("Сериалы"), ANIME("Аниме"), ANIMATION("Анимация");
    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }

        fun from(type: MediaType) = when (type) {
            MediaType.SERIES -> SERIES
            MediaType.ANIME -> ANIME
            MediaType.CARTOON, MediaType.ANIMATED_SERIES -> ANIMATION
            else -> FILM
        }
    }
}

@Serializable
data class LibraryEntry(
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val imdbId: String? = null,
    val type: String? = null,
    val category: String? = null,
    val status: String? = null,
    val personalRating: Int? = null,
    val tier: String? = null,
    val watchedAt: Long? = null,
    val comment: String? = null,
    val watchedSeasons: Int? = null,
    val rewatchCount: Int? = null,
    val reason: String? = null,
    val recommendation: Boolean = false,
    val source: String? = null
) {
    val effectiveType: MediaType get() = when (type?.lowercase(Locale.ROOT)) {
        "tv", "series" -> MediaType.SERIES
        "film", "movie" -> MediaType.MOVIE
        null -> if (watchedSeasons != null || MediaCategory.parse(category) == MediaCategory.SERIES) {
            MediaType.SERIES
        } else MediaType.OTHER
        else -> MediaType.byCode(type)
    }

    val effectiveStatus: MediaStatus get() {
        val requested = status?.let(MediaStatus::byCode)
        return when {
            watchedSeasons != null && effectiveType != MediaType.MOVIE -> MediaStatus.WATCHING
            requested != null -> requested
            watchedAt != null -> MediaStatus.WATCHED
            else -> MediaStatus.PLANNED
        }
    }
}

data class LibraryDocument(val name: String?, val entries: List<LibraryEntry>, val rejected: Int)

object LibraryInput {
    private val idPattern = Regex("(?i)\\btt[0-9]{7,10}\\b")
    private val yearPattern = Regex("""(?:\s*\(((?:18|19|20)\d{2})\)|\s+((?:18|19|20)\d{2}))\s*$""")
    private val tierHeader = Regex("(?i)^([SABCDEF])\\s*:\\s*$")
    private val tierSuffix = Regex("(?i)\\s+[—–-]\\s*([SABCDEF])\\s*$")
    private val bullet = Regex("""^\s*(?:\d+[.)]\s+|[-*•]\s+)""")
    private val field = Regex("""\s+[—–|]\s+""")
    val keys = listOf("title", "originalTitle", "year", "imdbId", "type", "category",
        "status", "personalRating", "tier", "watchedAt", "comment", "watchedSeasons", "rewatchCount", "reason")

    fun parse(text: String): LibraryDocument {
        val clean = text.removePrefix("\uFEFF").trim()
        return if (clean.startsWith("{") || clean.startsWith("[") || clean.contains("```")) json(clean) else lines(clean)
    }

    private fun lines(text: String): LibraryDocument {
        var tier: String? = null
        var rejected = 0
        val entries = buildList {
            for (row in text.lineSequence().map(String::trim).filter(String::isNotEmpty)) {
                val header = tierHeader.matchEntire(row)
                if (header != null) {
                    tier = header.groupValues[1].uppercase(Locale.ROOT)
                    continue
                }
                val unnumbered = bullet.replaceFirst(row, "")
                val suffix = tierSuffix.find(unnumbered)
                val fields = field.split(if (suffix == null) unnumbered else unnumbered.substring(0, suffix.range.first))
                val label = fields.first()
                val id = idPattern.find(unnumbered)?.value?.lowercase(Locale.ROOT)
                val cleaned = label.replace(Regex("""https?://\S*imdb\.com/\S*""", RegexOption.IGNORE_CASE), "")
                    .replace(idPattern, "").trim().trim('—', '-')
                val yearMatch = yearPattern.find(cleaned)
                val title = (yearMatch?.let { cleaned.substring(0, it.range.first) } ?: cleaned)
                    .trim().trimEnd('(').trim()
                val extras = fields.drop(1)
                val type = extras.firstNotNullOfOrNull {
                    when (it.lowercase(Locale.ROOT)) {
                        "фильм", "movie" -> "movie"
                        "сериал", "series" -> "series"
                        "аниме", "anime" -> "anime"
                        "мультфильм", "cartoon" -> "cartoon"
                        "мультсериал", "animated_series" -> "animated_series"
                        else -> null
                    }
                }
                val rating = extras.firstNotNullOfOrNull { score(it.substringBefore("/")) }
                val comment = extras.filter { part ->
                    !part.equals(type, true) && part.lowercase(Locale.ROOT) !in setOf("фильм","сериал","аниме","мультфильм","мультсериал") &&
                        score(part.substringBefore("/")) == null && !idPattern.containsMatchIn(part)
                }.joinToString(" — ").ifBlank { null }
                if (title.isBlank() && id == null) rejected++ else add(LibraryEntry(title.ifBlank { id.orEmpty() },
                    year = yearMatch?.groupValues?.drop(1)?.firstOrNull(String::isNotBlank)?.toIntOrNull(),
                    imdbId = id, type = type, tier = suffix?.groupValues?.get(1)?.uppercase(Locale.ROOT) ?: tier,
                    personalRating = rating, comment = comment, source = row))
            }
        }
        return LibraryDocument(null, entries, rejected)
    }

    private fun json(text: String): LibraryDocument {
        val data = Regex("(?s)```(?:json)?\\s*([\\[{].*?)```", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1) ?: text
        val root = Json.parseToJsonElement(data)
        val rows = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["items"] ?: root["titles"] ?: root["media"]) as? JsonArray
            else -> null
        } ?: error("В JSON нет массива произведений")
        val entries = rows.mapNotNull { item ->
            when (item) {
                is JsonObject -> entry(keys.associateWith { key ->
                    val alias = when (key) {
                        "personalRating" -> "rating"
                        "watchedAt" -> "finishedAt"
                        "watchedSeasons" -> "currentSeason"
                        else -> key
                    }
                    ((item[key] ?: item[alias]) as? JsonPrimitive)?.contentOrNull
                })?.copy(source = item.toString())
                is JsonPrimitive -> item.takeIf { it.isString }?.contentOrNull?.let { lines(it).entries.singleOrNull() }
                else -> null
            }
        }
        return LibraryDocument(((root as? JsonObject)?.get("importName") as? JsonPrimitive)?.contentOrNull,
            entries, rows.size - entries.size)
    }

    fun csv(text: String, columns: Map<String, Int>, header: Boolean): LibraryDocument {
        val rows = csvRows(text).drop(if (header) 1 else 0)
        val entries = rows.mapNotNull { row -> entry(columns.mapValues { row.getOrNull(it.value) })
            ?.copy(source = row.joinToString(" | ")) }
        return LibraryDocument(null, entries, rows.size - entries.size)
    }

    fun csvRows(text: String): List<List<String>> {
        val clean = text.removePrefix("\uFEFF")
        val first = clean.lineSequence().firstOrNull().orEmpty()
        val delimiter = listOf(',', ';', '\t').maxBy { sep ->
            var quoted = false
            first.count { if (it == '"') quoted = !quoted; !quoted && it == sep }
        }
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun finishRow() {
            row.add(field.toString())
            field.clear()
            if (row.any(String::isNotBlank)) rows.add(row)
            row = mutableListOf()
        }
        while (i < clean.length) {
            val c = clean[i++]
            when {
                c == '"' && quoted && clean.getOrNull(i) == '"' -> { field.append(c); i++ }
                c == '"' && (quoted || field.isEmpty()) -> quoted = !quoted
                quoted -> field.append(c)
                c == delimiter -> { row.add(field.toString()); field.clear() }
                c == '\n' -> finishRow()
                c != '\r' -> field.append(c)
            }
        }
        require(!quoted) { "В CSV есть незакрытая кавычка" }
        finishRow()
        return rows
    }

    private fun entry(fields: Map<String, String?>): LibraryEntry? {
        fun value(key: String) = fields[key]?.trim()?.takeIf(String::isNotEmpty)
        val id = value("imdbId")?.let { idPattern.find(it)?.value?.lowercase(Locale.ROOT) }
        val title = value("title") ?: value("originalTitle") ?: id ?: return null
        val date = value("watchedAt")?.let { raw ->
            raw.toLongOrNull()?.takeIf { it > 0 } ?: runCatching {
                LocalDate.parse(raw).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrNull()
        }
        return LibraryEntry(title, value("originalTitle"), value("year")?.toIntOrNull()?.takeIf { it in 1800..2100 },
            id, value("type"), MediaCategory.parse(value("category"))?.name, value("status"), score(value("personalRating")),
            PreferenceTier.parse(value("tier"))?.name, date, value("comment"),
            value("watchedSeasons")?.toIntOrNull()?.takeIf { it > 0 },
            value("rewatchCount")?.toIntOrNull()?.takeIf { it >= 0 }, reason = value("reason"))
    }

    private fun score(value: String?) = value?.trim()?.toIntOrNull()?.takeIf { it in 1..10 }
}
