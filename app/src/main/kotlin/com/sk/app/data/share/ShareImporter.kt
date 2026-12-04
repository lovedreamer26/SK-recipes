package com.sk.app.data.share

import com.sk.app.data.PhotoStorage
import com.sk.app.data.catalog.CatalogTransfer
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.data.repo.IngredientInput
import com.sk.app.data.repo.ProductInput
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeInput
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.data.repo.StepInput
import com.sk.app.data.repo.TimerInput
import com.sk.app.domain.ProductMatcher
import com.sk.app.domain.Units
import java.math.BigDecimal
import java.util.Base64

/** Итог импорта сообщения. */
data class ShareImportResult(
    val kind: String,
    val title: String,
    /** Идентификатор созданного списка покупок. */
    val shoppingListId: Long? = null,
    /** Идентификаторы созданных рецептов. */
    val recipeIds: List<Long> = emptyList(),
    val itemsAdded: Int = 0,
    val productsUpdated: Int = 0,
    val productsCreated: Int = 0,
    val error: String? = null
) {
    val isSuccess: Boolean get() = error == null
}

/**
 * Импорт сообщения, полученного от другого пользователя.
 *
 * Чужие данные не затирают пользовательские: цены обновляются только у
 * уже известных продуктов и только по совпадению названия, а собственный
 * снимок рецепта не перезаписывается.
 */
