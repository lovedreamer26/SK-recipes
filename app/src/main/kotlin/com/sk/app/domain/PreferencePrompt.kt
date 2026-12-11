package com.sk.app.domain

import com.sk.app.data.db.entity.WatchHistoryEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class TierAssignmentProgress(
    val pending: List<Long> = emptyList(),
    val previous: List<Long> = emptyList(),
    val category: MediaCategory? = null
) {
    companion object {
        fun decode(value: String) = runCatching { Json.decodeFromString<TierAssignmentProgress>(value) }
            .getOrDefault(TierAssignmentProgress())

        fun remap(value: String, ids: Map<Long, Long>): String {
            val state = decode(value)
            return Json.encodeToString(serializer(), state.copy(
                pending = state.pending.mapNotNull(ids::get), previous = state.previous.mapNotNull(ids::get)))
        }
    }
}

internal enum class PreferenceMode(val label: String, val direction: String) {
    PROFILE("На основе моих предпочтений", "Учитывай весь профиль."),
    MASTERPIECE("Хочу новый шедевр", "Основной ориентир — произведения в S."),
    TASTE("Что-то в моём вкусе", "Найди общие черты произведений в S, A и B."),
    HIDDEN("Скрытые жемчужины", "Предпочти менее известные подходящие произведения."),
    SURPRISE("Удиви меня", "Предложи необычные варианты с учётом моих вкусов."),
    SIMILAR("Похожее на выбранное", "Сопоставляй рекомендации с выбранными произведениями."),
    AVOID("Чего мне стоит избегать", "Опиши, каких черт стоит избегать, и предложи подходящие альтернативы.")
}

@Serializable
internal data class PreferenceExportOptions(
    val mode: PreferenceMode = PreferenceMode.PROFILE,
    val category: MediaCategory? = null,
    val full: Boolean = false,
    val ratings: Boolean = false,
    val comments: Boolean = false,
    val impressions: Boolean = false,
    val rewatch: Boolean = false,
    val includeWatched: Boolean = true,
    val similar: String = "",
    val tiers: Set<PreferenceTier> = PreferenceTier.entries.toSet()
) {
    companion object {
        fun decode(value: String) = runCatching { Json.decodeFromString<PreferenceExportOptions>(value) }
            .getOrDefault(PreferenceExportOptions())
    }
}

internal object PreferencePrompt {
    data class Result(val text: String, val included: Int)

    fun genres(titles: List<MediaTitle>, tiers: Set<PreferenceTier>): List<Pair<String, Int>> =
        titles.asSequence().filter { it.preferenceTier in tiers }.flatMap { title ->
            title.genres.map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase).asSequence()
        }.groupBy(String::lowercase).values.map { it.first() to it.size }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    fun build(titles: List<MediaTitle>, events: List<WatchHistoryEntry>, options: PreferenceExportOptions): Result {
        val relevant = titles.filter { options.category == null || it.category == options.category }
        val grouped = relevant.filter { it.preferenceTier in options.tiers }.groupBy { it.preferenceTier }
        val selected = PreferenceTier.entries.associateWith { tier ->
            val rows = grouped[tier].orEmpty()
            if (options.full) rows else rows.sortedByDescending { it.rating ?: 0 }.take(if (tier in setOf(PreferenceTier.S, PreferenceTier.A)) 15 else 8)
        }
        val watch = if (options.includeWatched) relevant.filter { it.status == MediaStatus.WATCHED } else emptyList()
        val excluded = if (options.full) watch else watch.take(150)
        val included = (selected.values.flatten().asSequence() + excluded.asSequence()).map { it.id }.toSet().size
        val latest = events.groupBy { it.mediaId }.mapValues { (_, rows) -> rows.first() }
        val text = buildString {
            appendLine("Подбери произведения по моим предпочтениям. " + options.mode.direction)
            options.category?.let { appendLine("Тип: ${it.label}.") }
            if (options.mode == PreferenceMode.SIMILAR) appendLine("Ориентиры: ${options.similar.trim()}")
            appendLine("S, A и B — положительные сигналы, C — нейтральный, D, E и F — отрицательные.")
            appendLine("Учитывай противоречия и теги. Отсутствие тира не означает неприязнь. Не обобщай по одному произведению и не выдумывай причины.")
            appendLine("Исключи просмотренные, укажи причины каждого предложения в поле reason. Верни JSON: {\"items\":[{\"title\":\"…\",\"originalTitle\":\"…\",\"year\":2024,\"imdbId\":null,\"type\":\"movie\",\"reason\":\"…\"}]}. Не назначай тиры.")
            fun label(title: MediaTitle) = listOfNotNull(title.originalTitle ?: title.title,
                title.year?.let { "($it)" }, title.imdbId).joinToString(" ")
            appendLine("Распределение: " + PreferenceTier.entries.joinToString { "$it ${grouped[it].orEmpty().size}" })
            fun genreLine(label: String, tiers: Set<PreferenceTier>) {
                val rows = genres(relevant, tiers).take(12)
                if (rows.isNotEmpty()) appendLine("$label: " + rows.joinToString { "${it.first} (${it.second})" })
            }
            genreLine("Жанры S и A", setOf(PreferenceTier.S, PreferenceTier.A).intersect(options.tiers))
            genreLine("Жанры D, E и F", setOf(PreferenceTier.D, PreferenceTier.E, PreferenceTier.F).intersect(options.tiers))
            selected.forEach { (tier, rows) ->
                if (rows.isEmpty()) return@forEach
                appendLine("$tier:")
                rows.forEach { title ->
                    val event = latest[title.id]
                    append(label(title))
                    if (options.ratings) (event?.rating ?: title.rating)?.let { append(" · $it/10") }
                    if (options.comments) (event?.review?.ifBlank { title.comment } ?: title.comment)
                        .takeIf(String::isNotBlank)?.let { append(" · $it") }
                    if (options.impressions) event?.impressions?.takeIf(List<String>::isNotEmpty)
                        ?.let { append(" · ${it.joinToString()}") }
                    if (options.rewatch) event?.rewatchPreference?.let { append(" · пересмотр: $it") }
                    appendLine()
                }
            }
            if (excluded.isNotEmpty()) {
                appendLine("Просмотренные (${excluded.size} из ${watch.size}):")
                excluded.forEach { appendLine(label(it)) }
            }
        }
        return Result(text, included)
    }
}
