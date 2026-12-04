package com.sk.app.data.catalog

import androidx.room.withTransaction
import com.sk.app.BuildConfig
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.data.repo.IngredientInput
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeInput
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.StepInput
import com.sk.app.data.repo.TimerInput
import com.sk.app.domain.CatalogIds
import com.sk.app.domain.CatalogType
import com.sk.app.domain.ProductMatcher
import com.sk.app.domain.Units
import java.math.BigDecimal

/** Как ингредиент удалось сопоставить с продуктом. */
sealed interface IngredientMatch {
    /** Найден единственный подходящий продукт — ингредиент привязан к нему. */
    data class Linked(val productId: Long) : IngredientMatch

    /** Продукт создан: в базе его не было. */
    data class Created(val productId: Long) : IngredientMatch

    /** Совпадений несколько: автоматическое объединение не выполняется. */
    data object Ambiguous : IngredientMatch

    /** Продукт есть, но единицы измерения несовместимы. */
    data object Incompatible : IngredientMatch
}

/** Итог импорта каталога. */
data class CatalogImportResult(
    val catalogId: String,
    val catalogName: String,
    val recipesAdded: Int = 0,
    val recipesUpdated: Int = 0,
    val recipesSkipped: Int = 0,
    val productsCreated: Int = 0,
    val productsLinked: Int = 0,
    val ambiguousProducts: Int = 0,
    val photosRestored: Int = 0,
    /** Сколько рецептов получили фотографию из сборника при повторном импорте. */
    val photosAttached: Int = 0,
    val isRepeatImport: Boolean = false,
    val error: String? = null
) {
    val isSuccess: Boolean get() = error == null
}

/** Предпросмотр каталога перед импортом. */
data class CatalogPreview(
    val name: String,
    val description: String,
    val recipeCount: Int,
    val coverPhoto: ByteArray?,
    val recipeNames: List<String>,
    /** Названия рецептов, которые уже есть в приложении (по постоянному идентификатору). */
    val duplicates: List<String>,
    val version: Int,
    val format: String
)

/**
 * Импорт и экспорт каталогов.
 *
 * Один и тот же код обслуживает и файлы пользователя, и встроенную библиотеку
 * готовых сборников. Повторный импорт не создаёт дублей: рецепты опознаются
 * по постоянному идентификатору, пользовательские правки и цены не перезаписываются.
 */
