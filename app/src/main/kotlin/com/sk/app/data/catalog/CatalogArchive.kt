package com.sk.app.data.catalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal

/**
 * Формат обмена каталогом рецептов.
 *
 * Один и тот же формат используется для выгрузки каталога в файл и для встроенной
 * библиотеки готовых сборников — импорт и встроенные каталоги идут одним кодом.
 */
object CatalogArchiveFormat {
    const val FORMAT = "sk-catalog"
    const val VERSION = 1
    const val MANIFEST_NAME = "manifest.json"
    const val CATALOG_NAME = "catalog.json"
    const val PHOTOS_DIR = "photos/"

    /** Ограничения безопасности импорта. */
    const val MAX_ARCHIVE_BYTES = 200L * 1024 * 1024
    const val MAX_ENTRIES = 2000
    const val MAX_PHOTO_BYTES = 8L * 1024 * 1024
    const val MAX_PHOTOS = 500
    const val MAX_RECIPES = 500

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
}

@Serializable
data class ArchiveManifest(
    val format: String = CatalogArchiveFormat.FORMAT,
    val version: Int = CatalogArchiveFormat.VERSION,
    val name: String = "",
    val description: String = "",
    val recipeCount: Int = 0,
    val appVersion: String = ""
)

@Serializable
data class ArchiveCatalog(
    val id: String,
    val name: String,
    val description: String = "",
    /** Путь к обложке внутри архива. */
    val cover: String? = null,
    val type: String = "imported",
    val sourceCatalogId: String? = null,
    val sourceVersion: Int = 0,
    val createdAt: Long = 0
)

@Serializable
data class ArchiveRecipe(
    /** Постоянный идентификатор рецепта — по нему выполняется повторный импорт. */
    val id: String,
    val name: String,
    val description: String = "",
    val category: String? = null,
    /** Путь к фотографии внутри архива. */
    val photo: String? = null,
    val servings: Int = 2,
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val difficulty: String = "easy",
    val tags: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
    val notes: String = "",
    val ingredients: List<ArchiveIngredient> = emptyList(),
    val steps: List<ArchiveStep> = emptyList()
)

@Serializable
data class ArchiveIngredient(
    val name: String,
    /** Количество строкой: так decimal не теряет точность при переносе. */
    val quantity: String = "0",
    val unit: String = "g",
    val note: String = "",
    val optional: Boolean = false,
    val toTaste: Boolean = false
)

@Serializable
data class ArchiveStep(
    val title: String = "",
    val description: String = "",
    val seconds: Int? = null,
    /** Индексы ингредиентов рецепта, используемых на этом шаге. */
    val ingredients: List<Int> = emptyList(),
    val timers: List<ArchiveTimer> = emptyList()
)

@Serializable
data class ArchiveTimer(
    val name: String,
    val seconds: Int
)

/** Содержимое архива каталога после чтения и проверок. */
data class CatalogArchiveContent(
    val manifest: ArchiveManifest,
    val catalog: ArchiveCatalog,
    val recipes: List<ArchiveRecipe>,
    /** Изображения: путь внутри архива → байты. */
    val photos: Map<String, ByteArray>
) {
    fun recipeNames(): List<String> = recipes.map { it.name }

    fun photoOf(recipe: ArchiveRecipe): ByteArray? =
        recipe.photo?.let { photos[it] }
}

/** Ошибка разбора архива — с понятным текстом для пользователя. */
class CatalogArchiveException(message: String) : Exception(message)

object CatalogArchiveCodec {

    /** Разбирает манифест архива и проверяет формат и версию. */
    fun parseManifest(json: String): ArchiveManifest {
        val manifest = try {
            CatalogArchiveFormat.json.decodeFromString(ArchiveManifest.serializer(), json)
        } catch (e: Exception) {
            throw CatalogArchiveException("Файл повреждён: не удалось прочитать манифест")
        }
        if (manifest.format != CatalogArchiveFormat.FORMAT) {
            throw CatalogArchiveException(
                "Это не файл каталога SK (ожидается формат «${CatalogArchiveFormat.FORMAT}»)"
            )
        }
        if (manifest.version > CatalogArchiveFormat.VERSION) {
            throw CatalogArchiveException(
                "Файл создан более новой версией приложения (формат ${manifest.version}). " +
                    "Обновите приложение."
            )
        }
        if (manifest.version < 1) {
            throw CatalogArchiveException("Неподдерживаемая версия файла: ${manifest.version}")
        }
        return manifest
    }

    /** Разбирает каталог с рецептами и проверяет обязательные поля. */
    fun parseCatalog(json: String): Pair<ArchiveCatalog, List<ArchiveRecipe>> {
        val payload = try {
            CatalogArchiveFormat.json.decodeFromString(ArchivePayload.serializer(), json)
        } catch (e: Exception) {
            throw CatalogArchiveException("Файл повреждён: не удалось прочитать каталог")
        }
        val catalog = payload.catalog
            ?: throw CatalogArchiveException("В файле нет каталога")
        if (catalog.name.isBlank()) {
            throw CatalogArchiveException("У каталога не указано название")
        }
        val recipes = payload.recipes.orEmpty()
        if (recipes.size > CatalogArchiveFormat.MAX_RECIPES) {
            throw CatalogArchiveException("Слишком много рецептов в файле (${recipes.size})")
        }
        recipes.forEach { recipe ->
            if (recipe.id.isBlank()) {
                throw CatalogArchiveException(
                    "У рецепта «${recipe.name}» не задан постоянный идентификатор"
                )
            }
            if (recipe.name.isBlank()) {
                throw CatalogArchiveException("Рецепт без идентификатора не имеет названия")
            }
            recipe.ingredients.forEach { ingredient ->
                if (ingredient.name.isBlank()) {
                    throw CatalogArchiveException(
                        "В рецепте «${recipe.name}» есть ингредиент без названия"
                    )
                }
                if (parseQuantity(ingredient.quantity) == null) {
                    throw CatalogArchiveException(
                        "В рецепте «${recipe.name}» у ингредиента «${ingredient.name}» " +
                            "неверное количество «${ingredient.quantity}»"
                    )
                }
            }
        }
        val duplicateIds = recipes.groupBy { it.id }.filterValues { it.size > 1 }.keys
        if (duplicateIds.isNotEmpty()) {
            throw CatalogArchiveException(
                "В файле повторяются идентификаторы рецептов: ${duplicateIds.take(3).joinToString(", ")}"
            )
        }
        return catalog to recipes
    }

    /** Количество ингредиента как точное десятичное число. */
    fun parseQuantity(raw: String): BigDecimal? =
        runCatching { BigDecimal(raw.trim().replace(',', '.')) }.getOrNull()
}

@Serializable
data class ArchivePayload(
    val catalog: ArchiveCatalog? = null,
    val recipes: List<ArchiveRecipe>? = null
)
