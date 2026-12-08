package com.sk.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Кандидат совпадения в компактном виде — для хранения в базе. */
@Serializable
data class MediaMatchCandidateJson(
    val tmdbId: Int,
    val tmdbType: String,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val posterPath: String? = null
)

/**
 * Хранение кандидатов неоднозначного совпадения.
 *
 * Список хранится в карточке одной строкой: это техническая подсказка,
 * а не пользовательские данные, поэтому отдельной таблицы не нужно.
 */
object MediaMatchCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    /** Разбор списка кандидатов. */
    private val listSerializer = ListSerializer(MediaMatchCandidateJson.serializer())

    /** Кодирование кандидатов. */
    fun encode(candidates: List<MediaMatchCandidate>): String? {
        if (candidates.isEmpty()) return null
        return json.encodeToString(
            listSerializer,
            candidates.map {
                MediaMatchCandidateJson(
                    tmdbId = it.tmdbId,
                    tmdbType = it.tmdbType.code,
                    title = it.title,
                    originalTitle = it.originalTitle,
                    year = it.year,
                    posterPath = it.posterPath
                )
            }
        )
    }

    /** Разбор кандидатов: повреждённая строка не ломает карточку. */
    fun decode(raw: String?): List<MediaMatchCandidate> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(listSerializer, raw).map {
                MediaMatchCandidate(
                    tmdbId = it.tmdbId,
                    tmdbType = TmdbType.byCode(it.tmdbType),
                    title = it.title,
                    originalTitle = it.originalTitle,
                    year = it.year,
                    posterPath = it.posterPath
                )
            }
        }.getOrDefault(emptyList())
    }
}
