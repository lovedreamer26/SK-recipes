package com.sk.app.data.repo

import com.sk.app.data.db.dao.RecipeWithDetails
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.settings.RecipeSort
import com.sk.app.domain.CostCalculator
import com.sk.app.domain.IngredientPricing
import com.sk.app.domain.ProductMatcher
import com.sk.app.domain.ProductPricing
import com.sk.app.domain.RecipePricingInput
import java.math.BigDecimal

/** Фильтры библиотеки рецептов. */
data class RecipeFilter(
    val query: String = "",
    val categoryId: Long? = null,
    val onlyFavorites: Boolean = false,
    val difficulty: String? = null,
    val maxPortionCost: BigDecimal? = null,
    val maxTimeMinutes: Int? = null,
    val onlyCompleteCost: Boolean = false
)

/** Элемент списка рецептов со всей рассчитанной финансовой информацией. */
data class RecipeListItem(
    val id: Long,
    val name: String,
    val description: String,
    val photoPath: String?,
    val categoryName: String?,
    val difficulty: String,
    val totalTimeMinutes: Int,
    val baseServings: Int,
    val isFavorite: Boolean,
    val tags: List<String>,
    val totalCost: BigDecimal,
    val portionCost: BigDecimal?,
    val isCostComplete: Boolean,
    val missingPrices: Int,
    val ingredientNames: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)

object RecipeListBuilder {

    fun build(
        recipes: List<RecipeWithDetails>,
        categories: Map<Long, String>,
        products: Map<Long, ProductPricing>,
        filter: RecipeFilter,
        sort: RecipeSort,
        ascending: Boolean,
        unitOverrides: Map<String, BigDecimal> = emptyMap()
    ): List<RecipeListItem> {
        val items = recipes.map { it.toListItem(categories, products, unitOverrides) }
        val filtered = items.filter { it.matches(filter) }
        return filtered.sortedWith(comparator(sort, ascending))
    }

    private fun RecipeWithDetails.toListItem(
        categories: Map<Long, String>,
        products: Map<Long, ProductPricing>,
        unitOverrides: Map<String, BigDecimal>
    ): RecipeListItem {
        val cost = CostCalculator.calculate(
            input = RecipePricingInput(
                baseServings = recipe.baseServings,
                ingredients = ingredients.map { ing ->
                    IngredientPricing(
                        id = ing.id,
                        name = ing.name,
                        baseQuantity = ing.quantity,
                        unit = ing.unit,
                        manualCost = ing.manualCost,
                        product = ing.productId?.let { products[it] },
                        customFactor = ing.customFactor,
                        isToTaste = ing.isToTaste
                    )
                }
            ),
            servings = recipe.baseServings,
            overrides = unitOverrides
        )
        return RecipeListItem(
            id = recipe.id,
            name = recipe.name,
            description = recipe.description,
            photoPath = recipe.photoPath,
            categoryName = recipe.categoryId?.let { categories[it] },
            difficulty = recipe.difficulty,
            totalTimeMinutes = recipe.totalTimeMinutes,
            baseServings = recipe.baseServings,
            isFavorite = recipe.isFavorite,
            tags = recipe.tags,
            totalCost = cost.totalCost,
            portionCost = cost.portionCost,
            isCostComplete = cost.isComplete,
            missingPrices = cost.missingCount,
            ingredientNames = ingredients.map { it.name },
            createdAt = recipe.createdAt,
            updatedAt = recipe.updatedAt
        )
    }

    private fun RecipeListItem.matches(filter: RecipeFilter): Boolean {
        if (filter.onlyFavorites && !isFavorite) return false
        if (filter.difficulty != null && difficulty != filter.difficulty) return false
        if (filter.maxTimeMinutes != null && totalTimeMinutes > filter.maxTimeMinutes) return false
        if (filter.maxPortionCost != null) {
            val cost = portionCost ?: return false
            if (cost > filter.maxPortionCost) return false
        }
        if (filter.onlyCompleteCost && !isCostComplete) return false
        val query = filter.query.trim()
        if (query.isEmpty()) return true

        val needle = ProductMatcher.normalize(query)
        val haystack = buildString {
            append(ProductMatcher.normalize(name))
            append(' ')
            append(ProductMatcher.normalize(description))
            append(' ')
            append(ProductMatcher.normalize(categoryName.orEmpty()))
            append(' ')
            tags.forEach { append(ProductMatcher.normalize(it)).append(' ') }
            ingredientNames.forEach { append(ProductMatcher.normalize(it)).append(' ') }
        }
        return needle.split(' ').all { token -> haystack.contains(token) }
    }

    private fun comparator(sort: RecipeSort, ascending: Boolean): Comparator<RecipeListItem> {
        val base: Comparator<RecipeListItem> = when (sort) {
            RecipeSort.NAME -> compareBy { it.name.lowercase() }
            RecipeSort.CREATED -> compareBy { it.createdAt }
            RecipeSort.UPDATED -> compareBy { it.updatedAt }
            RecipeSort.TOTAL_COST -> compareBy { it.totalCost }
            RecipeSort.PORTION_COST -> compareBy { it.portionCost ?: BigDecimal.valueOf(Long.MAX_VALUE) }
            RecipeSort.TIME -> compareBy { it.totalTimeMinutes }
            RecipeSort.SERVINGS -> compareBy { it.baseServings }
        }
        return if (ascending) base else base.reversed()
    }

    /** Копия рецепта для раздела «Создать» (без идентификатора). */
    fun newRecipeEntity(now: Long): RecipeEntity = RecipeEntity(
        name = "",
        createdAt = now,
        updatedAt = now
    )
}
