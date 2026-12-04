package com.sk.app.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.dao.ProductWithDetails
import com.sk.app.data.db.dao.RecipeWithDetails
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.UnitFactorEntity
import com.sk.app.data.repo.RecipeFilter
import com.sk.app.data.repo.RecipeListBuilder
import com.sk.app.data.repo.RecipeListItem
import com.sk.app.data.settings.AppSettings
import com.sk.app.data.settings.RecipeSort
import com.sk.app.data.settings.RecipeViewMode
import com.sk.app.domain.Catalog
import com.sk.app.domain.ProductPricing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class RecipesUiState(
    val items: List<RecipeListItem> = emptyList(),
    val filter: RecipeFilter = RecipeFilter(),
    val sort: RecipeSort = RecipeSort.NAME,
    val ascending: Boolean = true,
    val viewMode: RecipeViewMode = RecipeViewMode.CARDS,
    val categories: List<CategoryOption> = emptyList(),
    val totalCount: Int = 0,
    val isLoading: Boolean = true
)

data class CategoryOption(
    val id: Long,
    val name: String,
    val isCustom: Boolean
)

/**
 * Список рецептов каталога.
 *
 * Данные берутся из связи «каталог ↔ рецепт», поэтому один и тот же рецепт
 * показывается в нескольких каталогах без копирования и сразу отражает правки.
 */
class RecipesViewModel(
    private val container: AppContainer,
    private val catalogId: String
) : ViewModel() {

    private val filter = MutableStateFlow(RecipeFilter())
    private val sort = MutableStateFlow(RecipeSort.NAME to true)

    private data class Data(
        val recipes: List<RecipeWithDetails>,
        val categories: List<RecipeCategoryEntity>,
        val products: List<ProductWithDetails>,
        val unitFactors: List<UnitFactorEntity>,
        val settings: AppSettings
    )

    val state: StateFlow<RecipesUiState> = combine(
        combine(
            container.catalogs.observeRecipesInCatalog(catalogId),
            container.recipes.observeCategories(),
            container.products.observeProducts()
        ) { recipes, categories, products -> Triple(recipes, categories, products) },
        combine(
            container.products.observeUnitFactors(),
            container.settings.settings
        ) { factors, settings -> Pair(factors, settings) },
        filter,
        sort
    ) { triple, settingsPair, currentFilter, currentSort ->
        val data = Data(
            recipes = triple.first,
            categories = triple.second,
            products = triple.third,
            unitFactors = settingsPair.first,
            settings = settingsPair.second
        )

        val productMap = data.products.associate { with ->
            with.product.id to ProductPricing(
                id = with.product.id,
                name = with.product.name,
                packQuantity = with.product.packQuantity,
                packUnit = with.product.packUnit,
                packPrice = with.product.packPrice,
                currency = with.product.currency
            )
        }
        val overrides = data.unitFactors.associate { it.unitCode to it.factorToBase }
        val categoryMap = data.categories.associate { it.id to it.name }

        val items = RecipeListBuilder.build(
            recipes = data.recipes,
            categories = categoryMap,
            products = productMap,
            filter = currentFilter,
            sort = currentSort.first,
            ascending = currentSort.second,
            unitOverrides = overrides
        )

        RecipesUiState(
            items = items,
            filter = currentFilter,
            sort = currentSort.first,
            ascending = currentSort.second,
            viewMode = data.settings.recipeViewMode,
            categories = data.categories.map { CategoryOption(it.id, it.name, it.isCustom) },
            totalCount = data.recipes.size,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipesUiState())

    fun setQuery(query: String) {
        filter.value = filter.value.copy(query = query)
    }

    fun setCategory(categoryId: Long?) {
        filter.value = filter.value.copy(categoryId = categoryId)
    }

    fun setDifficulty(difficulty: String?) {
        filter.value = filter.value.copy(difficulty = difficulty)
    }

    fun setMaxPortionCost(value: BigDecimal?) {
        filter.value = filter.value.copy(maxPortionCost = value)
    }

    fun setMaxTime(value: Int?) {
        filter.value = filter.value.copy(maxTimeMinutes = value)
    }

    fun setOnlyCompleteCost(value: Boolean) {
        filter.value = filter.value.copy(onlyCompleteCost = value)
    }

    fun resetFilters() {
        filter.value = RecipeFilter()
    }

    fun hasActiveFilters(): Boolean {
        val f = filter.value
        return f.query.isNotBlank() || f.categoryId != null || f.difficulty != null ||
            f.maxPortionCost != null || f.maxTimeMinutes != null || f.onlyCompleteCost
    }

    fun setSort(field: RecipeSort) {
        val current = sort.value
        sort.value = if (current.first == field) (field to !current.second) else (field to true)
    }

    fun toggleFavorite(recipe: RecipeListItem) {
        viewModelScope.launch {
            container.recipes.toggleFavorite(recipe.id, !recipe.isFavorite)
        }
    }

    fun deleteRecipe(recipeId: Long) {
        viewModelScope.launch { container.recipes.deleteRecipe(recipeId) }
    }

    fun duplicateRecipe(recipeId: Long, onDone: (Long) -> Unit = {}): Unit {
        viewModelScope.launch {
            val newId = container.recipes.duplicateRecipe(recipeId)
            if (newId != null) onDone(newId)
        }
    }

    /** Убирает рецепт из каталога. Рецепт без каталога не остаётся. */
    fun removeFromCatalog(recipeId: Long, fallbackCatalogId: String? = null, deleteRecipe: Boolean = false) {
        viewModelScope.launch {
            if (deleteRecipe) {
                container.recipes.deleteRecipe(recipeId)
            } else {
                container.catalogs.removeRecipes(catalogId, listOf(recipeId))
                if (fallbackCatalogId != null) {
                    container.catalogs.addRecipes(fallbackCatalogId, listOf(recipeId))
                }
            }
        }
    }

    /** Добавляет рецепт в другой каталог. */
    fun addToCatalog(recipeId: Long, targetCatalogId: String) {
        viewModelScope.launch {
            container.catalogs.addRecipes(targetCatalogId, listOf(recipeId))
        }
    }

    /** Переносит рецепт в другой каталог. */
    fun moveToCatalog(recipeId: Long, targetCatalogId: String) {
        viewModelScope.launch {
            container.catalogs.moveRecipes(catalogId, targetCatalogId, listOf(recipeId))
        }
    }

    /** Прочие каталоги рецепта — для предложения переноса. */
    suspend fun otherCatalogsOf(recipeId: Long): List<Catalog> =
        container.catalogs.allCatalogs().filter { it.id != catalogId }

    /**
     * Сведения о каталоге для шапки экрана.
     *
     * Наблюдаются, а не читаются один раз: счётчик рецептов в шапке
     * должен меняться сразу после добавления или удаления рецепта.
     */
    val catalogInfo: StateFlow<Catalog?> = container.catalogs.observeCatalog(catalogId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Каталоги, в которые рецепт уже входит. */
    suspend fun catalogsOf(recipeId: Long): List<Catalog> {
        val ids = container.catalogs.catalogsOfRecipe(recipeId).toSet()
        return container.catalogs.allCatalogs().filter { it.id in ids }
    }
}
