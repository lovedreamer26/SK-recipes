package com.sk.app.data.repo

import android.content.Context
import androidx.room.withTransaction
import com.sk.app.data.backup.BackupWatchEntry
import com.sk.app.data.db.entity.MediaDiaryProfile
import com.sk.app.data.db.entity.WatchHistoryEntry
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.CatalogEntity
import com.sk.app.data.db.entity.ProductAliasEntity
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.db.entity.RecipeCatalogEntity
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeIngredientEntity
import com.sk.app.data.db.entity.RecipeStepEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.db.entity.ShoppingListRecipeEntity
import com.sk.app.data.backup.BackupCategory
import com.sk.app.data.backup.BackupCatalog
import com.sk.app.data.backup.BackupIngredient
import com.sk.app.data.backup.BackupManifest
import com.sk.app.data.backup.BackupMediaEpisode
import com.sk.app.data.backup.BackupMediaFranchise
import com.sk.app.data.backup.BackupMediaFranchiseItem
import com.sk.app.data.backup.BackupMediaList
import com.sk.app.data.backup.BackupMediaListItem
import com.sk.app.data.backup.BackupMediaTitle
import com.sk.app.data.backup.BackupPayload
import com.sk.app.data.backup.BackupProduct
import com.sk.app.data.backup.BackupProductCategory
import com.sk.app.data.backup.BackupPurchaseCatalog
import com.sk.app.data.backup.BackupPurchaseComparison
import com.sk.app.data.backup.BackupPurchaseGoal
import com.sk.app.data.backup.BackupPurchaseHistory
import com.sk.app.data.backup.BackupPurchaseItem
import com.sk.app.data.backup.BackupPurchasePriceRecord
import com.sk.app.data.backup.BackupRecipe
import com.sk.app.data.backup.BackupSettings
import com.sk.app.data.backup.BackupShoppingItem
import com.sk.app.data.backup.BackupShoppingList
import com.sk.app.data.backup.BackupStep
import com.sk.app.data.backup.BackupTimer
import com.sk.app.data.settings.AppSettings
import com.sk.app.data.settings.RecipeSort
import com.sk.app.data.settings.RecipeViewMode
import com.sk.app.data.settings.ThemeMode
import com.sk.app.domain.ProductMatcher
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Результат операции с резервной копией. */
sealed interface BackupResult {
    data class Success(val message: String, val file: File? = null) : BackupResult
    data class Failure(val message: String) : BackupResult
}

