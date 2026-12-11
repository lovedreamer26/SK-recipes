package com.sk.app.ui.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.domain.ProductCandidate
import com.sk.app.domain.ProductMatcher
import com.sk.app.domain.ShoppingUnits
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class ProductUi(
    val id: Long,
    val name: String,
    val categoryName: String?,
    val manufacturer: String?,
    val store: String?,
    val packQuantity: BigDecimal,
    val packUnit: String,
    val packUnitTitle: String,
    val packPrice: BigDecimal?,
    val currency: String,
    val priceUpdatedAt: Long?,
    val notes: String,
    val aliases: List<String>,
    val pricePerBase: BigDecimal?,
    val baseUnitTitle: String,
    /** Фактический запас продукта: сколько есть на руках. */
    val stockQuantity: BigDecimal,
    val stockUnit: String,
    val stockUnitTitle: String
)

data class ProductsUiState(
    val items: List<ProductUi> = emptyList(),
    val query: String = "",
    val categories: List<ProductCategoryEntity> = emptyList(),
    val selectedCategoryId: Long? = null,
    val currency: String = "RUB",
    val isLoading: Boolean = true
)

class ProductsViewModel(private val container: AppContainer) : ViewModel() {

    private val query = MutableStateFlow("")
    private val category = MutableStateFlow<Long?>(null)

    val state: StateFlow<ProductsUiState> = combine(
        container.products.observeProducts(),
        container.products.observeProductCategories(),
        container.settings.settings,
        query,
        category
    ) { products, categories, settings, currentQuery, currentCategory ->

        val categoryMap = categories.associate { it.id to it.name }
        val needle = ProductMatcher.normalize(currentQuery)

        val items = products.map { with ->
            val product = with.product
            val baseUnit = Units.baseUnitOf(Units.byCode(product.packUnit)?.family ?: com.sk.app.domain.UnitFamily.MASS)
            ProductUi(
                id = product.id,
                name = product.name,
                categoryName = product.categoryId?.let { categoryMap[it] },
                manufacturer = product.manufacturer,
                store = product.store,
                packQuantity = product.packQuantity,
                packUnit = product.packUnit,
                packUnitTitle = Units.title(product.packUnit),
                packPrice = product.packPrice,
                currency = product.currency,
                priceUpdatedAt = product.priceUpdatedAt,
                notes = product.notes,
                aliases = with.aliases.map { it.alias },
                pricePerBase = product.packPrice?.let { price ->
                    Units.convert(product.packQuantity, product.packUnit, baseUnit)?.let { qty ->
                        price.divide(qty, 6, java.math.RoundingMode.HALF_UP)
                    }
                },
                baseUnitTitle = Units.title(baseUnit),
                stockQuantity = product.stockQuantity,
                stockUnit = product.stockUnit,
                stockUnitTitle = ShoppingUnits.title(product.stockUnit)
            )
        }.filter { item ->
            val matchesQuery = needle.isEmpty() ||
                ProductMatcher.normalize(item.name).contains(needle) ||
                item.aliases.any { ProductMatcher.normalize(it).contains(needle) } ||
                ProductMatcher.normalize(item.categoryName.orEmpty()).contains(needle)
            val matchesCategory = currentCategory == null || item.categoryName == categories.firstOrNull { it.id == currentCategory }?.name
            matchesQuery && matchesCategory
        }

        ProductsUiState(
            items = items,
            query = currentQuery,
            categories = categories,
            selectedCategoryId = currentCategory,
            currency = settings.activeCurrency,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductsUiState())

    /**
     * Цены на все продукты — сообщение для другого пользователя.
     *
     * В сообщение попадают только продукты с известной ценой: без цены
     * делиться нечем.
     */
    fun sharePrices(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val packet = container.shareBuilder.allPrices() ?: return@launch
            onReady(
                com.sk.app.data.share.ShareMessage.render(packet, state.value.currency)
            )
        }
    }

    /** Цена одного продукта — сообщение для другого пользователя. */
    fun sharePrice(productId: Long, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val packet = container.shareBuilder.prices(listOf(productId)) ?: return@launch
            onReady(
                com.sk.app.data.share.ShareMessage.render(packet, state.value.currency)
            )
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setCategory(id: Long?) {
        category.value = id
    }

    fun deleteProduct(id: Long) {
        viewModelScope.launch { container.products.deleteProduct(id) }
    }

    fun updatePrice(id: Long, price: BigDecimal?) {
        viewModelScope.launch {
            container.products.updatePrice(id, price, state.value.currency)
        }
    }

    /**
     * Уточнение фактического запаса.
     *
     * Например, купленную упаковку риса записывают как 900 г. История покупок
     * в списках от этого не меняется.
     */
    fun updateStock(id: Long, quantity: BigDecimal, unit: String) {
        viewModelScope.launch { container.products.updateStock(id, quantity, unit) }
    }

    fun saveProduct(input: com.sk.app.data.repo.ProductInput, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            val id = container.products.saveProduct(input)
            onSaved(id)
        }
    }

