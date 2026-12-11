package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Пользовательская подборка произведений.
 *
 * Подборка — это личный набор: свой обложка, своё описание, свой порядок
 * карточек и свой прогресс просмотра.
 */
@Entity(
    tableName = "media_lists",
    indices = [Index("sortOrder")]
)
data class MediaListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    /** Обложка подборки: путь к файлу или адрес TMDB. */
    val coverPath: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0,
    val isFavorite: Boolean = false
)

/** Произведение в подборке. */
@Entity(
    tableName = "media_list_items",
    primaryKeys = ["listId", "titleId"],
    foreignKeys = [
        ForeignKey(
            entity = MediaListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaTitleEntity::class,
            parentColumns = ["id"],
            childColumns = ["titleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("titleId")]
)
data class MediaListItemEntity(
    val listId: String,
    val titleId: Long,
    /** Порядок в подборке — задаётся вручную. */
    val sortOrder: Int = 0,
    val addedAt: Long = 0
)

/**
 * Отметка о просмотренном эпизоде.
 *
 * Хранится отдельно от карточки: сезонов у сериала много, а отметки нужны
 * по каждому эпизоду каждого сезона.
 */
@Entity(
    tableName = "media_episodes",
    primaryKeys = ["titleId", "seasonNumber", "episodeNumber"],
    indices = [Index("titleId")],
    foreignKeys = [
        ForeignKey(
            entity = MediaTitleEntity::class,
            parentColumns = ["id"],
            childColumns = ["titleId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class MediaEpisodeEntity(
    val titleId: Long,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val watchedAt: Long = 0
)

/**
 * Кинофраншиза — коллекция TMDB.
 *
 * Сохраняется отдельно, чтобы по франшизе можно было собрать все её части,
 * даже если часть из них ещё не добавлена в коллекцию.
 */
@Entity(
    tableName = "media_franchises",
    indices = [Index("sortOrder")]
)
data class MediaFranchiseEntity(
    /** Идентификатор коллекции TMDB. */
    @PrimaryKey val id: Int,
    val name: String,
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val addedAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0
)

/** Произведение, входящее в кинофраншизу. */
@Entity(
    tableName = "media_franchise_items",
    primaryKeys = ["franchiseId", "titleId"],
    foreignKeys = [
        ForeignKey(
            entity = MediaFranchiseEntity::class,
            parentColumns = ["id"],
            childColumns = ["franchiseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaTitleEntity::class,
            parentColumns = ["id"],
            childColumns = ["titleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("titleId")]
)
data class MediaFranchiseItemEntity(
    val franchiseId: Int,
    val titleId: Long,
    val sortOrder: Int = 0
)

/**
 * Кэш ответов TMDB.
 *
 * Нужен, чтобы витрины, поиск и карточки открывались без сети: последний
 * ответ хранится локально вместе со временем получения.
 */
@Entity(tableName = "tmdb_cache")
data class TmdbCacheEntity(
    /** Ключ запроса: путь и параметры. */
    @PrimaryKey val cacheKey: String,
    /** Раздел запроса: search | trending | discover | detail | similar | collection. */
    val kind: String,
    val payload: String,
    val fetchedAt: Long = 0
)

/**
 * Кэш ответов OMDb.
 *
 * Нужен, чтобы карточки и результаты поиска открывались без сети и чтобы
 * не расходовать суточный лимит в 1000 запросов: последний ответ хранится
 * локально вместе со временем получения.
 */
@Entity(tableName = "omdb_cache")
data class OmdbCacheEntity(
    /** Ключ запроса: раздел и параметры. */
    @PrimaryKey val cacheKey: String,
    /** Раздел запроса: search | detail | title. */
    val kind: String,
    val payload: String,
    val fetchedAt: Long = 0
)
