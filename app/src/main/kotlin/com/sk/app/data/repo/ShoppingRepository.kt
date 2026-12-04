package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.db.entity.ShoppingListRecipeEntity
import com.sk.app.domain.CostCalculator
import com.sk.app.domain.MergeItem
import com.sk.app.domain.ProductPricing
import com.sk.app.domain.ShoppingMerger
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

/** Сводка по списку покупок. */
data class ShoppingSummary(
    val expectedTotal: BigDecimal,
    val actualTotal: BigDecimal,
    val expectedRemaining: BigDecimal,
    val difference: BigDecimal,
    val boughtCount: Int,
    val remainingCount: Int,
    val totalCount: Int
)

class ShoppingRepository(private val db: SkDatabase) {

    private val dao = db.shoppingDao()
    private val recipeDao = db.recipeDao()
    private val productDao = db.productDao()

    fun observeLists() = dao.observeLists()

    /** Список покупок на данный момент — для проверки имён при импорте. */
    suspend fun observeListsOnce() = dao.getAllLists()

    fun observeList(id: Long) = dao.observeList(id)

    fun observeItems(listId: Long) = dao.observeItems(listId)

    fun observeListRecipes(listId: Long) = dao.observeListRecipes(listId)

    suspend fun getList(id: Long) = dao.getList(id)

    suspend fun itemsOf(listId: Long) = dao.itemsOf(listId)

    /** Рецепты, из которых собран список. */
    suspend fun listRecipesOf(listId: Long) = dao.listRecipesOf(listId)

    /** Готовые позиции списка — при импорте чужого списка покупок. */
    suspend fun addImportedItems(listId: Long, items: List<ShoppingListItemEntity>) {
        if (items.isEmpty()) return
        dao.insertItems(items)
    }

    /** Привязка рецепта к списку покупок. */
    suspend fun linkRecipe(listId: Long, recipeId: Long, servings: Int) {
        val existing = dao.listRecipesOf(listId).firstOrNull { it.recipeId == recipeId }
        if (existing == null) {
            dao.insertListRecipes(
                listOf(
                    ShoppingListRecipeEntity(
                        listId = listId,
                        recipeId = recipeId,
                        servings = servings.coerceAtLeast(1)
                    )
                )
            )
        }
    }

    /** Название категории продукта — для передачи в другие приложения. */
    suspend fun categoryName(categoryId: Long?): String? {
        if (categoryId == null) return null
        return productDao.productCategories().firstOrNull { it.id == categoryId }?.name
    }

    suspend fun countLists() = dao.countLists()

