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
    val aliases: List<String> = emptyList(),
    /** Фактический запас продукта и его единица измерения. */
    val stockQuantity: String = "0",
    val stockUnit: String = ""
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
    val categoryName: String? = null,
    /** Покупка уже перенесена в запас продукта. */
    val movedToStock: Boolean = false
)

@Serializable
data class BackupShoppingList(
    val name: String,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val isArchived: Boolean = false,
    val isCompleted: Boolean = false,
    val recipeNames: List<String> = emptyList(),
    val items: List<BackupShoppingItem> = emptyList(),
    /** Номер автоназванного списка: пустое значение — список назван пользователем. */
    val autoNumber: Int? = null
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
    val mediaSortAscending: Boolean = true,
    /** Режим показа списка покупок. */
    val purchaseViewMode: String = "CARDS",
    /** Валюта по умолчанию для новых карточек покупок. */
    val purchaseCurrency: String = "RUB"
)

/** Произведение коллекции «Что посмотреть?». */
@Serializable
data class BackupWatchEntry(
    val watchedAt: Long? = null,
    val isRewatch: Boolean = false,
    val rating: Int? = null,
    val durationMinutes: Int? = null,
    val impressions: List<String> = emptyList(),
    val review: String = "",
    val rewatchPreference: String? = null,
    val sourceId: Long? = null
)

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
    val finishedAt: Long? = null,
    /** Идентификатор TMDB. */
    val tmdbId: Int? = null,
    /** Тип произведения в TMDB. */
    val tmdbType: String? = null,
    /** Путь фонового изображения в TMDB. */
    val backdropPath: String? = null,
    /** Путь постера в TMDB: нужен, чтобы скачать картинку заново. */
    val tmdbPosterPath: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val runtime: Int? = null,
    val originalLanguage: String? = null,
    val tmdbStatus: String? = null,
    val collectionId: Int? = null,
    val collectionName: String? = null,
    val lastSyncedAt: Long? = null,
    /** Кандидаты неоднозначного совпадения — сохраняются как есть. */
    val matchCandidates: String? = null,
    /** Идентификатор IMDb — основной внешний идентификатор произведения. */
    val imdbId: String? = null,
    /** Рейтинг IMDb, например 9.0. */
    val imdbRating: Double? = null,
    /** Число голосов IMDb — в OMDb приходит строкой с запятыми. */
    val imdbVotes: String? = null,
    /** Оценка Metacritic. */
    val metascore: String? = null,
    /** Оценка Rotten Tomatoes. */
    val rottenTomatoes: String? = null,
    /** Возрастной рейтинг, например «PG-13». */
    val rated: String? = null,
    /** Дата выхода в исходном виде. */
    val released: String? = null,
    /** Режиссёр. */
    val director: String? = null,
    /** Актёрский состав одной строкой. */
    val actors: String? = null,
    /** Ссылка на страницу IMDb. */
    val imdbUrl: String? = null,
    /** Адрес постера в OMDb — нужен, чтобы скачать картинку заново. */
    val omdbPosterUrl: String? = null,
    /** Тип произведения в OMDb: movie | series. */
    val omdbType: String? = null,
    /** Когда карточка последний раз сверялась с OMDb. */
    val omdbSyncedAt: Long? = null,
    /** Кандидаты OMDb, если при импорте совпадение оказалось неоднозначным. */
    val omdbCandidates: String? = null,
    val preferenceTier: String? = null,
    val mediaCategory: String? = null,
    val importedRewatchCount: Int? = null,
    val sourceId: Long? = null,
    val updatedAt: Long? = null,
    val watchPriority: Int = 0,
    val personalNote: String = "",
    val externalLinks: List<String> = emptyList(),
    val watchHistory: List<BackupWatchEntry>? = null
)

/** Пользовательская подборка. */
@Serializable
data class BackupMediaList(
    val id: String,
    val name: String,
    val description: String = "",
    val coverFile: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0,
    val isFavorite: Boolean = false
)

/** Произведение в подборке. */
@Serializable
data class BackupMediaListItem(
    val listId: String,
    val titleIndex: Int,
    val sortOrder: Int = 0,
    val addedAt: Long = 0
)

/** Отметка о просмотренном эпизоде. */
@Serializable
data class BackupMediaEpisode(
    val titleIndex: Int,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val watchedAt: Long = 0
)

/** Кинофраншиза. */
@Serializable
data class BackupMediaFranchise(
    val id: Int,
    val name: String,
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val addedAt: Long = 0,
    val updatedAt: Long = 0,
    val sortOrder: Int = 0
)

/** Произведение в кинофраншизе. */
@Serializable
data class BackupMediaFranchiseItem(
    val franchiseId: Int,
    val titleIndex: Int,
    val sortOrder: Int = 0
)

/** Каталог покупок. */
@Serializable
data class BackupPurchaseCatalog(
    val title: String,
    val iconKey: String = "shopping_bag",
    val colorArgb: Long = 0,
    val position: Int = 0,
    val isBuiltIn: Boolean = false
)

