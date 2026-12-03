package com.sk.app.ui.create

import com.sk.app.domain.RecipeDraft
import kotlinx.serialization.json.Json

private val draftJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/** Подготовка черновика к передаче между экранами. */
fun encodeDraft(draft: RecipeDraft): String =
    draftJson.encodeToString(RecipeDraft.serializer(), draft)

/** Обратное преобразование черновика, полученного в аргументе маршрута. */
fun decodeDraft(encoded: String): RecipeDraft? {
    if (encoded.isBlank()) return null
    return runCatching { draftJson.decodeFromString<RecipeDraft>(encoded) }.getOrNull()
}
