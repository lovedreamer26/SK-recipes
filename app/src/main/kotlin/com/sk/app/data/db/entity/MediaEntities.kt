package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Произведение в коллекции «Что посмотреть?».
 *
 * Статус хранится кодом (`watched | planned | watching`) — так же, как
 * в схеме импорта и в резервной копии.
 */
@Entity(
    tableName = "media_titles",
    indices = [
        Index("title"),
        Index("status"),
        Index("year"),
        Index("addedAt")
    ]
)
data class MediaTitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Название — единственное обязательное поле. */
    val title: String,
    /** Оригинальное название, если отличается. */
    val originalTitle: String? = null,
    /** movie | series | anime | cartoon | animated_series | other */
    val type: String = "other",
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String = "",
    /** Почему произведение рекомендовано — из ответа ChatGPT. */
    val reason: String = "",
    /** watched | planned | watching */
    val status: String = "planned",
    /** Личная оценка от 1 до 10. */
    val rating: Int? = null,
    val comment: String = "",
    val currentSeason: Int? = null,
    val currentEpisode: Int? = null,
    val totalEpisodes: Int? = null,
    val posterPath: String? = null,
    val isFavorite: Boolean = false,
    val addedAt: Long = 0,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val updatedAt: Long = 0
)