class BackupRepository(
    private val context: Context,
    private val db: SkDatabase,
    private val photoStorage: com.sk.app.data.PhotoStorage,
    private val catalogs: CatalogRepository = CatalogRepository(db)
) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    companion object {
        const val FORMAT_VERSION = 1
        const val MANIFEST_NAME = "manifest.json"
        const val PAYLOAD_NAME = "data/payload.json"
        const val PHOTOS_DIR = "photos/"
    }

    // ------------------------------------------------------------------ экспорт

    /** Формирование полного содержимого для архива. */
    suspend fun buildPayload(): BackupPayload = db.withTransaction {
        val recipeDao = db.recipeDao()
        val productDao = db.productDao()
        val shoppingDao = db.shoppingDao()

        val categories = recipeDao.recipeCategories().map {
            BackupCategory(it.name, it.isCustom, it.sortOrder)
        }
        val productCategories = productDao.productCategories().map {
            BackupProductCategory(it.name, it.isCustom)
        }
        val products = productDao.getAll().map { with ->
            BackupProduct(
                name = with.product.name,
                categoryName = with.product.categoryId?.let { id ->
                    productDao.productCategories().firstOrNull { it.id == id }?.name
                },
                manufacturer = with.product.manufacturer,
                store = with.product.store,
                packQuantity = with.product.packQuantity.toPlainString(),
                packUnit = with.product.packUnit,
                packPrice = with.product.packPrice?.toPlainString(),
                currency = with.product.currency,
                priceUpdatedAt = with.product.priceUpdatedAt,
                notes = with.product.notes,
                aliases = with.aliases.map { it.alias },
                stockQuantity = with.product.stockQuantity.toPlainString(),
                stockUnit = with.product.stockUnit
            )
        }

        val recipes = mutableListOf<BackupRecipe>()
        val allRecipes = recipeDao.getAllRecipes()
        allRecipes.forEach { with ->
            val links = recipeDao.stepLinks(with.recipe.id)
            recipes += BackupRecipe(
                name = with.recipe.name,
                description = with.recipe.description,
                categoryName = with.recipe.categoryId?.let { id ->
                    recipeDao.recipeCategories().firstOrNull { it.id == id }?.name
                },
                photoFile = with.recipe.photoPath?.let { path -> File(path).name },
                tags = with.recipe.tags,
                difficulty = with.recipe.difficulty,
                prepTimeMinutes = with.recipe.prepTimeMinutes,
                cookTimeMinutes = with.recipe.cookTimeMinutes,
                baseServings = with.recipe.baseServings,
                actualServings = with.recipe.actualServings,
                actualTotalCost = with.recipe.actualTotalCost?.toPlainString(),
                tips = with.recipe.tips,
                notes = with.recipe.notes,
                isFavorite = with.recipe.isFavorite,
                createdAt = with.recipe.createdAt,
                updatedAt = with.recipe.updatedAt,
                ingredients = with.ingredients.map { ing ->
                    BackupIngredient(
                        name = ing.name,
                        quantity = ing.quantity.toPlainString(),
                        unit = ing.unit,
                        note = ing.note,
                        isOptional = ing.isOptional,
                        isToTaste = ing.isToTaste,
                        productName = ing.productId?.let { pid ->
                            productDao.getById(pid)?.product?.name
                        },
                        manualCost = ing.manualCost?.toPlainString(),
                        customFactor = ing.customFactor?.toPlainString()
                    )
                },
                steps = with.steps.map { step ->
                    BackupStep(
                        orderIndex = step.orderIndex,
                        title = step.title,
                        description = step.description,
                        durationSeconds = step.durationSeconds,
                        ingredientNames = links.filter { it.stepId == step.id }.mapNotNull { link ->
                            with.ingredients.find { it.id == link.ingredientId }?.name
                        },
                        timers = recipeDao.timersOf(with.recipe.id).filter { it.stepId == step.id }.map {
                            BackupTimer(it.name, it.durationSeconds, step.orderIndex)
                        }
                    )
                }
            )
        }

        // Каталоги и их связи с рецептами — часть пользовательских данных.
        val catalogDao = db.catalogDao()
        val backupCatalogs = catalogDao.allCatalogs().map { catalog ->
            BackupCatalog(
                id = catalog.id,
                name = catalog.name,
                description = catalog.description,
                coverFile = catalog.coverPath?.let { path -> File(path).name },
                type = catalog.type,
                sortOrder = catalog.sortOrder,
                createdAt = catalog.createdAt,
                updatedAt = catalog.updatedAt,
                sourceCatalogId = catalog.sourceCatalogId,
                sourceVersion = catalog.sourceVersion,
                recipeNames = catalogDao.linksOfCatalog(catalog.id).mapNotNull { link ->
                    recipeDao.getById(link.recipeId)?.recipe?.name
                }
            )
        }

        val shoppingLists = mutableListOf<BackupShoppingList>()
        shoppingDao.getAllLists().forEach { list ->
            val items = shoppingDao.itemsOf(list.id)
            shoppingLists += BackupShoppingList(
                name = list.name,
                createdAt = list.createdAt,
                updatedAt = list.updatedAt,
                isArchived = list.isArchived,
                isCompleted = list.isCompleted,
                recipeNames = shoppingDao.listRecipesOf(list.id).mapNotNull { link ->
                    recipeDao.getById(link.recipeId)?.recipe?.name
                },
                autoNumber = list.autoNumber,
                items = items.map { item ->
                    BackupShoppingItem(
                        name = item.name,
                        productName = item.productId?.let { pid -> productDao.getById(pid)?.product?.name },
                        quantityNeeded = item.quantityNeeded.toPlainString(),
                        unit = item.unit,
                        packQuantity = item.packQuantity?.toPlainString(),
                        packUnit = item.packUnit,
                        packPrice = item.packPrice?.toPlainString(),
                        atHomeQuantity = item.atHomeQuantity.toPlainString(),
                        isBought = item.isBought,
                        actualPrice = item.actualPrice?.toPlainString(),
                        note = item.note,
                        movedToStock = item.movedToStock,
                        categoryName = item.categoryId?.let { id ->
                            productDao.productCategories().firstOrNull { it.id == id }?.name
                        }
                    )
                }
            )
        }

        val settings = contextSettings()

        // Коллекция «Что посмотреть?» — вместе с постерами.
        val libraryDao = db.libraryImportDao()
        val librarySessions = libraryDao.sessions()
        val mediaEntities = db.mediaDao().getAll()
        val diaryProfiles = db.mediaDiaryDao().profiles().associateBy { it.mediaId }
        val watchEvents = db.mediaDiaryDao().history().groupBy { it.mediaId }
        val mediaTitles = mediaEntities.map { title ->
            BackupMediaTitle(
                title = title.title,
                originalTitle = title.originalTitle,
                type = title.type,
                year = title.year,
                genres = title.genres,
                description = title.description,
                reason = title.reason,
                status = title.status,
                rating = title.rating,
                comment = title.comment,
                currentSeason = title.currentSeason,
                currentEpisode = title.currentEpisode,
                totalEpisodes = title.totalEpisodes,
                posterFile = title.posterPath?.let { path -> File(path).name },
                isFavorite = title.isFavorite,
                addedAt = title.addedAt,
                startedAt = title.startedAt,
                finishedAt = title.finishedAt,
                tmdbId = title.tmdbId,
                tmdbType = title.tmdbType,
                backdropPath = title.backdropPath,
                tmdbPosterPath = title.tmdbPosterPath,
                voteAverage = title.voteAverage,
                voteCount = title.voteCount,
                runtime = title.runtime,
                originalLanguage = title.originalLanguage,
                tmdbStatus = title.tmdbStatus,
                collectionId = title.collectionId,
                collectionName = title.collectionName,
                lastSyncedAt = title.lastSyncedAt,
                matchCandidates = title.matchCandidates,
                imdbId = title.imdbId,
                imdbRating = title.imdbRating,
                imdbVotes = title.imdbVotes,
                metascore = title.metascore,
                rottenTomatoes = title.rottenTomatoes,
                rated = title.rated,
                released = title.released,
                director = title.director,
                actors = title.actors,
                imdbUrl = title.imdbUrl,
                omdbPosterUrl = title.omdbPosterUrl,
                omdbType = title.omdbType,
                omdbSyncedAt = title.omdbSyncedAt,
                omdbCandidates = title.omdbCandidates,
                preferenceTier = title.preferenceTier,
                mediaCategory = title.mediaCategory,
                importedRewatchCount = title.importedRewatchCount,
                sourceId = title.id,
                updatedAt = title.updatedAt,
                watchPriority = diaryProfiles[title.id]?.priority ?: 0,
                personalNote = diaryProfiles[title.id]?.note.orEmpty(),
                externalLinks = diaryProfiles[title.id]?.links.orEmpty(),
                watchHistory = watchEvents[title.id].orEmpty().map {
                    BackupWatchEntry(it.watchedAt, it.isRewatch, it.rating, it.durationMinutes,
                        it.impressions, it.review, it.rewatchPreference, it.id)
                }
            )
        }

        // Подборки, отметки серий и кинофраншизы. Состав хранится по номеру
        // карточки в списке: идентификаторы при восстановлении меняются.
        val mediaTitleIndexes = mediaEntities.withIndex().associate { (index, item) -> item.id to index }
        val listDao = db.mediaListDao()
        val mediaLists = listDao.lists().map { list ->
            BackupMediaList(
                id = list.id,
                name = list.name,
                description = list.description,
                coverFile = list.coverPath?.let { path -> File(path).name },
                createdAt = list.createdAt,
                updatedAt = list.updatedAt,
                sortOrder = list.sortOrder,
                isFavorite = list.isFavorite
            )
        }
        val mediaListItems = listDao.allItems().mapNotNull { item ->
            val index = mediaTitleIndexes[item.titleId] ?: return@mapNotNull null
            BackupMediaListItem(
                listId = item.listId,
                titleIndex = index,
                sortOrder = item.sortOrder,
                addedAt = item.addedAt
            )
        }
        val mediaEpisodes = db.mediaEpisodeDao().all().mapNotNull { episode ->
            val index = mediaTitleIndexes[episode.titleId] ?: return@mapNotNull null
            BackupMediaEpisode(
                titleIndex = index,
                seasonNumber = episode.seasonNumber,
                episodeNumber = episode.episodeNumber,
                watchedAt = episode.watchedAt
            )
        }
        val franchiseDao = db.mediaFranchiseDao()
        val mediaFranchises = franchiseDao.franchises().map { franchise ->
            BackupMediaFranchise(
                id = franchise.id,
                name = franchise.name,
                overview = franchise.overview,
                posterPath = franchise.posterPath,
                backdropPath = franchise.backdropPath,
                addedAt = franchise.addedAt,
                updatedAt = franchise.updatedAt,
                sortOrder = franchise.sortOrder
            )
        }
        val mediaFranchiseItems = franchiseDao.allItems().mapNotNull { item ->
            val index = mediaTitleIndexes[item.titleId] ?: return@mapNotNull null
            BackupMediaFranchiseItem(
                franchiseId = item.franchiseId,
                titleIndex = index,
                sortOrder = item.sortOrder
            )
        }

        // Раздел «Покупки»: каталоги, карточки, цели, сравнения и история.
        val purchaseDao = db.purchaseDao()
        val purchaseCatalogEntities = purchaseDao.catalogs()
        val purchaseCatalogTitles = purchaseCatalogEntities.associate { it.id to it.title }
        val purchaseCatalogs = purchaseCatalogEntities.map { catalog ->
            BackupPurchaseCatalog(
                title = catalog.title,
                iconKey = catalog.iconKey,
                colorArgb = catalog.colorArgb,
                position = catalog.position,
                isBuiltIn = catalog.isBuiltIn
            )
        }

        val purchaseItemEntities = purchaseDao.items()
        val purchaseItemTitles = purchaseItemEntities.associate { it.id to it.title }
        val purchaseItems = purchaseItemEntities.map { item ->
            BackupPurchaseItem(
                title = item.title,
                shopName = item.shopName,
                marketplace = item.marketplace,
                url = item.url,
                normalizedUrl = item.normalizedUrl,
                sku = item.sku,
                price = item.priceAmount?.toPlainString(),
                priceCurrency = item.priceCurrency,
                discountPrice = item.discountAmount?.toPlainString(),
                cardPrice = item.cardAmount?.toPlainString(),
                mainPhotoFile = item.mainPhotoPath?.let { path -> File(path).name },
                extraPhotoFiles = item.extraPhotoPaths.map { path -> File(path).name },
                description = item.description,
                characteristics = item.characteristics,
                category = item.category,
                manufacturer = item.manufacturer,
                sellerName = item.sellerName,
                rating = item.rating,
                reviewCount = item.reviewCount,
                warranty = item.warranty,
                model = item.model,
                listingStatus = item.listingStatus,
                priceRegion = item.priceRegion,
                condition = item.condition,
                city = item.city,
                sellerType = item.sellerType,
                publishedAt = item.publishedAt,
                delivery = item.delivery,
                catalogTitle = item.catalogId?.let { id -> purchaseCatalogTitles[id] },
                status = item.status,
                priority = item.priority,
                plannedDate = item.plannedDate,
                plannedBudget = item.plannedBudget?.toPlainString(),
                desiredPrice = item.desiredPrice?.toPlainString(),
                quantity = item.quantity,
                comment = item.comment,
                isFavorite = item.isFavorite,
                pros = item.pros,
                cons = item.cons,
                recommendationReason = item.recommendationReason,
                source = item.source,
                addedAt = item.addedAt,
                importedAt = item.importedAt,
                lastFetchedAt = item.lastFetchedAt,
                priceRecords = purchaseDao.priceRecords(item.id).map { record ->
                    BackupPurchasePriceRecord(
                        amount = record.amount?.toPlainString(),
                        currency = record.currency,
                        recordedAt = record.recordedAt,
                        kind = record.kind
                    )
                }
            )
        }

        val purchaseGoalEntities = purchaseDao.goals()
        val purchaseGoalTitles = purchaseGoalEntities.associate { it.id to it.title }
        val purchaseGoals = purchaseGoalEntities.map { goal ->
            BackupPurchaseGoal(
                title = goal.title,
                budget = goal.budget?.toPlainString(),
                currency = goal.currency,
                note = goal.note,
                createdAt = goal.createdAt,
                closedAt = goal.closedAt,
                winnerItemTitle = goal.winnerItemId?.let { id -> purchaseItemTitles[id] }
            )
        }

        val purchaseComparisonItems = purchaseDao.comparisonItems()
        val purchaseComparisons = purchaseDao.comparisons().map { comparison ->
            BackupPurchaseComparison(
                title = comparison.title,
                goalTitle = comparison.goalId?.let { id -> purchaseGoalTitles[id] },
                winnerItemTitle = comparison.winnerItemId?.let { id -> purchaseItemTitles[id] },
                createdAt = comparison.createdAt,
                itemTitles = purchaseComparisonItems
                    .filter { it.comparisonId == comparison.id }
                    .mapNotNull { link -> purchaseItemTitles[link.itemId] }
            )
        }

        val purchaseHistory = purchaseDao.history().map { record ->
            BackupPurchaseHistory(
                title = record.title,
                shopName = record.shopName,
                actualPrice = record.actualAmount?.toPlainString(),
                currency = record.currency,
                quantity = record.quantity,
                purchasedAt = record.purchasedAt,
                comment = record.comment
            )
        }

        BackupPayload(
            categories = categories,
            productCategories = productCategories,
            products = products,
            recipes = recipes,
            catalogs = backupCatalogs,
            shoppingLists = shoppingLists,
            shoppingListSequence = shoppingDao.listSequence()?.value ?: 0,
            mediaTitles = mediaTitles,
            libraryImportSessions = librarySessions,
            libraryImportItems = librarySessions.flatMap { libraryDao.items(it.id) },
            libraryPreferenceSettings = libraryDao.settings(),
            mediaLists = mediaLists,
            mediaListItems = mediaListItems,
            mediaEpisodes = mediaEpisodes,
            mediaFranchises = mediaFranchises,
            mediaFranchiseItems = mediaFranchiseItems,
            purchaseCatalogs = purchaseCatalogs,
            purchaseItems = purchaseItems,
            purchaseGoals = purchaseGoals,
            purchaseComparisons = purchaseComparisons,
            purchaseHistory = purchaseHistory,
            finance = com.sk.app.data.repo.FinanceTransfer(db).buildExport(),
            settings = settings
        )
    }

    private suspend fun contextSettings(): BackupSettings {
        val settings = com.sk.app.data.settings.SettingsRepository(context).snapshot()
        return BackupSettings(
            themeMode = settings.themeMode.name,
            recipeViewMode = settings.recipeViewMode.name,
            sortField = settings.sortField.name,
            sortAscending = settings.sortAscending,
            currency = settings.currency,
            customCurrency = settings.customCurrency,
            keepScreenOn = settings.keepScreenOn,
            timerSound = settings.timerSound,
            timerVibration = settings.timerVibration,
            timerNotifications = settings.timerNotifications,
            quickAddSmallSeconds = settings.quickAddSmallSeconds,
            quickAddMediumSeconds = settings.quickAddMediumSeconds,
            quickAddLargeSeconds = settings.quickAddLargeSeconds,
            mediaViewMode = settings.mediaViewMode.name,
            mediaSort = settings.mediaSort.name,
            mediaSortAscending = settings.mediaSortAscending,
            purchaseViewMode = settings.purchaseViewMode.name,
            purchaseCurrency = settings.purchaseCurrency
        )
    }

    /** Запись архива в файл. */
    suspend fun exportTo(file: File): BackupResult = try {
        val payload = buildPayload()
        val manifest = BackupManifest(
            format_version = FORMAT_VERSION,
            app_version = "1.0.0",
            schema_version = 1,
            created_at = System.currentTimeMillis(),
            counts = mapOf(
                "recipes" to payload.recipes.size,
                "products" to payload.products.size,
                "recipe_categories" to payload.categories.size,
                "catalogs" to payload.catalogs.size,
                "shopping_lists" to payload.shoppingLists.size,
                "media_titles" to payload.mediaTitles.size,
                "purchase_items" to payload.purchaseItems.size,
                "purchase_catalogs" to payload.purchaseCatalogs.size,
                "purchase_goals" to payload.purchaseGoals.size,
                "purchase_comparisons" to payload.purchaseComparisons.size,
                "purchase_history" to payload.purchaseHistory.size,
                "finance_transactions" to payload.finance.transactions.size,
                "finance_categories" to payload.finance.categories.size,
                "finance_payment_templates" to payload.finance.templates.size,
                "finance_budget_plans" to payload.finance.plans.size
            ),
            files = listOf(MANIFEST_NAME, PAYLOAD_NAME)
        )

        file.parentFile?.mkdirs()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_NAME))
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(PAYLOAD_NAME))
            zip.write(json.encodeToString(BackupPayload.serializer(), payload).toByteArray())
            zip.closeEntry()

            payload.recipes.forEach { recipe ->
                recipe.photoFile?.let { name ->
                    val source = File(photoStorage.photoDirectory(), name)
                    if (source.exists()) {
                        zip.putNextEntry(ZipEntry(PHOTOS_DIR + name))
                        source.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }

            // Обложки каталогов едут вместе с копией, иначе каталог останется без картинки.
            payload.catalogs.forEach { catalog ->
                catalog.coverFile?.let { name ->
                    val source = File(photoStorage.photoDirectory(), name)
                    if (source.exists()) {
                        zip.putNextEntry(ZipEntry(PHOTOS_DIR + name))
                        source.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }

            // Постеры коллекции «Что посмотреть?».
            payload.mediaTitles.forEach { title ->
                title.posterFile?.let { name ->
                    val source = File(photoStorage.photoDirectory(), name)
                    if (source.exists()) {
                        zip.putNextEntry(ZipEntry(PHOTOS_DIR + name))
                        source.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }

            // Фотографии товаров раздела «Покупки».
            payload.purchaseItems.forEach { item ->
                val names = listOfNotNull(item.mainPhotoFile) + item.extraPhotoFiles
                names.distinct().forEach { name ->
                    val source = File(photoStorage.photoDirectory(), name)
                    if (source.exists()) {
                        zip.putNextEntry(ZipEntry(PHOTOS_DIR + name))
                        source.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
        BackupResult.Success("Резервная копия создана: ${file.name}", file)
    } catch (e: Exception) {
        BackupResult.Failure("Не удалось создать резервную копию: ${e.message ?: "неизвестная ошибка"}")
    }

    /** Локальная автоматическая копия перед восстановлением. */
    suspend fun createAutoBackup(): File? = try {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val file = File(dir, "auto_before_restore_${System.currentTimeMillis()}.skbackup")
        val result = exportTo(file)
        if (result is BackupResult.Success) file else null
    } catch (_: Exception) {
        null
    }

    // ------------------------------------------------------------------ импорт

    /** Чтение и проверка архива без изменения данных. */
    suspend fun inspect(file: File): BackupResult {
        val parsed = readArchive(file)
        return when (parsed) {
            is ArchiveRead.Failure -> BackupResult.Failure(parsed.message)
            is ArchiveRead.Ok -> BackupResult.Success(
                "Архив корректен: рецептов ${parsed.payload.recipes.size}, продуктов ${parsed.payload.products.size}, " +
                    "каталогов ${parsed.payload.catalogs.size}, списков ${parsed.payload.shoppingLists.size}, " +
                    "произведений ${parsed.payload.mediaTitles.size}, товаров ${parsed.payload.purchaseItems.size}"
            )
        }
    }

    private sealed interface ArchiveRead {
        data class Ok(val payload: BackupPayload, val photos: Map<String, ByteArray>) : ArchiveRead
        data class Failure(val message: String) : ArchiveRead
    }

    private fun readArchive(file: File): ArchiveRead {
        if (!file.exists()) return ArchiveRead.Failure("Файл резервной копии не найден.")
        return try {
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(file.inputStream().buffered()).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        entries[entry.name] = zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val manifestBytes = entries[MANIFEST_NAME]
                ?: return ArchiveRead.Failure("В архиве отсутствует манифест ($MANIFEST_NAME).")
            val manifest = runCatching {
                json.decodeFromString(BackupManifest.serializer(), manifestBytes.toString(Charsets.UTF_8))
            }.getOrElse { return ArchiveRead.Failure("Манифест повреждён: ${it.message}") }

            if (manifest.format_version > FORMAT_VERSION) {
                return ArchiveRead.Failure("Формат архива новее приложения (${manifest.format_version} > $FORMAT_VERSION).")
            }

            val payloadBytes = entries[PAYLOAD_NAME]
                ?: return ArchiveRead.Failure("В архиве отсутствует файл данных ($PAYLOAD_NAME).")
            val payload = runCatching {
                json.decodeFromString(BackupPayload.serializer(), payloadBytes.toString(Charsets.UTF_8))
            }.getOrElse { return ArchiveRead.Failure("Данные архива повреждены: ${it.message}") }

            val missing = manifest.files.filter { !entries.containsKey(it) }
            if (missing.isNotEmpty()) {
                return ArchiveRead.Failure("В архиве отсутствуют файлы: ${missing.joinToString(", ")}.")
            }

            // Фотографии хранятся по имени файла — без префикса каталога.
            val photos = entries
                .filterKeys { it.startsWith(PHOTOS_DIR) }
                .mapKeys { (key, _) -> key.removePrefix(PHOTOS_DIR) }
            ArchiveRead.Ok(payload, photos)
        } catch (e: Exception) {
            ArchiveRead.Failure("Не удалось прочитать архив: ${e.message ?: "повреждённый файл"}")
        }
    }

    /**
     * Восстановление данных из архива.
     * Сначала создаётся локальная копия текущего состояния, затем данные заменяются транзакционно.
     */
    suspend fun importFrom(file: File): BackupResult {
        val parsed = readArchive(file)
        if (parsed is ArchiveRead.Failure) return BackupResult.Failure(parsed.message)
        val ok = parsed as ArchiveRead.Ok

        createAutoBackup()

        return try {
            db.withTransaction {
                val recipeDao = db.recipeDao()
                val productDao = db.productDao()
                val shoppingDao = db.shoppingDao()

                // Очистка пользовательских данных (таблицы каскадно чистят зависимые).
                recipeDao.clearAll()
                productDao.clearAll()
                shoppingDao.clearAll()
                db.catalogDao().clearCatalogs()
                db.libraryImportDao().clearSessions()
                db.libraryImportDao().clearSettings()
                db.mediaDao().clearAll()
                // Состав подборок, отметок серий и франшиз очищается вместе
                // с карточками: ссылки на них больше не действуют.
                db.mediaListDao().deleteAllItems()
                db.mediaListDao().deleteAll()
                db.mediaEpisodeDao().deleteAll()
                db.mediaFranchiseDao().deleteAllItems()
                db.mediaFranchiseDao().deleteAll()

                // Категории
                val recipeCategoryIds = mutableMapOf<String, Long>()
                ok.payload.categories.forEach { category ->
                    recipeCategoryIds[category.name] = recipeDao.insertRecipeCategory(
                        RecipeCategoryEntity(
                            name = category.name,
                            isCustom = category.isCustom,
                            sortOrder = category.sortOrder
                        )
                    )
                }
                val productCategoryIds = mutableMapOf<String, Long>()
                ok.payload.productCategories.forEach { category ->
                    productCategoryIds[category.name] = productDao.insertProductCategory(
                        ProductCategoryEntity(name = category.name, isCustom = category.isCustom)
                    )
                }

                // Каталоги: восстанавливаются вместе со связями рецептов.
                val catalogDao = db.catalogDao()
                val catalogIds = mutableSetOf<String>()
                ok.payload.catalogs.forEach { catalog ->
                    catalogDao.insertCatalog(
                        CatalogEntity(
                            id = catalog.id,
                            name = catalog.name,
                            description = catalog.description,
                            coverPath = catalog.coverFile?.let { name ->
                                photoStorage.restorePhoto(name, ok.photos[name])
                            },
                            type = catalog.type,
                            createdAt = catalog.createdAt,
                            updatedAt = catalog.updatedAt,
                            sortOrder = catalog.sortOrder,
                            sourceCatalogId = catalog.sourceCatalogId,
                            sourceVersion = catalog.sourceVersion
                        )
                    )
                    catalogIds += catalog.id
                }

                // Продукты
                val productIds = mutableMapOf<String, Long>()
                ok.payload.products.forEach { product ->
                    val id = productDao.insertProduct(
                        ProductEntity(
                            name = product.name,
                            categoryId = product.categoryName?.let { productCategoryIds[it] },
                            manufacturer = product.manufacturer,
                            store = product.store,
                            packQuantity = product.packQuantity.toBigDecimalOrZero(),
                            packUnit = product.packUnit,
                            packPrice = product.packPrice?.toBigDecimalOrNull(),
                            currency = product.currency,
                            priceUpdatedAt = product.priceUpdatedAt,
                            notes = product.notes,
                            stockQuantity = product.stockQuantity.toBigDecimalOrZero(),
                            stockUnit = product.stockUnit
                        )
                    )
                    productIds[ProductMatcher.normalize(product.name)] = id
                    if (product.aliases.isNotEmpty()) {
                        productDao.insertAliases(
                            product.aliases.map { ProductAliasEntity(productId = id, alias = it) }
                        )
                    }
                }

                // Рецепты
                val recipeIdsByName = mutableMapOf<String, Long>()
                ok.payload.recipes.forEach { recipe ->
                    val recipeId = recipeDao.insertRecipe(
                        RecipeEntity(
                            name = recipe.name,
                            description = recipe.description,
                            categoryId = recipe.categoryName?.let { recipeCategoryIds[it] },
                            photoPath = recipe.photoFile?.let { name ->
                                photoStorage.restorePhoto(name, ok.photos[name])
                            },
                            tags = recipe.tags,
                            difficulty = recipe.difficulty,
                            prepTimeMinutes = recipe.prepTimeMinutes,
                            cookTimeMinutes = recipe.cookTimeMinutes,
                            baseServings = recipe.baseServings,
                            actualServings = recipe.actualServings,
                            actualTotalCost = recipe.actualTotalCost?.toBigDecimalOrNull(),
                            tips = recipe.tips,
                            notes = recipe.notes,
                            isFavorite = recipe.isFavorite,
                            createdAt = recipe.createdAt,
                            updatedAt = recipe.updatedAt
                        )
                    )
                    recipeIdsByName.putIfAbsent(recipe.name, recipeId)

                    val ingredientIds = mutableMapOf<String, Long>()
                    recipe.ingredients.forEachIndexed { index, ingredient ->
                        val id = recipeDao.insertIngredient(
                            RecipeIngredientEntity(
                                recipeId = recipeId,
                                name = ingredient.name,
                                quantity = ingredient.quantity.toBigDecimalOrZero(),
                                unit = ingredient.unit,
                                note = ingredient.note,
                                isOptional = ingredient.isOptional,
                                isToTaste = ingredient.isToTaste,
                                productId = ingredient.productName?.let { productIds[ProductMatcher.normalize(it)] },
                                manualCost = ingredient.manualCost?.toBigDecimalOrNull(),
                                customFactor = ingredient.customFactor?.toBigDecimalOrNull(),
                                sortOrder = index
                            )
                        )
                        ingredientIds[ProductMatcher.normalize(ingredient.name)] = id
                    }

                    recipe.steps.forEachIndexed { index, step ->
                        val stepId = recipeDao.insertStep(
                            RecipeStepEntity(
                                recipeId = recipeId,
                                orderIndex = index,
                                title = step.title,
                                description = step.description,
                                durationSeconds = step.durationSeconds
                            )
                        )
                        val links = step.ingredientNames.mapNotNull { name ->
                            ingredientIds[ProductMatcher.normalize(name)]?.let { RecipeStepIngredientEntity(stepId = stepId, ingredientId = it) }
                        }
                        if (links.isNotEmpty()) recipeDao.insertStepLinks(links)
                        step.timers.forEach { timer ->
                            recipeDao.insertTimer(
                                RecipeTimerEntity(
                                    recipeId = recipeId,
                                    stepId = stepId,
                                    name = timer.name,
                                    durationSeconds = timer.durationSeconds.coerceAtLeast(1)
                                )
                            )
                        }
                    }
                }

                // Связи «каталог ↔ рецепт» восстанавливаются по названиям рецептов.
                val now = System.currentTimeMillis()
                ok.payload.catalogs.forEach { catalog ->
                    if (catalog.id !in catalogIds) return@forEach
                    catalog.recipeNames.forEach { name ->
                        val recipeId = recipeIdsByName[name] ?: return@forEach
                        catalogDao.insertLink(
                            RecipeCatalogEntity(
                                catalogId = catalog.id,
                                recipeId = recipeId,
                                addedAt = now,
                                sortOrder = 0
                            )
                        )
                    }
                }

                // Списки покупок
                ok.payload.shoppingLists.forEach { list ->
                    val listId = shoppingDao.insertList(
                        ShoppingListEntity(
                            name = list.name,
                            autoNumber = list.autoNumber,
                            createdAt = list.createdAt,
                            updatedAt = list.updatedAt,
                            isArchived = list.isArchived,
                            isCompleted = list.isCompleted
                        )
                    )
                    val items = list.items.map { item ->
                        ShoppingListItemEntity(
                            listId = listId,
                            productId = item.productName?.let { productIds[ProductMatcher.normalize(it)] },
                            name = item.name,
                            quantityNeeded = item.quantityNeeded.toBigDecimalOrZero(),
                            unit = item.unit,
                            packQuantity = item.packQuantity?.toBigDecimalOrNull(),
                            packUnit = item.packUnit,
                            packPrice = item.packPrice?.toBigDecimalOrNull(),
                            atHomeQuantity = item.atHomeQuantity.toBigDecimalOrZero(),
                            isBought = item.isBought,
                            actualPrice = item.actualPrice?.toBigDecimalOrNull(),
                            note = item.note,
                            movedToStock = item.movedToStock,
                            categoryId = item.categoryName?.let { productCategoryIds[it] }
                        )
                    }
                    if (items.isNotEmpty()) shoppingDao.insertItems(items)
                }

                // Счётчик автоназваний: нумерация продолжается с того места, на
                // котором она остановилась в копии.
                val restoredSequence = maxOf(
                    ok.payload.shoppingListSequence,
                    ok.payload.shoppingLists.maxOfOrNull { it.autoNumber ?: 0 } ?: 0
                )
                if (restoredSequence > 0) {
                    shoppingDao.upsertListSequence(
                        com.sk.app.data.db.entity.ShoppingListSequenceEntity(id = 1, value = restoredSequence)
                    )
                }

                // Коллекция «Что посмотреть?» — вместе с постерами.
                val restoredTitleIds = mutableListOf<Long>()
                val mediaIdMap = mutableMapOf<Long, Long>()
                val watchIdMap = mutableMapOf<Long, Long>()
                ok.payload.mediaTitles.forEach { title ->
                    val id = db.mediaDao().insert(
                        com.sk.app.data.db.entity.MediaTitleEntity(
                            title = title.title,
                            originalTitle = title.originalTitle,
                            type = title.type,
                            year = title.year,
                            genres = title.genres,
                            description = title.description,
                            reason = title.reason,
                            status = title.status,
                            rating = title.rating,
                            comment = title.comment,
                            currentSeason = title.currentSeason,
                            currentEpisode = title.currentEpisode,
                            totalEpisodes = title.totalEpisodes,
                            posterPath = title.posterFile?.let { name ->
                                photoStorage.restorePhoto(name, ok.photos[name])
                            },
                            isFavorite = title.isFavorite,
                            addedAt = title.addedAt,
                            startedAt = title.startedAt,
                            finishedAt = title.finishedAt,
                            updatedAt = title.updatedAt ?: title.addedAt,
                            tmdbId = title.tmdbId,
                            tmdbType = title.tmdbType,
                            backdropPath = title.backdropPath,
                            tmdbPosterPath = title.tmdbPosterPath,
                            voteAverage = title.voteAverage,
                            voteCount = title.voteCount,
                            runtime = title.runtime,
                            originalLanguage = title.originalLanguage,
                            tmdbStatus = title.tmdbStatus,
                            collectionId = title.collectionId,
                            collectionName = title.collectionName,
                            lastSyncedAt = title.lastSyncedAt,
                            matchCandidates = title.matchCandidates,
                            imdbId = title.imdbId,
                            imdbRating = title.imdbRating,
                            imdbVotes = title.imdbVotes,
                            metascore = title.metascore,
                            rottenTomatoes = title.rottenTomatoes,
                            rated = title.rated,
                            released = title.released,
                            director = title.director,
                            actors = title.actors,
                            imdbUrl = title.imdbUrl,
                            omdbPosterUrl = title.omdbPosterUrl,
                            omdbType = title.omdbType,
                            omdbSyncedAt = title.omdbSyncedAt,
                            omdbCandidates = title.omdbCandidates,
                            preferenceTier = com.sk.app.domain.PreferenceTier.parse(title.preferenceTier)?.name,
                            mediaCategory = com.sk.app.domain.MediaCategory.parse(title.mediaCategory)?.name,
                            importedRewatchCount = title.importedRewatchCount
                        )
                    )
                    if (title.watchPriority != 0 || title.personalNote.isNotEmpty() || title.externalLinks.isNotEmpty()) {
                        db.mediaDiaryDao().putProfile(MediaDiaryProfile(id, title.watchPriority.coerceIn(-1, 1),
                            title.personalNote, title.externalLinks.distinct()))
                    }
                    val entries = title.watchHistory ?: if (title.status == "watched") {
                        listOf(BackupWatchEntry(title.finishedAt?.takeIf { it > 0 }, rating = title.rating,
                            durationMinutes = title.runtime?.takeIf { title.type == "movie" && it > 0 }, review = title.comment))
                    } else emptyList()
                    entries.forEach { entry ->
                        val watchId = db.mediaDiaryDao().insert(WatchHistoryEntry(mediaId = id,
                            watchedAt = entry.watchedAt, isRewatch = entry.isRewatch, rating = entry.rating,
                            durationMinutes = entry.durationMinutes, impressions = entry.impressions,
                            review = entry.review, rewatchPreference = entry.rewatchPreference))
                        entry.sourceId?.let { watchIdMap[it] = watchId }
                    }
                    restoredTitleIds.add(id)
                    title.sourceId?.let { mediaIdMap[it] = id }
                }

                // Подборки, отметки серий и кинофраншизы: состав восстанавливается
                // по номеру карточки в списке.
                val listDao = db.mediaListDao()
                ok.payload.mediaLists.forEach { list ->
                    listDao.upsert(
                        com.sk.app.data.db.entity.MediaListEntity(
                            id = list.id,
                            name = list.name,
                            description = list.description,
                            coverPath = list.coverFile?.let { name ->
                                photoStorage.restorePhoto(name, ok.photos[name])
                            },
                            createdAt = list.createdAt,
                            updatedAt = list.updatedAt,
                            sortOrder = list.sortOrder,
                            isFavorite = list.isFavorite
                        )
                    )
                }
                ok.payload.mediaListItems.forEach { item ->
                    val titleId = restoredTitleIds.getOrNull(item.titleIndex) ?: return@forEach
                    listDao.upsertItem(
                        com.sk.app.data.db.entity.MediaListItemEntity(
                            listId = item.listId,
                            titleId = titleId,
                            sortOrder = item.sortOrder,
                            addedAt = item.addedAt
                        )
                    )
                }
                val episodeDao = db.mediaEpisodeDao()
                ok.payload.mediaEpisodes.forEach { episode ->
                    val titleId = restoredTitleIds.getOrNull(episode.titleIndex) ?: return@forEach
                    episodeDao.insert(
                        com.sk.app.data.db.entity.MediaEpisodeEntity(
                            titleId = titleId,
                            seasonNumber = episode.seasonNumber,
                            episodeNumber = episode.episodeNumber,
                            watchedAt = episode.watchedAt
                        )
                    )
                }
                val franchiseDao = db.mediaFranchiseDao()
                ok.payload.mediaFranchises.forEach { franchise ->
                    franchiseDao.upsert(
                        com.sk.app.data.db.entity.MediaFranchiseEntity(
                            id = franchise.id,
                            name = franchise.name,
                            overview = franchise.overview,
                            posterPath = franchise.posterPath,
                            backdropPath = franchise.backdropPath,
                            addedAt = franchise.addedAt,
                            updatedAt = franchise.updatedAt,
                            sortOrder = franchise.sortOrder
                        )
                    )
                }
                val libraryDao = db.libraryImportDao()
                ok.payload.libraryImportSessions.forEach { session ->
                    libraryDao.insert(if (session.state in setOf("queued", "review")) session.copy(state = "paused",
                        message = "Копия восстановлена. Продолжите проверку, когда будете готовы.") else session)
                }
                val sessionIds = ok.payload.libraryImportSessions.mapTo(hashSetOf()) { it.id }
                libraryDao.insertItems(ok.payload.libraryImportItems.filter { it.sessionId in sessionIds }.map { item ->
                    val unresolved = item.state in setOf("ready", "existing", "ambiguous", "missing", "failed")
                    item.copy(mediaId = item.mediaId?.let(mediaIdMap::get),
                        watchId = item.watchId?.let(watchIdMap::get),
                        state = if (unresolved) "queued" else item.state,
                        matches = if (unresolved) null else item.matches,
                        choice = if (unresolved) null else item.choice)
                })
                ok.payload.libraryPreferenceSettings?.let { settings ->
                    libraryDao.settings(settings.copy(assignment =
                        com.sk.app.domain.TierAssignmentProgress.remap(settings.assignment, mediaIdMap)))
                }
                ok.payload.mediaFranchiseItems.forEach { item ->
                    val titleId = restoredTitleIds.getOrNull(item.titleIndex) ?: return@forEach
                    franchiseDao.upsertItem(
                        com.sk.app.data.db.entity.MediaFranchiseItemEntity(
                            franchiseId = item.franchiseId,
                            titleId = titleId,
                            sortOrder = item.sortOrder
                        )
                    )
                }

                // Раздел «Покупки»: каталоги, карточки, цели, сравнения, история.
                val purchaseDao = db.purchaseDao()
                purchaseDao.clearComparisonItems()
                purchaseDao.clearComparisons()
                purchaseDao.clearGoals()
                purchaseDao.clearHistory()
                purchaseDao.clearPriceRecords()
                purchaseDao.clearItems()
                purchaseDao.clearCatalogs()

                val purchaseCatalogIds = mutableMapOf<String, Long>()
                ok.payload.purchaseCatalogs.forEach { catalog ->
                    val id = purchaseDao.insertCatalog(
                        com.sk.app.data.db.entity.PurchaseCatalogEntity(
                            title = catalog.title,
                            iconKey = catalog.iconKey,
                            colorArgb = catalog.colorArgb,
                            position = catalog.position,
                            isBuiltIn = catalog.isBuiltIn,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    purchaseCatalogIds[catalog.title] = id
                }

                val purchaseItemIds = mutableMapOf<String, Long>()
                ok.payload.purchaseItems.forEach { item ->
                    val id = purchaseDao.insertItem(
                        com.sk.app.data.db.entity.PurchaseItemEntity(
                            title = item.title,
                            shopName = item.shopName,
                            marketplace = item.marketplace,
                            url = item.url,
                            normalizedUrl = item.normalizedUrl,
                            sku = item.sku,
                            priceAmount = item.price?.toBigDecimalOrNull(),
                            priceCurrency = item.priceCurrency,
                            discountAmount = item.discountPrice?.toBigDecimalOrNull(),
                            cardAmount = item.cardPrice?.toBigDecimalOrNull(),
                            mainPhotoPath = item.mainPhotoFile?.let { name ->
                                photoStorage.restorePhoto(name, ok.photos[name])
                            },
                            extraPhotoPaths = item.extraPhotoFiles.mapNotNull { name ->
                                photoStorage.restorePhoto(name, ok.photos[name])
                            },
                            description = item.description,
                            characteristics = item.characteristics,
                            category = item.category,
                            manufacturer = item.manufacturer,
                            sellerName = item.sellerName,
                            rating = item.rating,
                            reviewCount = item.reviewCount,
                            warranty = item.warranty,
                            model = item.model,
                            listingStatus = item.listingStatus,
                            priceRegion = item.priceRegion,
                            condition = item.condition,
                            city = item.city,
                            sellerType = item.sellerType,
                            publishedAt = item.publishedAt,
                            delivery = item.delivery,
                            importedAt = item.importedAt,
                            lastFetchedAt = item.lastFetchedAt,
                            catalogId = item.catalogTitle?.let { title -> purchaseCatalogIds[title] },
                            status = item.status,
                            priority = item.priority,
                            plannedDate = item.plannedDate,
                            plannedBudget = item.plannedBudget?.toBigDecimalOrNull(),
                            desiredPrice = item.desiredPrice?.toBigDecimalOrNull(),
                            quantity = item.quantity,
                            comment = item.comment,
                            addedAt = item.addedAt,
                            isFavorite = item.isFavorite,
                            pros = item.pros,
                            cons = item.cons,
                            recommendationReason = item.recommendationReason,
                            source = item.source
                        )
                    )
                    purchaseItemIds[item.title] = id
                    item.priceRecords.forEach { record ->
                        purchaseDao.insertPriceRecord(
                            com.sk.app.data.db.entity.PurchasePriceRecordEntity(
                                itemId = id,
                                amount = record.amount?.toBigDecimalOrNull(),
                                currency = record.currency,
                                recordedAt = record.recordedAt,
                                kind = record.kind
                            )
                        )
                    }
                }

                val purchaseGoalIds = mutableMapOf<String, Long>()
                ok.payload.purchaseGoals.forEach { goal ->
                    val id = purchaseDao.insertGoal(
                        com.sk.app.data.db.entity.PurchaseGoalEntity(
                            title = goal.title,
                            budget = goal.budget?.toBigDecimalOrNull(),
                            currency = goal.currency,
                            note = goal.note,
                            createdAt = goal.createdAt,
                            closedAt = goal.closedAt,
                            winnerItemId = goal.winnerItemTitle?.let { title -> purchaseItemIds[title] }
                        )
                    )
                    purchaseGoalIds[goal.title] = id
                }

                ok.payload.purchaseComparisons.forEach { comparison ->
                    val id = purchaseDao.insertComparison(
                        com.sk.app.data.db.entity.PurchaseComparisonEntity(
                            title = comparison.title,
                            goalId = comparison.goalTitle?.let { title -> purchaseGoalIds[title] },
                            winnerItemId = comparison.winnerItemTitle?.let { title -> purchaseItemIds[title] },
                            createdAt = comparison.createdAt
                        )
                    )
                    comparison.itemTitles.forEach { title ->
                        purchaseItemIds[title]?.let { itemId ->
                            purchaseDao.insertComparisonItem(
                                com.sk.app.data.db.entity.PurchaseComparisonItemEntity(
                                    comparisonId = id,
                                    itemId = itemId
                                )
                            )
                        }
                    }
                }

                ok.payload.purchaseHistory.forEach { record ->
                    purchaseDao.insertHistory(
                        com.sk.app.data.db.entity.PurchaseHistoryEntity(
                            itemId = null,
                            title = record.title,
                            shopName = record.shopName,
                            actualAmount = record.actualPrice?.toBigDecimalOrNull(),
                            currency = record.currency,
                            quantity = record.quantity,
                            purchasedAt = record.purchasedAt,
                            comment = record.comment
                        )
                    )
                }

                // Настройки
                val settings = ok.payload.settings
                com.sk.app.data.settings.SettingsRepository(context).restore(
                    AppSettings(
                        themeMode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
                        recipeViewMode = runCatching { RecipeViewMode.valueOf(settings.recipeViewMode) }.getOrDefault(RecipeViewMode.CARDS),
                        sortField = runCatching { RecipeSort.valueOf(settings.sortField) }.getOrDefault(RecipeSort.NAME),
                        sortAscending = settings.sortAscending,
                        currency = settings.currency,
                        customCurrency = settings.customCurrency,
                        keepScreenOn = settings.keepScreenOn,
                        timerSound = settings.timerSound,
                        timerVibration = settings.timerVibration,
                        timerNotifications = settings.timerNotifications,
                        quickAddSmallSeconds = settings.quickAddSmallSeconds,
                        quickAddMediumSeconds = settings.quickAddMediumSeconds,
                        quickAddLargeSeconds = settings.quickAddLargeSeconds,
                        mediaViewMode = runCatching {
                            com.sk.app.data.settings.MediaViewMode.valueOf(settings.mediaViewMode)
                        }.getOrDefault(com.sk.app.data.settings.MediaViewMode.GRID),
                        mediaSort = runCatching {
                            com.sk.app.domain.MediaSort.valueOf(settings.mediaSort)
                        }.getOrDefault(com.sk.app.domain.MediaSort.NAME),
                        mediaSortAscending = settings.mediaSortAscending,
                        purchaseViewMode = runCatching {
                            com.sk.app.data.settings.PurchaseViewMode.valueOf(settings.purchaseViewMode)
                        }.getOrDefault(com.sk.app.data.settings.PurchaseViewMode.CARDS),
                        purchaseCurrency = settings.purchaseCurrency
                    )
                )

                // Раздел «Финансы»: кошелёк, журнал операций, справочники,
                // обязательные платежи и планы бюджета.
                com.sk.app.data.repo.FinanceTransfer(db).restore(ok.payload.finance)
            }
            // Инварианты каталогов: системные каталоги на месте,
            // рецепт без каталога не остаётся, «избранное» согласовано с флагом.
            catalogs.bootstrapCatalogs()
            BackupResult.Success("Резервная копия восстановлена.")
        } catch (e: Exception) {
            BackupResult.Failure("Не удалось восстановить данные: ${e.message ?: "неизвестная ошибка"}. Текущие данные не изменены.")
        }
    }

    /** Размер базы данных в байтах. */
    fun databaseSize(): Long = try {
        context.getDatabasePath("sk.db").length()
    } catch (_: Exception) {
        0L
    }

    /** Экспорт в файл, выбранный пользователем через системный диалог (Storage Access Framework). */
    suspend fun exportToUri(uri: android.net.Uri): BackupResult {
        return try {
            val temp = File(context.cacheDir, "export_${System.currentTimeMillis()}.skbackup")
            val result = exportTo(temp)
            if (result is BackupResult.Success) {
                val stream = context.contentResolver.openOutputStream(uri)
                if (stream == null) {
                    return BackupResult.Failure("Не удалось открыть выбранный файл для записи.")
                }
                stream.use { output -> temp.inputStream().use { it.copyTo(output) } }
            }
            result
        } catch (e: Exception) {
            BackupResult.Failure("Не удалось сохранить резервную копию: ${e.message ?: "ошибка записи"}")
        }
    }

    /** Импорт из файла, выбранного пользователем через системный диалог. */
    suspend fun importFromUri(uri: android.net.Uri): BackupResult {
        return try {
            val temp = File(context.cacheDir, "import_${System.currentTimeMillis()}.skbackup")
            val stream = context.contentResolver.openInputStream(uri)
            if (stream == null) {
                return BackupResult.Failure("Не удалось прочитать выбранный файл.")
            }
            stream.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
            importFrom(temp)
        } catch (e: Exception) {
            BackupResult.Failure("Не удалось прочитать резервную копию: ${e.message ?: "ошибка чтения"}")
        }
    }
}

private fun String.toBigDecimalOrNull(): BigDecimal? = runCatching { BigDecimal(this) }.getOrNull()
private fun String.toBigDecimalOrZero(): BigDecimal = runCatching { BigDecimal(this) }.getOrDefault(BigDecimal.ZERO)