/** Запись истории цены товара. */
@Serializable
data class BackupPurchasePriceRecord(
    val amount: String? = null,
    val currency: String = "RUB",
    val recordedAt: Long = 0,
    val kind: String = "normal"
)

/** Карточка товара раздела «Покупки». */
@Serializable
data class BackupPurchaseItem(
    val title: String,
    val shopName: String = "",
    val marketplace: String = "ozon",
    val url: String = "",
    val normalizedUrl: String = "",
    val sku: String? = null,
    val price: String? = null,
    val priceCurrency: String = "RUB",
    val discountPrice: String? = null,
    val cardPrice: String? = null,
    val mainPhotoFile: String? = null,
    val extraPhotoFiles: List<String> = emptyList(),
    val description: String = "",
    val characteristics: Map<String, String> = emptyMap(),
    val category: String? = null,
    val manufacturer: String? = null,
    val sellerName: String? = null,
    val rating: Double? = null,
    val reviewCount: Int? = null,
    // --- площадко-специфичные поля (ТЗ п. 3 и п. 4) ---
    val warranty: String? = null,
    val model: String? = null,
    val listingStatus: String? = null,
    val priceRegion: String? = null,
    val condition: String? = null,
    val city: String? = null,
    val sellerType: String? = null,
    val publishedAt: Long? = null,
    val delivery: String? = null,
    val catalogTitle: String? = null,
    val status: String = "planning",
    val priority: String = "medium",
    val plannedDate: Long? = null,
    val plannedBudget: String? = null,
    val desiredPrice: String? = null,
    val quantity: Int = 1,
    val comment: String = "",
    val isFavorite: Boolean = false,
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList(),
    val recommendationReason: String = "",
    val source: String = "manual",
    val addedAt: Long = 0,
    val importedAt: Long = 0,
    val lastFetchedAt: Long = 0,
    val priceRecords: List<BackupPurchasePriceRecord> = emptyList()
)

/** Цель покупки. */
@Serializable
data class BackupPurchaseGoal(
    val title: String,
    val budget: String? = null,
    val currency: String = "RUB",
    val note: String = "",
    val createdAt: Long = 0,
    val closedAt: Long? = null,
    val winnerItemTitle: String? = null
)

/** Сравнение товаров. */
@Serializable
data class BackupPurchaseComparison(
    val title: String,
    val goalTitle: String? = null,
    val winnerItemTitle: String? = null,
    val createdAt: Long = 0,
    val itemTitles: List<String> = emptyList()
)

/** Запись истории покупок. */
@Serializable
data class BackupPurchaseHistory(
    val title: String,
    val shopName: String = "",
    val actualPrice: String? = null,
    val currency: String = "RUB",
    val quantity: Int = 1,
    val purchasedAt: Long = 0,
    val comment: String = ""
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
    /**
     * Счётчик автоназваний списков покупок.
     *
     * Пусто в копиях, сделанных до версии 1.12: нумерация тогда просто
     * продолжается с наибольшего номера в списках.
     */
    val shoppingListSequence: Int = 0,
    /** Коллекция произведений — пусто в копиях, сделанных до раздела «Досуг». */
    val mediaTitles: List<BackupMediaTitle> = emptyList(),
    val libraryImportSessions: List<com.sk.app.data.db.entity.LibraryImportSession> = emptyList(),
    val libraryImportItems: List<com.sk.app.data.db.entity.LibraryImportItem> = emptyList(),
    val libraryPreferenceSettings: com.sk.app.data.db.entity.LibraryPreferenceSettings? = null,
    /** Подборки — пусто в копиях, сделанных до версии 1.7. */
    val mediaLists: List<BackupMediaList> = emptyList(),
    /** Состав подборок. */
    val mediaListItems: List<BackupMediaListItem> = emptyList(),
    /** Отметки о просмотренных эпизодах. */
    val mediaEpisodes: List<BackupMediaEpisode> = emptyList(),
    /** Кинофраншизы. */
    val mediaFranchises: List<BackupMediaFranchise> = emptyList(),
    /** Состав кинофраншиз. */
    val mediaFranchiseItems: List<BackupMediaFranchiseItem> = emptyList(),
    /** Каталоги покупок — пусто в копиях, сделанных до раздела «Покупки». */
    val purchaseCatalogs: List<BackupPurchaseCatalog> = emptyList(),
    /** Карточки товаров покупок. */
    val purchaseItems: List<BackupPurchaseItem> = emptyList(),
    /** Цели покупки. */
    val purchaseGoals: List<BackupPurchaseGoal> = emptyList(),
    /** Сравнения товаров. */
    val purchaseComparisons: List<BackupPurchaseComparison> = emptyList(),
    /** История покупок. */
    val purchaseHistory: List<BackupPurchaseHistory> = emptyList(),
    /**
     * Раздел «Финансы».
     *
     * Пусто в копиях, сделанных до появления раздела: старые архивы
     * восстанавливаются как есть, финансы в них просто отсутствуют.
     */
    val finance: com.sk.app.data.repo.FinanceExport = com.sk.app.data.repo.FinanceExport(),
    val settings: BackupSettings = BackupSettings()
)