class ShareImporter(
    private val db: SkDatabase,
    private val shopping: ShoppingRepository,
    private val recipes: RecipeRepository,
    private val products: ProductRepository,
    private val catalogs: CatalogRepository,
    private val transfer: CatalogTransfer,
    private val photoStorage: PhotoStorage
) {

    /** Импортирует пакет из сообщения. */
    suspend fun import(packet: SharePacket): ShareImportResult = try {
        when (packet.kindValue) {
            ShareKind.SHOPPING -> importShopping(packet)
            ShareKind.RECIPE -> importRecipes(packet)
            ShareKind.PRICES -> importPrices(packet)
            null -> ShareImportResult(
                kind = packet.kind,
                title = packet.title,
                error = "Неизвестный тип содержимого: «${packet.kind}»"
            )
        }
    } catch (e: Exception) {
        ShareImportResult(
            kind = packet.kind,
            title = packet.title,
            error = e.message ?: "Не удалось импортировать сообщение"
        )
    }

    // ------------------------------------------------------------ список покупок

    private suspend fun importShopping(packet: SharePacket): ShareImportResult {
        val source = packet.shopping
            ?: return ShareImportResult(
                kind = packet.kind,
                title = packet.title,
                error = "В сообщении нет списка покупок"
            )
        val baseName = source.name.ifBlank { packet.title }.ifBlank { "Список покупок" }
        val listId = shopping.createList(uniqueListName(baseName))

        val items = source.items.map { item ->
            ShoppingListItemEntity(
                listId = listId,
                productId = findProductId(item.name),
                name = item.name.trim(),
                quantityNeeded = ShareCodec.parseQuantity(item.quantity) ?: BigDecimal.ZERO,
                unit = if (Units.isValid(item.unit)) item.unit else "g",
                packQuantity = ShareCodec.parseQuantity(item.packQuantity),
                packUnit = item.packUnit,
                packPrice = ShareCodec.parseQuantity(item.packPrice),
                atHomeQuantity = ShareCodec.parseQuantity(item.atHome) ?: BigDecimal.ZERO,
                isBought = item.bought,
                actualPrice = ShareCodec.parseQuantity(item.actualPrice),
                note = item.note,
                sortOrder = 0,
                categoryId = null
            )
        }
        shopping.addImportedItems(listId, items)

        // Рецепты, из которых собран список: привязываем те, что уже есть.
        val localRecipes = recipes.allRecipes()
        source.recipes.forEach { link ->
            val match = localRecipes.firstOrNull { it.recipe.name.equals(link.name, ignoreCase = true) }
            if (match != null) {
                shopping.linkRecipe(listId, match.recipe.id, link.servings.coerceAtLeast(1))
            }
        }

        return ShareImportResult(
            kind = packet.kind,
            title = baseName,
            shoppingListId = listId,
            itemsAdded = items.size
        )
    }

    /** Имя списка, которого ещё нет: копии не сливаются. */
    private suspend fun uniqueListName(baseName: String): String {
        val existing = shopping.observeListsOnce().map { it.name.trim().lowercase() }
        if (baseName.lowercase() !in existing) return baseName
        var index = 2
        while ("$baseName ($index)".lowercase() in existing) index++
        return "$baseName ($index)"
    }

    // ------------------------------------------------------------------ рецепты

    private suspend fun importRecipes(packet: SharePacket): ShareImportResult {
        if (packet.recipes.isEmpty()) {
            return ShareImportResult(
                kind = packet.kind,
                title = packet.title,
                error = "В сообщении нет рецептов"
            )
        }
        val ids = mutableListOf<Long>()
        packet.recipes.forEach { shared ->
            val id = importRecipe(shared)
            if (id != null) ids.add(id)
        }
        if (ids.isEmpty()) {
            return ShareImportResult(
                kind = packet.kind,
                title = packet.title,
                error = "Не удалось сохранить рецепт"
            )
        }
        return ShareImportResult(
            kind = packet.kind,
            title = packet.title.ifBlank { ids.size.toString() },
            recipeIds = ids
        )
    }

    private suspend fun importRecipe(shared: ShareRecipe): Long? {
        val ingredientInputs = mutableListOf<IngredientInput>()
        shared.ingredients.forEach { item ->
            val quantity = ShareCodec.parseQuantity(item.quantity) ?: BigDecimal.ZERO
            val unit = if (Units.isValid(item.unit)) item.unit else "g"
            val productId = when (val match = transfer.matchProduct(item.name, unit)) {
                is com.sk.app.data.catalog.IngredientMatch.Linked -> match.productId
                is com.sk.app.data.catalog.IngredientMatch.Created -> match.productId
                else -> null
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

        val stepInputs = shared.steps.mapIndexed { index, step ->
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

        val categoryId = shared.category?.let { name ->
            recipes.categories().firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
        }

        val photoPath = shared.photo?.let { encoded ->
            decodePhoto(encoded)?.let { bytes ->
                photoStorage.saveBytes("shared_recipe", bytes, ".webp")
            }
        }

        return recipes.saveRecipe(
            RecipeInput(
                name = shared.name,
                description = shared.description,
                categoryId = categoryId,
                photoPath = photoPath,
                tags = shared.tags,
                difficulty = shared.difficulty,
                prepTimeMinutes = shared.prepMinutes,
                cookTimeMinutes = shared.cookMinutes,
                baseServings = shared.servings.coerceAtLeast(1),
                tips = shared.tips,
                notes = shared.notes,
                ingredients = ingredientInputs,
                steps = stepInputs
            )
        )
    }

    /** Фотография из сообщения: принимается только изображение. */
    private fun decodePhoto(encoded: String): ByteArray? = try {
        val bytes = Base64.getDecoder().decode(encoded.filterNot { it.isWhitespace() })
        if (bytes.size in 12..MAX_PHOTO_BYTES && looksLikeImage(bytes)) bytes else null
    } catch (_: Exception) {
        null
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        val webp = bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        val jpeg = bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val png = bytes.size >= 4 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        return webp || jpeg || png
    }

    // -------------------------------------------------------------------- цены

    private suspend fun importPrices(packet: SharePacket): ShareImportResult {
        var updated = 0
        var created = 0
        packet.prices.forEach { price ->
            val amount = ShareCodec.parseQuantity(price.packPrice) ?: return@forEach
            val currency = price.currency.ifBlank { "RUB" }
            val existing = findProductId(price.name)
            if (existing != null) {
                products.updatePrice(existing, amount, currency)
                price.store?.takeIf { it.isNotBlank() }?.let { products.setStoreIfEmpty(existing, it) }
                updated++
            } else {
                val packQuantity = ShareCodec.parseQuantity(price.packQuantity) ?: BigDecimal.ONE
                products.saveProduct(
                    ProductInput(
                        name = price.name,
                        manufacturer = price.manufacturer,
                        store = price.store,
                        packQuantity = if (packQuantity.signum() > 0) packQuantity else BigDecimal.ONE,
                        packUnit = if (Units.isValid(price.packUnit)) price.packUnit else "g",
                        packPrice = amount,
                        currency = currency
                    )
                )
                created++
            }
        }
        return ShareImportResult(
            kind = packet.kind,
            title = packet.title.ifBlank { "Цены на продукты" },
            productsUpdated = updated,
            productsCreated = created
        )
    }

    /**
     * Продукт с точно таким же названием или синонимом.
     *
     * Неоднозначное совпадение не подходит: чужая цена не должна вставать
     * на неверный продукт.
     */
    private suspend fun findProductId(name: String): Long? {
        val needle = ProductMatcher.normalize(name)
        if (needle.isBlank()) return null
        val candidates = products.loadCandidates()
        val exact = candidates.filter { candidate ->
            ProductMatcher.normalize(candidate.name) == needle ||
                candidate.aliases.any { ProductMatcher.normalize(it) == needle }
        }
        return exact.singleOrNull()?.id
    }

    private companion object {
        /** Предел размера фотографии в сообщении. */
        const val MAX_PHOTO_BYTES = 2L * 1024 * 1024
    }
}