    fun recipesUsing(productId: Long) = container.products.observeRecipesUsing(productId)

    fun usageCount(productId: Long) = container.products.observeUsageCount(productId)

    suspend fun candidates() = container.products.loadCandidates()
}

/** Редактор продукта. */
data class ProductEditorUiState(
    val id: Long? = null,
    val name: String = "",
    val categoryId: Long? = null,
    val manufacturer: String = "",
    val store: String = "",
    val packQuantity: String = "1",
    val packUnit: String = "g",
    val packPrice: String = "",
    val currency: String = "RUB",
    val notes: String = "",
    val aliases: List<String> = emptyList(),
    val newAlias: String = "",
    val categories: List<ProductCategoryEntity> = emptyList(),
    val isLoaded: Boolean = false,
    val savedId: Long? = null,
    val error: String? = null
)

class ProductEditorViewModel(
    private val container: AppContainer,
    private val productId: Long?
) : ViewModel() {

    private val state = MutableStateFlow(ProductEditorUiState())

    val uiState: StateFlow<ProductEditorUiState> = combine(
        state,
        container.products.observeProductCategories(),
        container.settings.settings
    ) { current, categories, settings ->
        current.copy(categories = categories, currency = settings.activeCurrency)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProductEditorUiState())

    init {
        viewModelScope.launch {
            if (productId != null && productId > 0) {
                val details = container.products.getProduct(productId)
                if (details != null) {
                    state.value = state.value.copy(
                        id = details.product.id,
                        name = details.product.name,
                        categoryId = details.product.categoryId,
                        manufacturer = details.product.manufacturer.orEmpty(),
                        store = details.product.store.orEmpty(),
                        packQuantity = details.product.packQuantity.stripTrailingZeros().toPlainString(),
                        packUnit = details.product.packUnit,
                        packPrice = details.product.packPrice?.toPlainString().orEmpty(),
                        currency = details.product.currency,
                        notes = details.product.notes,
                        aliases = details.aliases.map { it.alias },
                        isLoaded = true
                    )
                }
            } else {
                state.value = state.value.copy(isLoaded = true)
            }
        }
    }

    fun setName(value: String) = update { copy(name = value) }
    fun setCategory(value: Long?) = update { copy(categoryId = value) }

    /**
     * Новая категория продукта.
     *
     * Категории не заданы заранее — список пуст, пока пользователь их не
     * заведёт. Поэтому категорию можно создать прямо здесь.
     */
    fun createCategory(name: String, onCreated: () -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            update { copy(error = "Введите название категории") }
            return
        }
        viewModelScope.launch {
            val id = container.products.insertCategory(trimmed)
            update { copy(categoryId = id, error = null) }
            onCreated()
        }
    }
    fun setManufacturer(value: String) = update { copy(manufacturer = value) }
    fun setStore(value: String) = update { copy(store = value) }
    fun setPackQuantity(value: String) = update { copy(packQuantity = value.replace(',', '.')) }
    fun setPackUnit(value: String) = update { copy(packUnit = value) }
    fun setPackPrice(value: String) = update { copy(packPrice = value.replace(',', '.')) }
    fun setNotes(value: String) = update { copy(notes = value) }
    fun setNewAlias(value: String) = update { copy(newAlias = value) }

    fun addAlias() = update {
        val alias = newAlias.trim()
        if (alias.isNotEmpty() && !aliases.any { it.equals(alias, ignoreCase = true) }) {
            copy(aliases = aliases + alias, newAlias = "")
        } else this
    }

    fun removeAlias(alias: String) = update {
        copy(aliases = aliases.filterNot { it == alias })
    }

    fun save(onSaved: (Long) -> Unit) {
        val current = state.value
        if (current.name.isBlank()) {
            state.value = current.copy(error = "Укажите название продукта")
            return
        }
        val quantity = current.packQuantity.toBigDecimalOrNull()
        if (quantity == null || quantity.signum() <= 0) {
            state.value = current.copy(error = "Количество в упаковке должно быть больше нуля")
            return
        }
        viewModelScope.launch {
            val id = container.products.saveProduct(
                com.sk.app.data.repo.ProductInput(
                    id = current.id,
                    name = current.name,
                    categoryId = current.categoryId,
                    manufacturer = current.manufacturer.takeIf { it.isNotBlank() },
                    store = current.store.takeIf { it.isNotBlank() },
                    packQuantity = quantity,
                    packUnit = current.packUnit,
                    packPrice = current.packPrice.toBigDecimalOrNull(),
                    currency = current.currency,
                    notes = current.notes,
                    aliases = current.aliases
                )
            )
            state.value = state.value.copy(savedId = id)
            onSaved(id)
        }
    }

    fun clearError() = update { copy(error = null) }

    private fun update(transform: ProductEditorUiState.() -> ProductEditorUiState) {
        state.value = state.value.transform()
    }
}

private fun String.toBigDecimalOrNull(): BigDecimal? =
    runCatching { BigDecimal(this.trim().replace(',', '.')) }.getOrNull()
