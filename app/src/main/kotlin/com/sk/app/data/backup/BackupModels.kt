package com.sk.app.data.backup

import kotlinx.serialization.Serializable

/** Манифест архива резервной копии. */
@Serializable
data class BackupManifest(
    val format_version: Int = 1,
    val app_version: String = "1.0.0",
    val schema_version: Int = 1,
    val created_at: Long = 0,
    val counts: Map<String, Int> = emptyMap(),
    val files: List<String> = emptyList()
)

@Serializable
data class BackupCategory(
    val name: String,
    val isCustom: Boolean = false,
    val sortOrder: Int = 0
)

@Serializable
data class BackupProductCategory(
    val name: String,
    val isCustom: Boolean = false
)

@Serializable
data class BackupProduct(
    val name: String,
    val categoryName: String? = null,
    val manufacturer: String? = null,
    val store: String? = null,
    val packQuantity: String = "1",
    val packUnit: String = "g",
    val packPrice: String? = null,
    val currency: String = "RUB",
    val priceUpdatedAt: Long? = null,
    val notes: String = "",
    val aliases: List<String> = emptyList()
)

@Serializable
data class BackupIngredient(
    val name: String,
    val quantity: String = "0",
    val unit: String = "g",
    val note: String = "",
    val isOptional: Boolean = false,
    val isToTaste: Boolean = false,
    val productName: String? = null,
    val manualCost: String? = null,
    val customFactor: String? = null
)

@Serializable
data class BackupTimer(
    val name: String,
    val durationSeconds: Int = 60,
    val stepOrder: Int? = null
)

@Serializable
data class BackupStep(
    val orderIndex: Int = 0,
    val title: String = "",
    val description: String = "",
    val durationSeconds: Int? = null,
    val ingredientNames: List<String> = emptyList(),
    val timers: List<BackupTimer> = emptyList()
)

@Serializable
data class BackupRecipe(
    val name: String,
    val description: String = "",
    val categoryName: String? = null,
    val photoFile: String? = null,
    val tags: List<String> = emptyList(),
    val difficulty: String = "easy",
    val prepTimeMinutes: Int = 0,
    val cookTimeMinutes: Int = 0,
    val baseServings: Int = 2,
    val actualServings: Int? = null,
    val actualTotalCost: String? = null,
    val tips: List<String> = emptyList(),
    val notes: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val ingredients: List<BackupIngredient> = emptyList(),
    val steps: List<BackupStep> = emptyList()
)

@Serializable
data class BackupShoppingItem(
    val name: String,
    val productName: String? = null,
    val quantityNeeded: String = "0",
    val unit: String = "g",
    val packQuantity: String? = null,
    val packUnit: String? = null,
    val packPrice: String? = null,
    val atHomeQuantity: String = "0",
    val isBought: Boolean = false,
    val actualPrice: String? = null,
    val note: String = "",
    val categoryName: String? = null
)

@Serializable
data class BackupShoppingList(
    val name: String,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val isArchived: Boolean = false,
    val isCompleted: Boolean = false,
    val recipeNames: List<String> = emptyList(),
    val items: List<BackupShoppingItem> = emptyList()
)

@Serializable
data class BackupCatalog(
    val id: String,
    val name: String,
    val description: String = "",
    val coverFile: String? = null,
    /** system | user | imported */
    val type: String = "user",
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sourceCatalogId: String? = null,
    val sourceVersion: Int = 0,
    /** Названия рецептов каталога — связи восстанавливаются по названию. */
    val recipeNames: List<String> = emptyList()
)

@Serializable
data class BackupSettings(
    val themeMode: String = "SYSTEM",
    val recipeViewMode: String = "CARDS",
    val sortField: String = "NAME",
    val sortAscending: Boolean = true,
    val currency: String = "RUB",
    val customCurrency: String = "",
    val keepScreenOn: Boolean = true,
    val timerSound: Boolean = true,
    val timerVibration: Boolean = true,
    val timerNotifications: Boolean = true,
    val quickAddSmallSeconds: Int = 30,
    val quickAddMediumSeconds: Int = 60,
    val quickAddLargeSeconds: Int = 300,
    /** Режим показа коллекции «Что посмотреть?». */
    val mediaViewMode: String = "GRID",
    /** Сортировка коллекции «Что посмотреть?». */
    val mediaSort: String = "NAME",
    val mediaSortAscending: Boolean = true
)

/** Произведение коллекции «Что посмотреть?». */
@Serializable
data class BackupMediaTitle(
    val title: String,
    val originalTitle: String? = null,
    val type: String = "other",
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String = "",
    val reason: String = "",
    val status: String = "planned",
    val rating: Int? = null,
    val comment: String = "",
    val currentSeason: Int? = null,
    val currentEpisode: Int? = null,
    val totalEpisodes: Int? = null,
    val posterFile: String? = null,
    val isFavorite: Boolean = false,
    val addedAt: Long = 0,
    val startedAt: Long? = null,
    val finishedAt: Long? = null
)

/** Полное содержимое архива. */
@Serializable
data class BackupPayload(
    val categories: List<BackupCategory> = emptyList(),
    val productCategories: List<BackupProductCategory> = emptyList(),
    val products: List<BackupProduct> = emptyList(),
    val recipes: List<BackupRecipe> = emptyList(),
    val catalogs: List<BackupCatalog> = emptyList(),
    val shoppingLists: List<BackupShoppingList> = emptyList(),
    /** Коллекция произведений — пусто в копиях, сделанных до раздела «Досуг». */
    val mediaTitles: List<BackupMediaTitle> = emptyList(),
    val settings: BackupSettings = BackupSettings()
)
