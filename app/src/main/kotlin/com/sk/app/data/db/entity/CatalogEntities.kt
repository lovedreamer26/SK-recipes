package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Каталог рецептов — единственный способ организации библиотеки.
 *
 * Идентификатор строковый и стабильный: «favorites» и «my-dishes» зарезервированы
 * под системные каталоги, остальные получают постоянный идентификатор при создании,
 * чтобы переживать переименование и повторный импорт.
 */
@Entity(
    tableName = "catalogs",
    indices = [Index("sortOrder"), Index("sourceCatalogId"), Index("type")]
)
data class CatalogEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val coverPath: String? = null,
    /** system | user | imported */
    val type: String = "user",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0,
    /** Идентификатор встроенного сборника-источника, если каталог импортирован из него. */
    val sourceCatalogId: String? = null,
    /** Версия встроенного сборника, из которого получен каталог. */
    val sourceVersion: Int = 0
)

/**
 * Связь «многие ко многим» между каталогами и рецептами.
 *
 * Один рецепт может входить в несколько каталогов — копирования не происходит.
 * Удаление каталога или рецепта убирает связь автоматически.
 */
@Entity(
    tableName = "recipe_catalogs",
    primaryKeys = ["catalogId", "recipeId"],
    foreignKeys = [
        ForeignKey(
            entity = CatalogEntity::class,
            parentColumns = ["id"],
            childColumns = ["catalogId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("catalogId"), Index("recipeId")]
)
data class RecipeCatalogEntity(
    val catalogId: String,
    val recipeId: Long,
    val addedAt: Long = 0,
    val sortOrder: Int = 0
)

/**
 * Постоянный внешний идентификатор рецепта.
 *
 * Хранится отдельной таблицей, а не колонкой в `recipes`: так схема рецептов
 * не меняется и миграция остаётся чистой (только CREATE TABLE).
 * Идентичность рецепта при повторном импорте определяется этой парой,
 * а не названием.
 */
@Entity(
    tableName = "recipe_external_ids",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("recipeId"), Index(value = ["externalId"], unique = true)]
)
data class RecipeExternalIdEntity(
    @PrimaryKey val recipeId: Long,
    val externalId: String,
    /** Идентификатор каталога-источника, из которого рецепт получен. */
    val sourceCatalogId: String? = null
)
