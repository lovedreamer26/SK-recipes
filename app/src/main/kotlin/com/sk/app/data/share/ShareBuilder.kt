package com.sk.app.data.share

import com.sk.app.data.PhotoStorage
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository

/**
 * Сборка сообщений для передачи другим пользователям.
 *
 * В сообщение попадает только содержимое: состав списка, рецепт с
 * ингредиентами и шагами, цены на продукты. Личные заметки и служебные
 * поля приложения не передаются.
 */
class ShareBuilder(
    private val shopping: ShoppingRepository,
    private val recipes: RecipeRepository,
    private val products: ProductRepository,
    private val photoStorage: PhotoStorage
) {

    /** Список покупок целиком: позиции, отметки «куплено» и цены. */
    suspend fun shoppingList(listId: Long): SharePacket? {
        val list = shopping.getList(listId) ?: return null
        val items = shopping.itemsOf(listId)
        val links = shopping.listRecipesOf(listId)

        val sharedItems = items.map { item ->
            ShareItem(
                name = item.name,
                quantity = ShareCodec.formatQuantity(item.quantityNeeded),
                unit = item.unit,
                note = item.note,
                atHome = ShareCodec.formatQuantity(item.atHomeQuantity),
                bought = item.isBought,
                packQuantity = item.packQuantity?.let { ShareCodec.formatQuantity(it) },
                packUnit = item.packUnit,
                packPrice = item.packPrice?.let { ShareCodec.formatQuantity(it) },
                actualPrice = item.actualPrice?.let { ShareCodec.formatQuantity(it) },
                category = shopping.categoryName(item.categoryId)
            )
        }

        val sharedRecipes = links.mapNotNull { link ->
            recipes.getRecipe(link.recipeId)?.recipe?.name?.let { name ->
                ShareShoppingRecipe(name = name, servings = link.servings)
            }
        }

        return SharePacket(
            kind = ShareFormat.KIND_SHOPPING,
            title = list.name,
            createdAt = System.currentTimeMillis(),
            shopping = ShareShopping(
                name = list.name,
                items = sharedItems,
                recipes = sharedRecipes
            )
        )
    }

    /**
     * Рецепт: состав, шаги, таймеры и, по желанию, фотография.
     *
     * Фотография добавляется только если сообщение после кодирования
     * остаётся небольшим — иначе рецепт уходит без снимка.
     */
    suspend fun recipe(recipeId: Long, includePhoto: Boolean = true): SharePacket? {
        val withDetails = recipes.getRecipe(recipeId) ?: return null
        val recipe = withDetails.recipe

        val ingredients = withDetails.ingredients.sortedBy { it.sortOrder }
        val ingredientIds = ingredients.map { it.id }
        val indexById = ingredientIds.withIndex().associate { (index, id) -> id to index }
        val links = recipes.stepLinks(recipeId).groupBy { it.stepId }

        val steps = withDetails.steps.sortedBy { it.orderIndex }.map { step ->
            ShareStep(
                title = step.title,
                description = step.description,
                seconds = step.durationSeconds,
                ingredients = links[step.id].orEmpty().mapNotNull { indexById[it.ingredientId] },
                timers = withDetails.timers.filter { it.stepId == step.id }.map {
                    ShareTimer(name = it.name, seconds = it.durationSeconds)
                }
            )
        }

        val category = recipes.categories().firstOrNull { it.id == recipe.categoryId }?.name

        val base = ShareRecipe(
            name = recipe.name,
            description = recipe.description,
            category = category,
            servings = recipe.baseServings,
            prepMinutes = recipe.prepTimeMinutes,
            cookMinutes = recipe.cookTimeMinutes,
            difficulty = recipe.difficulty,
            tags = recipe.tags,
            tips = recipe.tips,
            notes = recipe.notes,
            ingredients = ingredients.map {
                ShareIngredient(
                    name = it.name,
                    quantity = ShareCodec.formatQuantity(it.quantity),
                    unit = it.unit,
                    note = it.note,
                    optional = it.isOptional,
                    toTaste = it.isToTaste
                )
            },
            steps = steps
        )

        val packet = SharePacket(
            kind = ShareFormat.KIND_RECIPE,
            title = recipe.name,
            createdAt = System.currentTimeMillis(),
            recipes = listOf(base)
        )

        if (!includePhoto) return packet

        val photo = SharePhoto.thumbnailBase64(recipe.photoPath) ?: return packet
        val withPhoto = packet.copy(
            recipes = listOf(base.copy(photo = photo))
        )
        // Снимок отправляется, только если сообщение остаётся небольшим.
        return if (ShareCodec.encode(withPhoto).length <= ShareFormat.MAX_TEXT_LENGTH) {
            withPhoto
        } else {
            packet
        }
    }

    /** Цены на выбранные продукты. */
    suspend fun prices(productIds: List<Long>): SharePacket? {
        val entries = productIds.mapNotNull { id ->
            val product = products.getProduct(id)?.product ?: return@mapNotNull null
            SharePrice(
                name = product.name,
                manufacturer = product.manufacturer,
                store = product.store,
                packQuantity = ShareCodec.formatQuantity(product.packQuantity),
                packUnit = product.packUnit,
                packPrice = product.packPrice?.let { ShareCodec.formatQuantity(it) },
                currency = product.currency
            )
        }
        if (entries.isEmpty()) return null
        return SharePacket(
            kind = ShareFormat.KIND_PRICES,
            title = "Цены на продукты",
            createdAt = System.currentTimeMillis(),
            prices = entries
        )
    }

    /** Цены на все продукты, у которых цена известна. */
    suspend fun allPrices(): SharePacket? {
        val withPrice = products.allProducts()
            .map { it.product }
            .filter { it.packPrice != null }
            .map { it.id }
        if (withPrice.isEmpty()) return null
        return prices(withPrice)
    }
}