class CatalogTransfer(
    private val db: SkDatabase,
    private val catalogs: CatalogRepository,
    private val recipes: RecipeRepository,
    private val products: ProductRepository,
    private val photoStorage: PhotoStorage
) {

    // ------------------------------------------------------------- предпросмотр

    /** Готовит предпросмотр каталога: что именно будет импортировано. */
    suspend fun preview(content: CatalogArchiveContent): CatalogPreview {
        val existing = content.recipes.mapNotNull { archive ->
            if (catalogs.recipeIdByExternalId(archive.id) != null) archive.name else null
        }
        return CatalogPreview(
            name = content.catalog.name,
            description = content.catalog.description,
            recipeCount = content.recipes.size,
            coverPhoto = content.catalog.cover?.let { content.photos[it] },
            recipeNames = content.recipes.map { it.name },
            duplicates = existing,
            version = content.manifest.version,
            format = content.manifest.format
        )
    }

    // ------------------------------------------------------------------ импорт

    /**
     * Импортирует каталог.
     *
     * @param content разобранное содержимое архива;
     * @param targetCatalogId существующий каталог, в который всё кладётся;
     *        если не задан, каталог создаётся (или обновляется при повторном импорте).
     */
    suspend fun importCatalog(
        content: CatalogArchiveContent,
        targetCatalogId: String? = null
    ): CatalogImportResult {
        val sourceId = content.catalog.sourceCatalogId ?: content.catalog.id
        val existingCatalog = catalogs.allCatalogs()
            .firstOrNull { it.sourceCatalogId == sourceId && it.id != CatalogIds.FAVORITES }
        val isRepeat = existingCatalog != null

        var catalogId = targetCatalogId ?: existingCatalog?.id.orEmpty()
        var added = 0
        var skipped = 0
        val counts = ImportCounts()
        val photoPaths = HashMap<String, String>()

        try {
            // ---- фотографии: сначала на диск, потом в базу
            content.photos.forEach { (path, bytes) ->
                val prefix = "catalog_photo_${path.substringAfterLast('/').substringBeforeLast('.')}"
                val extension = ".${path.substringAfterLast('.').lowercase()}"
                val saved = photoStorage.saveBytes(prefix, bytes, extension)
                if (saved != null) {
                    photoPaths[path] = saved
                    counts.photos++
                }
            }

            db.withTransaction {
                val id = when {
                    targetCatalogId != null -> targetCatalogId
                    existingCatalog != null -> existingCatalog.id
                    else -> catalogs.createCatalog(
                        name = content.catalog.name,
                        description = content.catalog.description,
                        coverPath = content.catalog.cover?.let { photoPaths[it] },
                        type = CatalogType.IMPORTED,
                        sourceCatalogId = sourceId,
                        sourceVersion = content.catalog.sourceVersion
                    )
                }
                catalogId = id

                val current = catalogs.catalogById(id)
                if (current != null) {
                    catalogs.updateCatalog(
                        current.copy(
                            name = content.catalog.name,
                            description = content.catalog.description,
                            coverPath = content.catalog.cover?.let { photoPaths[it] } ?: current.coverPath,
                            sourceCatalogId = sourceId,
                            sourceVersion = content.catalog.sourceVersion
                        )
                    )
                }

                content.recipes.forEach { archive ->
                    val knownRecipeId = catalogs.recipeIdByExternalId(archive.id)
                    if (knownRecipeId != null) {
                        // Рецепт уже есть: пользовательские правки сохраняются,
                        // восстанавливается только связь с каталогом.
                        catalogs.addRecipes(id, listOf(knownRecipeId))
                        // Фотография из сборника дописывается, только если её ещё нет:
                        // собственный снимок пользователя не перезаписывается.
                        val photo = archive.photo?.let { photoPaths[it] }
                        if (photo != null && catalogs.setRecipePhotoIfEmpty(knownRecipeId, photo)) {
                            counts.photosAttached++
                        }
                        skipped++
                        return@forEach
                    }
                    createRecipe(archive, id, photoPaths[archive.photo], counts)
                    added++
                }
            }
        } catch (e: Exception) {
            return CatalogImportResult(
                catalogId = catalogId,
                catalogName = content.catalog.name,
                error = e.message ?: "Не удалось импортировать каталог"
            )
        }

        return CatalogImportResult(
            catalogId = catalogId,
            catalogName = content.catalog.name,
            recipesAdded = added,
            recipesUpdated = 0,
            recipesSkipped = skipped,
            productsCreated = counts.productsCreated,
            productsLinked = counts.productsLinked,
            ambiguousProducts = counts.ambiguous,
            photosRestored = counts.photos,
            photosAttached = counts.photosAttached,
            isRepeatImport = isRepeat
        )
    }

    /** Счётчики импорта — собираются по ходу дела. */
    private class ImportCounts {
        var productsCreated: Int = 0
        var productsLinked: Int = 0
        var ambiguous: Int = 0
        var photos: Int = 0
        var photosAttached: Int = 0
    }

    /** Создаёт рецепт из архива: продукты подбираются, цены пользователя не страдают. */
    private suspend fun createRecipe(
        archive: ArchiveRecipe,
        catalogId: String,
        photoPath: String?,
        counts: ImportCounts
    ): Long? {
        val ingredientInputs = mutableListOf<IngredientInput>()
        archive.ingredients.forEach { item ->
            val quantity = CatalogArchiveCodec.parseQuantity(item.quantity) ?: BigDecimal.ZERO
            val unit = if (Units.isValid(item.unit)) item.unit else "g"
            val match = matchProduct(item.name, unit)
            val productId = when (match) {
                is IngredientMatch.Linked -> {
                    counts.productsLinked++
                    match.productId
                }
                is IngredientMatch.Created -> {
                    counts.productsCreated++
                    match.productId
                }
                IngredientMatch.Ambiguous -> {
                    counts.ambiguous++
                    null
                }
                IngredientMatch.Incompatible -> null
            }
            ingredientInputs += IngredientInput(
                id = -1L,
                name = item.name,
                quantity = quantity,
                unit = unit,
                note = item.note,
                isOptional = item.optional,
                isToTaste = item.toTaste,
                productId = productId
            )
        }

        val stepInputs = archive.steps.mapIndexed { index, step ->
            StepInput(
                id = -(index + 1).toLong(),
                orderIndex = index,
                title = step.title,
                description = step.description,
                durationSeconds = step.seconds,
                ingredientIds = step.ingredients.mapNotNull { idx ->
                    idx.takeIf { it in ingredientInputs.indices }?.let { -(it + 1).toLong() }
                },
                timers = step.timers.map {
                    TimerInput(id = -1L, name = it.name, durationSeconds = it.seconds)
                }
            )
        }

        val categoryId = archive.category?.let { name ->
            recipes.categories().firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
        }

        val recipeId = recipes.saveRecipe(
            RecipeInput(
                name = archive.name,
                description = archive.description,
                categoryId = categoryId,
                photoPath = photoPath,
                tags = archive.tags,
                difficulty = archive.difficulty,
                prepTimeMinutes = archive.prepMinutes,
                cookTimeMinutes = archive.cookMinutes,
                baseServings = archive.servings,
                tips = archive.tips,
                notes = archive.notes,
                ingredients = ingredientInputs,
                steps = stepInputs,
                catalogIds = listOf(catalogId)
            )
        )

        // Постоянный идентификатор — по нему повторный импорт узнаёт рецепт.
        catalogs.bindExternalId(recipeId, archive.id, archive.id)
        return recipeId
    }

    /**
     * Подбор продукта для ингредиента.
     *
     * Применяется только однозначное совпадение по нормализованному названию
     * или известному синониму: разные продукты не объединяются, а цены и
     * параметры упаковок существующих продуктов не перезаписываются.
     */
    suspend fun matchProduct(ingredientName: String, unit: String): IngredientMatch {
        val candidates = products.loadCandidates()
        if (candidates.isEmpty()) return createProduct(ingredientName, unit)

        val needle = ProductMatcher.normalize(ingredientName)
        if (needle.isBlank()) return IngredientMatch.Ambiguous

        val exact = candidates.filter { candidate ->
            ProductMatcher.normalize(candidate.name) == needle ||
                candidate.aliases.any { ProductMatcher.normalize(it) == needle }
        }
        if (exact.size > 1) return IngredientMatch.Ambiguous
        if (exact.size == 1) {
            val product = exact.first()
            if (!unitsCompatible(unit, product.packUnit)) return IngredientMatch.Incompatible
            return IngredientMatch.Linked(product.id)
        }
        return createProduct(ingredientName, unit)
    }

    /** Единицы измерения должны принадлежать одному семейству. */
    private fun unitsCompatible(ingredientUnit: String, productUnit: String): Boolean {
        val from = Units.byCode(ingredientUnit) ?: return false
        val to = Units.byCode(productUnit) ?: return false
        if (from.family == com.sk.app.domain.UnitFamily.TASTE) return false
        return from.family == to.family
    }

    /** Создаёт отсутствующий продукт: без вымышленной цены. */
    private suspend fun createProduct(name: String, unit: String): IngredientMatch {
        val code = if (Units.isValid(unit)) unit else "g"
        val packUnit = Units.byCode(code)?.code ?: "g"
        val id = db.productDao().insertProduct(
            ProductEntity(
                name = name.trim(),
                packQuantity = BigDecimal.ONE,
                packUnit = packUnit,
                packPrice = null
            )
        )
        return IngredientMatch.Created(id)
    }

    // ------------------------------------------------------------------ экспорт

    /** Собирает содержимое архива для каталога. */
    suspend fun exportCatalog(catalogId: String): CatalogArchiveContent? {
        val catalog = catalogs.catalogById(catalogId) ?: return null
        val recipeList = catalogs.recipesInCatalog(catalogId)
        val now = System.currentTimeMillis()

        val archiveRecipes = mutableListOf<ArchiveRecipe>()
        val photos = LinkedHashMap<String, ByteArray>()

        recipeList.forEach { withDetails ->
            val recipe = withDetails.recipe
            val externalId = ensureExternalId(recipe.id, catalog.sourceCatalogId ?: catalog.id)
            val photoName = photoStorage.fileName(recipe.photoPath)
            val photoEntry = photoName?.let { "photos/recipe_${recipe.id}.webp" }
            val photoBytes = photoStorage.readBytes(recipe.photoPath)
            if (photoEntry != null && photoBytes != null) {
                photos[photoEntry] = photoBytes
            }

            val ingredientIds = withDetails.ingredients.sortedBy { it.sortOrder }.map { it.id }
            val indexById = ingredientIds.withIndex().associate { (index, id) -> id to index }

            val steps = withDetails.steps.sortedBy { it.orderIndex }.map { step ->
                ArchiveStep(
                    title = step.title,
                    description = step.description,
                    seconds = step.durationSeconds,
                    ingredients = emptyList(),
                    timers = withDetails.timers.filter { it.stepId == step.id }.map {
                        ArchiveTimer(name = it.name, seconds = it.durationSeconds)
                    }
                )
            }
            // связи шаг ↔ ингредиент
            val links = db.recipeDao().stepLinks(recipe.id).groupBy { it.stepId }
            val stepsWithLinks = steps.mapIndexed { index, step ->
                val stepRow = withDetails.steps.sortedBy { it.orderIndex }.getOrNull(index)
                val indices = stepRow?.let { row ->
                    links[row.id].orEmpty().mapNotNull { indexById[it.ingredientId] }
                }.orEmpty()
                step.copy(ingredients = indices)
            }

            archiveRecipes += ArchiveRecipe(
                id = externalId,
                name = recipe.name,
                description = recipe.description,
                category = recipe.categoryId?.let { id ->
                    recipes.categories().firstOrNull { it.id == id }?.name
                },
                photo = photoEntry,
                servings = recipe.baseServings,
                prepMinutes = recipe.prepTimeMinutes,
                cookMinutes = recipe.cookTimeMinutes,
                difficulty = recipe.difficulty,
                tags = recipe.tags,
                tips = recipe.tips,
                notes = recipe.notes,
                ingredients = withDetails.ingredients.sortedBy { it.sortOrder }.map {
                    ArchiveIngredient(
                        name = it.name,
                        quantity = it.quantity.toPlainString(),
                        unit = it.unit,
                        note = it.note,
                        optional = it.isOptional,
                        toTaste = it.isToTaste
                    )
                },
                steps = stepsWithLinks
            )
        }

        val coverName = photoStorage.fileName(catalog.coverPath)
        val coverEntry = coverName?.let { "photos/cover_$catalogId.webp" }
        val coverBytes = photoStorage.readBytes(catalog.coverPath)
        if (coverEntry != null && coverBytes != null) {
            photos[coverEntry] = coverBytes
        }

        val manifest = ArchiveManifest(
            name = catalog.name,
            description = catalog.description,
            recipeCount = archiveRecipes.size,
            appVersion = BuildConfig.VERSION_NAME
        )
        val archiveCatalog = ArchiveCatalog(
            id = catalog.id,
            name = catalog.name,
            description = catalog.description,
            cover = coverEntry,
            type = CatalogType.IMPORTED.code,
            sourceCatalogId = catalog.sourceCatalogId ?: catalog.id,
            sourceVersion = catalog.sourceVersion,
            createdAt = catalog.createdAt
        )

        return CatalogArchiveContent(manifest, archiveCatalog, archiveRecipes, photos)
    }

    /** Гарантирует, что у рецепта есть постоянный идентификатор, и возвращает его. */
    private suspend fun ensureExternalId(recipeId: Long, sourceId: String): String {
        val existing = db.catalogDao().externalIdOf(recipeId)
        if (existing != null) return existing.externalId
        val generated = "sk-$recipeId-${java.util.UUID.randomUUID().toString().take(8)}"
        catalogs.bindExternalId(recipeId, generated, sourceId)
        return generated
    }
}
