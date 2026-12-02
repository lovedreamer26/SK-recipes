package com.sk.app.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.repo.ShoppingSummary
import com.sk.app.domain.Money
import com.sk.app.domain.ShoppingMerger
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class ShoppingListsUiState(
    val lists: List<ShoppingListEntity> = emptyList(),
    val currency: String = "RUB",
    val isLoading: Boolean = true
)

class ShoppingListsViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<ShoppingListsUiState> = combine(
        container.shopping.observeLists(),
        container.settings.settings
    ) { lists, settings ->
        ShoppingListsUiState(lists = lists, currency = settings.activeCurrency, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShoppingListsUiState())

    fun createList(name: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = container.shopping.createList(name)
            onCreated(id)
        }
    }

    fun rename(id: Long, name: String) {
        viewModelScope.launch { container.shopping.renameList(id, name) }
    }

    fun duplicate(id: Long, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val newId = container.shopping.duplicateList(id)
            if (newId != null) onCreated(newId)
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { container.shopping.deleteList(id) }
    }

    fun setArchived(list: ShoppingListEntity, archived: Boolean) {
        viewModelScope.launch {
            container.shopping.updateList(list.copy(isArchived = archived))
        }
    }

    fun setCompleted(list: ShoppingListEntity, completed: Boolean) {
        viewModelScope.launch {
            container.shopping.updateList(list.copy(isCompleted = completed))
        }
    }
}

data class ShoppingItemUi(
    val id: Long,
    val name: String,
    val productId: Long?,
    val quantityNeeded: BigDecimal,
    val unit: String,
    val unitTitle: String,
    val atHomeQuantity: BigDecimal,
    val toBuy: BigDecimal,
    val packQuantity: BigDecimal?,
    val packUnit: String?,
    val packPrice: BigDecimal?,
    val packsNeeded: Int,
    val purchasedQuantity: BigDecimal?,
    val remainder: BigDecimal?,
    val expectedCost: BigDecimal?,
    val isBought: Boolean,
    val actualPrice: BigDecimal?,
    val note: String
)

data class ShoppingListUiState(
    val list: ShoppingListEntity? = null,
    val items: List<ShoppingItemUi> = emptyList(),
    val summary: ShoppingSummary? = null,
    val currency: String = "RUB",
    val isLoading: Boolean = true
)

class ShoppingListViewModel(
    private val container: AppContainer,
    private val listId: Long
) : ViewModel() {

    /** Рецепты, из которых можно добавить ингредиенты в список. */
    val recipes = container.recipes.observeRecipes()

    /** Добавление ингредиентов рецепта с выбранным числом порций. */
    fun addRecipe(recipeId: Long, servings: Int) {
        viewModelScope.launch { container.shopping.addRecipeToList(listId, recipeId, servings) }
    }

    val state: StateFlow<ShoppingListUiState> = combine(
        container.shopping.observeList(listId),
        container.shopping.observeItems(listId),
        container.shopping.observeSummary(listId),
        container.settings.settings
    ) { list, items, summary, settings ->
        ShoppingListUiState(
            list = list,
            items = items.map { it.toUi() },
            summary = summary,
            currency = settings.activeCurrency,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShoppingListUiState())

    private fun ShoppingListItemEntity.toUi(): ShoppingItemUi {
        val toBuy = ShoppingMerger.toBuy(quantityNeeded, atHomeQuantity)
        val purchase = com.sk.app.domain.CostCalculator.purchase(
            needed = toBuy,
            unit = unit,
            product = packPrice?.let { price ->
                com.sk.app.domain.ProductPricing(
                    id = productId ?: 0,
                    name = name,
                    packQuantity = packQuantity ?: BigDecimal.ONE,
                    packUnit = packUnit ?: unit,
                    packPrice = price,
                    currency = "RUB"
                )
            }
        )
        return ShoppingItemUi(
            id = id,
            name = name,
            productId = productId,
            quantityNeeded = quantityNeeded,
            unit = unit,
            unitTitle = Units.title(unit),
            atHomeQuantity = atHomeQuantity,
            toBuy = toBuy,
            packQuantity = packQuantity,
            packUnit = packUnit,
            packPrice = packPrice,
            packsNeeded = purchase.packsNeeded,
            purchasedQuantity = purchase.purchasedQuantity,
            remainder = purchase.remainder,
            expectedCost = purchase.expectedCost,
            isBought = isBought,
            actualPrice = actualPrice,
            note = note
        )
    }

    fun toggleBought(item: ShoppingListItemEntity, bought: Boolean) {
        viewModelScope.launch { container.shopping.setBought(item.id, bought) }
    }

    fun setAtHome(itemId: Long, quantity: BigDecimal) {
        viewModelScope.launch { container.shopping.setAtHome(itemId, quantity) }
    }

    fun setActualPrice(itemId: Long, price: BigDecimal?) {
        viewModelScope.launch { container.shopping.setActualPrice(itemId, price) }
    }

    fun setNote(itemId: Long, note: String) {
        viewModelScope.launch { container.shopping.setNote(itemId, note) }
    }

    fun deleteItem(itemId: Long) {
        viewModelScope.launch { container.shopping.deleteItem(itemId) }
    }

    fun addManualItem(name: String, quantity: BigDecimal, unit: String) {
        viewModelScope.launch { container.shopping.addManualItem(listId, name, quantity, unit) }
    }

    fun rename(name: String) {
        viewModelScope.launch { container.shopping.renameList(listId, name) }
    }

    fun deleteList() {
        viewModelScope.launch { container.shopping.deleteList(listId) }
    }

    fun duplicateList(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val newId = container.shopping.duplicateList(listId)
            if (newId != null) onCreated(newId)
        }
    }

    fun exportText(): String = runCatching {
        kotlinx.coroutines.runBlocking { container.shopping.exportAsText(listId) }
    }.getOrDefault("")

    /** Обновление цены продукта в общей базе после ввода фактической цены. */
    fun updateProductPrice(productId: Long, price: BigDecimal) {
        viewModelScope.launch { container.products.updatePrice(productId, price, state.value.currency) }
    }

    fun formatMoney(value: BigDecimal?, currency: String) = Money.format(value, currency)
}