    suspend fun createList(name: String): Long =
        dao.insertList(
            ShoppingListEntity(
                name = name.trim().ifEmpty { "Список покупок" },
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

    suspend fun renameList(id: Long, name: String) {
        val list = dao.getList(id) ?: return
        dao.updateList(list.copy(name = name.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateList(list: ShoppingListEntity) =
        dao.updateList(list.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteList(id: Long) = dao.deleteList(id)

    suspend fun duplicateList(id: Long): Long? {
        val source = dao.getList(id) ?: return null
        val items = dao.itemsOf(id)
        val newId = dao.insertList(
            source.copy(
                id = 0,
                name = "${source.name} (копия)",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                isArchived = false,
                isCompleted = false
            )
        )
        val newItems = items.map {
            it.copy(id = 0, listId = newId, isBought = false, actualPrice = null)
        }
        if (newItems.isNotEmpty()) dao.insertItems(newItems)
        return newId
    }

    /** Добавление ингредиентов рецепта в список с учётом выбранного числа порций. */
    suspend fun addRecipeToList(listId: Long, recipeId: Long, servings: Int) = db.withTransaction {
        val recipe = recipeDao.getById(recipeId) ?: return@withTransaction
        val products = productDao.getAll().associateBy { it.product.id }
        val scale = CostCalculator.scaleFactor(recipe.recipe.baseServings.coerceAtLeast(1), servings.coerceAtLeast(1))

        val incoming = recipe.ingredients.map { ing ->
            val product = ing.productId?.let { products[it] }?.product
            MergeItem(
                productId = ing.productId,
                name = ing.name,
                quantity = ing.quantity.multiply(scale).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros(),
                unit = ing.unit,
                packQuantity = product?.packQuantity,
                packUnit = product?.packUnit,
                packPrice = product?.packPrice
            )
        }

        val current = dao.itemsOf(listId).map {
            MergeItem(
                productId = it.productId,
                name = it.name,
                quantity = it.quantityNeeded,
                unit = it.unit,
                packQuantity = it.packQuantity,
                packUnit = it.packUnit,
                packPrice = it.packPrice
            )
        }

        val merged = ShoppingMerger.merge(current, incoming)
        val currentItems = dao.itemsOf(listId).associateBy { it.id }
        val mergedEntities = merged.map { item ->
            val existing = currentItems.values.firstOrNull {
                ShoppingMerger.canMerge(
                    MergeItem(it.productId, it.name, it.quantityNeeded, it.unit, it.packQuantity, it.packUnit, it.packPrice),
                    item
                )
            }
            ShoppingListItemEntity(
                id = existing?.id ?: 0,
                listId = listId,
                productId = item.productId ?: existing?.productId,
                name = item.name,
                quantityNeeded = item.quantity,
                unit = item.unit,
                packQuantity = item.packQuantity ?: existing?.packQuantity,
                packUnit = item.packUnit ?: existing?.packUnit,
                packPrice = item.packPrice ?: existing?.packPrice,
                atHomeQuantity = existing?.atHomeQuantity ?: BigDecimal.ZERO,
                isBought = existing?.isBought ?: false,
                actualPrice = existing?.actualPrice,
                note = existing?.note ?: "",
                sortOrder = existing?.sortOrder ?: 0,
                categoryId = existing?.categoryId
            )
        }
        dao.deleteItems(listId)
        dao.insertItems(mergedEntities)

        val links = dao.listRecipesOf(listId)
        val already = links.firstOrNull { it.recipeId == recipeId }
        if (already == null) {
            dao.insertListRecipes(
                listOf(ShoppingListRecipeEntity(listId = listId, recipeId = recipeId, servings = servings))
            )
        } else {
            dao.insertListRecipes(
                listOf(ShoppingListRecipeEntity(id = already.id, listId = listId, recipeId = recipeId, servings = servings))
            )
        }
    }

    /** Произвольная позиция списка. */
    suspend fun addManualItem(listId: Long, name: String, quantity: BigDecimal, unit: String) {
        val item = ShoppingListItemEntity(
            listId = listId,
            name = name.trim(),
            quantityNeeded = quantity,
            unit = unit
        )
        dao.insertItem(item)
    }

    suspend fun updateItem(item: ShoppingListItemEntity) = dao.updateItem(item)

    suspend fun deleteItem(id: Long) = dao.deleteItem(id)

    suspend fun setBought(id: Long, bought: Boolean) = dao.setBought(id, bought)

    suspend fun setAtHome(id: Long, quantity: BigDecimal) {
        val item = dao.itemById(id) ?: return
        dao.updateItem(item.copy(atHomeQuantity = quantity))
    }

    suspend fun setActualPrice(id: Long, price: BigDecimal?) {
        val item = dao.itemById(id) ?: return
        dao.updateItem(item.copy(actualPrice = price))
    }

    suspend fun setNote(id: Long, note: String) {
        val item = dao.itemById(id) ?: return
        dao.updateItem(item.copy(note = note))
    }

    /** Сводка по расходам списка. */
    fun observeSummary(listId: Long): Flow<ShoppingSummary> =
        combine(dao.observeItems(listId), productDao.observeAll()) { items, _ ->
            buildSummary(items)
        }

    fun buildSummary(items: List<ShoppingListItemEntity>): ShoppingSummary {
        var expected = BigDecimal.ZERO
        var actual = BigDecimal.ZERO
        var expectedRemaining = BigDecimal.ZERO
        var bought = 0
        var remaining = 0

        items.forEach { item ->
            val toBuy = ShoppingMerger.toBuy(item.quantityNeeded, item.atHomeQuantity)
            val purchase = CostCalculator.purchase(toBuy, item.unit, itemPricing(item))
            val expectedCost = purchase.expectedCost ?: BigDecimal.ZERO
            expected = expected.add(expectedCost)
            if (item.isBought) {
                bought++
                val actualCost = item.actualPrice ?: BigDecimal.ZERO
                actual = actual.add(actualCost)
            } else {
                remaining++
                expectedRemaining = expectedRemaining.add(expectedCost)
            }
        }

        return ShoppingSummary(
            expectedTotal = expected,
            actualTotal = actual,
            expectedRemaining = expectedRemaining,
            difference = actual.subtract(expected),
            boughtCount = bought,
            remainingCount = remaining,
            totalCount = items.size
        )
    }

    fun itemPricing(item: ShoppingListItemEntity): ProductPricing? {
        val packPrice = item.packPrice ?: return null
        val packQuantity = item.packQuantity ?: return null
        return ProductPricing(
            id = item.productId ?: 0,
            name = item.name,
            packQuantity = packQuantity,
            packUnit = item.packUnit ?: item.unit,
            packPrice = packPrice,
            currency = "RUB"
        )
    }

    /** Текстовый экспорт списка — для отправки через системное меню «Поделиться». */
    suspend fun exportAsText(listId: Long): String {
        val list = dao.getList(listId) ?: return ""
        val items = dao.itemsOf(listId)
        val summary = buildSummary(items)
        val sb = StringBuilder()
        sb.appendLine(list.name)
        sb.appendLine("=".repeat(list.name.length))
        sb.appendLine()
        items.forEach { item ->
            val mark = if (item.isBought) "[x]" else "[ ]"
            val toBuy = ShoppingMerger.toBuy(item.quantityNeeded, item.atHomeQuantity)
            val unitTitle = Units.title(item.unit)
            sb.appendLine("$mark ${item.name} — ${ShoppingMerger.prettyQuantity(toBuy)} $unitTitle")
            item.note.takeIf { it.isNotBlank() }?.let { sb.appendLine("     ($it)") }
        }
        sb.appendLine()
        sb.appendLine("Ожидаемые расходы: ${com.sk.app.domain.Money.format(summary.expectedTotal, "RUB")}")
        sb.appendLine("Фактически потрачено: ${com.sk.app.domain.Money.format(summary.actualTotal, "RUB")}")
        sb.appendLine("Куплено позиций: ${summary.boughtCount} из ${summary.totalCount}")
        return sb.toString()
    }
}
