package com.sk.app.domain

/**
 * Экспорт личной коллекции.
 *
 * Пользователь выбирает, какие сведения копировать, и в каком виде:
 * обычным читаемым списком или готовым промтом для ChatGPT.
 */
object MediaExport {

    /** Что включать в экспорт. */
    data class Options(
        val includeWatched: Boolean = true,
        val includePlanned: Boolean = true,
        val includeWatching: Boolean = true,
        val includeRatings: Boolean = true,
        val includeComments: Boolean = true,
        val includeGenres: Boolean = false,
        val includeYears: Boolean = false
    )

    /**
     * Читаемый список коллекции — как в примере из технического задания.
     */
    fun renderList(titles: List<MediaTitle>, options: Options): String = buildString {
        val watched = titles.filter { it.status == MediaStatus.WATCHED }
        val planned = titles.filter { it.status == MediaStatus.PLANNED }
        val watching = titles.filter { it.status == MediaStatus.WATCHING }

        if (options.includeWatched && watched.isNotEmpty()) {
            appendLine("**Посмотрел:**")
            appendLine()
            watched.forEach { appendLine(entry(it, options)) }
        }
        if (options.includePlanned && planned.isNotEmpty()) {
            if (isNotEmpty()) appendLine()
            appendLine("**Хочу посмотреть:**")
            appendLine()
            planned.forEach { appendLine(entry(it, options)) }
        }
        if (options.includeWatching && watching.isNotEmpty()) {
            if (isNotEmpty()) appendLine()
            appendLine("**В процессе:**")
            appendLine()
            watching.forEach { appendLine(entry(it, options)) }
        }
    }.trimEnd()

    /** Одна запись списка. */
    private fun entry(title: MediaTitle, options: Options): String = buildString {
        append(title.title)
        if (options.includeYears && title.year != null) {
            append(" (${title.year})")
        }
        if (options.includeGenres && title.genres.isNotEmpty()) {
            append(" — ${title.genres.joinToString(", ")}")
        }
        if (options.includeRatings && title.rating != null) {
            append(" — ${title.rating}/10")
        }
        val progress = title.progressLabel
        if (progress.isNotEmpty()) {
            append(" — $progress")
        }
        append(".")
        if (options.includeComments && title.comment.isNotBlank()) {
            appendLine()
            append("Комментарий: ${title.comment.trim()}")
        }
    }

    /**
     * Готовый промт для ChatGPT: список коллекции как основа для подбора.
     */
    fun buildPrompt(titles: List<MediaTitle>, options: Options): String = buildString {
        appendLine("Ты — подборщик произведений для личной коллекции «Что посмотреть?».")
        appendLine()
        appendLine("Ниже — моя коллекция. Учитывай её, когда предлагаешь, что посмотреть.")
        appendLine("Не предлагай то, что уже есть в списке. Пиши по-русски, кратко и по делу.")
        appendLine()
        val body = renderList(titles, options)
        if (body.isBlank()) {
            appendLine("Коллекция пока пуста — предложи несколько произведений на свой вкус.")
        } else {
            append(body)
        }
        appendLine()
        appendLine("Что мне посмотреть? Назови 5–10 произведений с коротким объяснением, почему именно они.")
    }
}
