package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.dao.ProductWithDetails
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.db.entity.ShoppingListRecipeEntity
import com.sk.app.data.db.entity.ShoppingListSequenceEntity
import com.sk.app.domain.CostCalculator
import com.sk.app.domain.FinanceTransactionOrigin
import com.sk.app.domain.MergeItem
import com.sk.app.domain.ProductMatcher
import com.sk.app.domain.ProductPricing
import com.sk.app.domain.ShoppingMerger
import com.sk.app.domain.ShoppingUnits
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.LocalDate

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

class ShoppingRepository(
    private val db: SkDatabase,
    private val finance: FinanceRepository? = null
) {

    private val dao = db.shoppingDao()
    private val recipeDao = db.recipeDao()
    private val productDao = db.productDao()

    fun observeLists() = dao.observeLists()

    /**
     * Номер, который получит следующий список без названия.
     *
     * Учитывается и счётчик в базе, и наибольший выданный номер: номера
     * удалённых списков не выдаются заново.
     */
    fun observeNextAutoNumber(): Flow<Int> = combine(
        dao.observeListSequence(),
        dao.observeLists()
    ) { sequence, lists ->
        maxOf(
            sequence?.value ?: 0,
            lists.maxOfOrNull { it.autoNumber ?: 0 } ?: 0
        ) + 1
    }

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

    /**
     * Создание списка покупок.
     *
     * Название необязательно: если пользователь его не ввёл, список получает
     * очередной номер из монотонного счётчика («1», «2», «3»…). Номера
     * удалённых списков заново не выдаются, а сам счётчик хранится в базе и
     * не сбивается после перезапуска приложения.
     */
    suspend fun createList(name: String): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            val number = nextAutoNumber()
            dao.insertList(
                ShoppingListEntity(
                    name = number.toString(),
                    autoNumber = number,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            dao.insertList(
                ShoppingListEntity(
                    name = trimmed,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    /** Следующий номер автоназванного списка. */
    private suspend fun nextAutoNumber(): Int {
        val stored = dao.listSequence()?.value ?: 0
        val next = maxOf(stored, dao.maxAutoNumber()) + 1
        dao.upsertListSequence(ShoppingListSequenceEntity(id = 1, value = next))
        return next
    }

    /**
     * Переименование списка.
     *
     * Своё название снимает с списка автонамер; пустое название оставляет
     * прежнее автоназвание, если оно было. Если введено то же самое название,
     * что уже показывается у автосписка, номер у него сохраняется.
     */
    suspend fun renameList(id: Long, name: String) {
        val list = dao.getList(id) ?: return
        val trimmed = name.trim()
        val updated = when {
            trimmed.isEmpty() -> if (list.autoNumber != null) {
                list.copy(
                    name = list.autoNumber.toString(),
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                list
            }
            list.autoNumber != null && trimmed == list.autoNumber.toString() -> list
            else -> list.copy(
                name = trimmed,
                autoNumber = null,
                updatedAt = System.currentTimeMillis()
            )
        }
        dao.updateList(updated)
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
                autoNumber = null,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                isArchived = false,
                isCompleted = false
            )
        )
        val newItems = items.map {
            // Копия списка — это другая покупка: расход остаётся за оригиналом.
            it.copy(
                id = 0,
                listId = newId,
                isBought = false,
                actualPrice = null,
                financeTransactionId = null
            )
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
                categoryId = existing?.categoryId,
                // Ссылка на расход переживает пересборку списка.
                financeTransactionId = existing?.financeTransactionId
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

    /**
     * Правка позиции после добавления: количество и единица измерения.
     *
     * Количество и единицу можно менять и после того, как позиция появилась
     * в списке: покупку уточняют на месте.
     */
    suspend fun updateItemQuantity(id: Long, quantity: BigDecimal, unit: String) {
        val item = dao.itemById(id) ?: return
        dao.updateItem(item.copy(quantityNeeded = quantity, unit = unit))
    }

    /**
     * Произвольная позиция списка с возвратом идентификатора.
     *
     * Идентификатор нужен, чтобы связать покупку с созданным расходом
     * раздела «Финансы».
     */
    suspend fun addManualItemAndReturnId(
        listId: Long,
        name: String,
        quantity: String,
        unit: String
    ): Long {
        val item = ShoppingListItemEntity(
            listId = listId,
            name = name.trim(),
            quantityNeeded = quantity.toBigDecimalOrNull() ?: BigDecimal.ONE,
            unit = unit
        )
        return dao.insertItem(item)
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

    /**
     * Перенос покупки в расходы раздела «Финансы».
     *
     * Создаёт операцию в едином журнале и запоминает ссылку на неё у позиции
     * списка. Повторный перенос той же покупки второй расход не создаёт.
     *
     * Расчётная себестоимость рецептов и ингредиентов при этом не
     * списывается: переносится только то, что пользователь действительно
     * купил.
     */
    suspend fun transferToFinance(
        listId: Long,
        itemId: Long,
        amountMinor: Long,
        categoryId: Long?,
        comment: String,
        date: LocalDate = LocalDate.now()
    ): Long? {
        val repo = finance ?: return null
        val item = dao.itemById(itemId) ?: return null
        item.financeTransactionId?.let { return it }
        val originId = FinanceRepository.kitchenOriginId(listId, itemId)
        val existing = repo.transactionByOrigin(FinanceTransactionOrigin.KITCHEN, originId)
        if (existing != null) {
            dao.setFinanceTransaction(itemId, existing.id)
            return existing.id
        }
        val transactionId = repo.addExpense(
            amountMinor = amountMinor,
            date = date,
            categoryId = categoryId,
            comment = comment,
            origin = FinanceTransactionOrigin.KITCHEN,
            originId = originId
        )
        dao.setFinanceTransaction(itemId, transactionId)
        return transactionId
    }

    /**
     * Перенос купленной позиции в запас продукта.
     *
     * Название, количество и единица измерения переносятся как есть: штуки
     * не превращаются в граммы, а несовместимые единицы не объединяются без
     * уточнения пользователя. Повторный перенос той же позиции не создаёт
     * вторую запись, а сам список от этого не меняется — история покупок
     * остаётся прежней.
     */
    suspend fun transferToStock(itemId: Long): StockTransferResult = db.withTransaction {
        val item = dao.itemById(itemId)
            ?: return@withTransaction StockTransferResult.Failed("Позиция не найдена")
        if (item.movedToStock) {
            return@withTransaction StockTransferResult.AlreadyMoved
        }

        // В запас идёт то, что нужно купить: из количества вычитается то,
        // что уже есть дома.
        val toBuy = ShoppingMerger.toBuy(item.quantityNeeded, item.atHomeQuantity)
        val quantity = toBuy.takeIf { it.signum() > 0 } ?: item.quantityNeeded
        if (quantity.signum() <= 0) {
            return@withTransaction StockTransferResult.Failed("Количество должно быть больше нуля")
        }

        val existing = item.productId?.let { productDao.getById(it) } ?: findProductByName(item.name)
        if (existing == null) {
            // Продукта ещё нет — создаём его вместе с запасом.
            val productId = productDao.insertProduct(
                ProductEntity(
                    name = item.name.trim(),
                    packQuantity = quantity,
                    packUnit = item.unit,
                    stockQuantity = quantity,
                    stockUnit = item.unit
                )
            )
            dao.setMovedToStock(itemId, true)
            return@withTransaction StockTransferResult.Success(
                productId = productId,
                productName = item.name.trim(),
                quantity = quantity,
                unit = item.unit
            )
        }

        val product = existing.product
        val currentUnit = product.stockUnit
        val newStock = ShoppingUnits.addStock(product.stockQuantity, currentUnit, quantity, item.unit)
        if (newStock == null) {
            return@withTransaction StockTransferResult.IncompatibleUnit(
                productName = product.name,
                currentUnit = currentUnit,
                currentQuantity = product.stockQuantity
            )
        }
        val targetUnit = currentUnit.ifBlank { item.unit }
        productDao.updateStock(product.id, newStock, targetUnit)
        dao.setMovedToStock(itemId, true)
        StockTransferResult.Success(
            productId = product.id,
            productName = product.name,
            quantity = newStock,
            unit = targetUnit
        )
    }

    /** Продукт по названию или псевдониму — без учёта регистра. */
    private suspend fun findProductByName(name: String): ProductWithDetails? {
        val needle = ProductMatcher.normalize(name)
        if (needle.isEmpty()) return null
        return productDao.getAll().firstOrNull { details ->
            ProductMatcher.normalize(details.product.name) == needle ||
                details.aliases.any { ProductMatcher.normalize(it.alias) == needle }
        }
    }

    /**
     * Перенос покупки в запас продукта.
     *
     * Возможные исходы понятны пользователю: запас пополнен, перенос уже был,
     * единицы несовместимы или перенос не удался.
     */
    sealed interface StockTransferResult {
        data class Success(
            val productId: Long,
            val productName: String,
            val quantity: BigDecimal,
            val unit: String
        ) : StockTransferResult

        data object AlreadyMoved : StockTransferResult

        data class IncompatibleUnit(
            val productName: String,
            val currentUnit: String,
            val currentQuantity: BigDecimal
        ) : StockTransferResult

        data class Failed(val reason: String) : StockTransferResult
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
