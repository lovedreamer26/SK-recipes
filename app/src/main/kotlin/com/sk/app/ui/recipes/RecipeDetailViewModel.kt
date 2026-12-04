package com.sk.app.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.dao.ProductWithDetails
import com.sk.app.data.db.dao.RecipeWithDetails
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import com.sk.app.data.settings.AppSettings
import com.sk.app.domain.CostCalculator
import com.sk.app.domain.IngredientPricing
import com.sk.app.domain.ProductPricing
import com.sk.app.domain.RecipeCost
import com.sk.app.domain.RecipePricingInput
import com.sk.app.domain.UnitFamily
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

data class IngredientUi(
    val id: Long,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val unitTitle: String,
    val note: String,
    val isOptional: Boolean,
    val isToTaste: Boolean,
    val productId: Long?,
    val productName: String?,
    val cost: BigDecimal?,
    val hasPrice: Boolean,
    val manualCost: BigDecimal?,
    val purchaseCost: BigDecimal?,
    val purchasePacks: Int?,
    val isFractionalPiece: Boolean
)

data class StepUi(
    val id: Long,
    val order: Int,
    val title: String,
    val description: String,
    val ingredients: List<IngredientUi>,
    val timers: List<RecipeTimerEntity>
)

data class RecipeDetailUiState(
    val recipe: RecipeEntity? = null,
    val categoryName: String? = null,
    val ingredients: List<IngredientUi> = emptyList(),
    val steps: List<StepUi> = emptyList(),
    val tips: List<String> = emptyList(),
    val servings: Int = 1,
    val baseServings: Int = 1,
    val totalCost: BigDecimal = BigDecimal.ZERO,
    val portionCost: BigDecimal? = null,
    val isCostComplete: Boolean = true,
    val missingCount: Int = 0,
    val purchaseTotal: BigDecimal? = null,
    val actualServings: Int? = null,
    val actualTotalCost: BigDecimal? = null,
    val actualPortionCost: BigDecimal? = null,
    val currency: String = "RUB",
    /** Каталоги, в которые входит рецепт. */
    val recipeCatalogIds: List<String> = emptyList(),
    val isLoading: Boolean = true
)

class RecipeDetailViewModel(
    private val container: AppContainer,
    private val recipeId: Long
) : ViewModel() {

    private val servings = MutableStateFlow<Int?>(null)

    private val recipeWithLinks = combine(
        container.recipes.observeRecipe(recipeId),
        container.recipes.observeStepLinks(recipeId)
    ) { details, links -> Pair(details, links) }

    private val context = combine(
        container.products.observeProducts(),
        container.recipes.observeCategories(),
        container.settings.settings,
        servings
    ) { products, categories, settings, requestedServings ->
        Context(products, categories, settings, requestedServings)
    }

    private data class Context(
        val products: List<ProductWithDetails>,
        val categories: List<RecipeCategoryEntity>,
        val settings: AppSettings,
        val requestedServings: Int?
    )

    val state: StateFlow<RecipeDetailUiState> = combine(
        recipeWithLinks,
        context,
        container.catalogs.observeCatalogsOfRecipe(recipeId)
    ) { pair, ctx, catalogIds ->
        buildState(pair.first, pair.second, ctx).copy(recipeCatalogIds = catalogIds)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeDetailUiState())

    /** Списки покупок — для добавления ингредиентов рецепта. */
    val shoppingLists = container.shopping.observeLists()

    private fun buildState(
        recipeDetails: RecipeWithDetails?,
        stepLinks: List<RecipeStepIngredientEntity>,
        ctx: Context
    ): RecipeDetailUiState {
        if (recipeDetails == null) {
            return RecipeDetailUiState(isLoading = false, currency = ctx.settings.activeCurrency)
        }

        val recipe = recipeDetails.recipe
        val productMap = ctx.products.associate { it.product.id to it.product }
        val pricingMap = ctx.products.associate { with ->
            with.product.id to ProductPricing(
                id = with.product.id,
                name = with.product.name,
                packQuantity = with.product.packQuantity,
                packUnit = with.product.packUnit,
                packPrice = with.product.packPrice,
                currency = with.product.currency
            )
        }

        val currentServings = ctx.requestedServings ?: recipe.baseServings.coerceAtLeast(1)
        val scale = CostCalculator.scaleFactor(recipe.baseServings.coerceAtLeast(1), currentServings)

        val cost: RecipeCost = CostCalculator.calculate(
            RecipePricingInput(
                baseServings = recipe.baseServings.coerceAtLeast(1),
                ingredients = recipeDetails.ingredients.map { ing ->
                    IngredientPricing(
                        id = ing.id,
                        name = ing.name,
                        baseQuantity = ing.quantity,
                        unit = ing.unit,
                        manualCost = ing.manualCost,
                        product = ing.productId?.let { pricingMap[it] },
                        customFactor = ing.customFactor,
                        isToTaste = ing.isToTaste
                    )
                }
            ),
            currentServings
        )

        val ingredients = recipeDetails.ingredients.map { ing ->
            val scaledQuantity = ing.quantity.multiply(scale).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros()
            val product = ing.productId?.let { productMap[it] }
            val purchase = product?.let {
                CostCalculator.purchase(
                    needed = scaledQuantity,
                    unit = ing.unit,
                    product = ProductPricing(
                        id = it.id,
                        name = it.name,
                        packQuantity = it.packQuantity,
                        packUnit = it.packUnit,
                        packPrice = it.packPrice,
                        currency = it.currency
                    )
                )
            }
            val costForIngredient = cost.items.firstOrNull { it.id == ing.id }?.cost
            val unitFamily = Units.byCode(ing.unit)?.family
            IngredientUi(
                id = ing.id,
                name = ing.name,
                quantity = scaledQuantity,
                unit = ing.unit,
                unitTitle = Units.title(ing.unit),
                note = ing.note,
                isOptional = ing.isOptional,
                isToTaste = ing.isToTaste,
                productId = ing.productId,
                productName = product?.name,
                cost = costForIngredient,
                hasPrice = costForIngredient != null,
                manualCost = ing.manualCost,
                purchaseCost = purchase?.expectedCost,
                purchasePacks = purchase?.packsNeeded,
                isFractionalPiece = unitFamily == UnitFamily.PIECE &&
                    scaledQuantity.stripTrailingZeros().scale() > 0
            )
        }

        val ingredientById = recipeDetails.ingredients.associateBy { it.id }
        val steps = recipeDetails.steps.map { step ->
            StepUi(
                id = step.id,
                order = step.orderIndex,
                title = step.title,
                description = step.description,
                ingredients = stepLinks.filter { it.stepId == step.id }.mapNotNull { link ->
                    ingredientById[link.ingredientId]
                }.map { ing -> ingredients.first { it.id == ing.id } },
                timers = recipeDetails.timers.filter { it.stepId == step.id }
            )
        }

        val purchaseTotal = ingredients.mapNotNull { it.purchaseCost }
            .takeIf { it.isNotEmpty() }
            ?.reduce { acc, b -> acc.add(b) }

        val actualServings = recipe.actualServings
        val actualPortion = if (actualServings != null && actualServings > 0) {
            recipe.actualTotalCost?.divide(BigDecimal(actualServings), 6, RoundingMode.HALF_UP)
        } else null

        return RecipeDetailUiState(
            recipe = recipe,
            categoryName = recipe.categoryId?.let { id -> ctx.categories.firstOrNull { it.id == id }?.name },
            ingredients = ingredients,
            steps = steps,
            tips = recipe.tips,
            servings = currentServings,
            baseServings = recipe.baseServings,
            totalCost = cost.totalCost,
            portionCost = cost.portionCost,
            isCostComplete = cost.isComplete,
            missingCount = cost.missingCount,
            purchaseTotal = purchaseTotal,
            actualServings = actualServings,
            actualTotalCost = recipe.actualTotalCost,
            actualPortionCost = actualPortion,
            currency = ctx.settings.activeCurrency,
            isLoading = false
        )
    }

    fun setServings(value: Int) {
        servings.value = value.coerceAtLeast(1)
    }

    fun toggleFavorite(current: Boolean) {
        viewModelScope.launch { container.recipes.toggleFavorite(recipeId, !current) }
    }

    /**
     * Готовит сообщение с рецептом для другого пользователя.
     *
     * В сообщение идут состав, шаги, таймеры и, если помещается, фотография.
     */
    fun share(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val packet = container.shareBuilder.recipe(recipeId) ?: return@launch
            onReady(
                com.sk.app.data.share.ShareMessage.render(packet, state.value.currency)
            )
        }
    }

    /**
     * Задаёт набор каталогов рецепта.
     *
     * Рецепт без каталога не остаётся: если снят со всех, он возвращается
     * в «Мои блюда».
     */
    fun setCatalogs(ids: List<String>) {
        viewModelScope.launch {
            val target = ids.filter { it.isNotBlank() }.distinct()
            if (target.isEmpty()) {
                container.catalogs.removeRecipes(com.sk.app.domain.CatalogIds.MY_DISHES, listOf(recipeId))
                container.catalogs.addRecipes(com.sk.app.domain.CatalogIds.MY_DISHES, listOf(recipeId))
            } else {
                val current = container.catalogs.catalogsOfRecipe(recipeId)
                current.filter { it !in target }.forEach { catalogId ->
                    container.catalogs.removeRecipes(catalogId, listOf(recipeId))
                }
                target.forEach { catalogId ->
                    container.catalogs.addRecipes(catalogId, listOf(recipeId))
                }
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            container.recipes.deleteRecipe(recipeId)
            onDone()
        }
    }

    fun duplicate(onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val newId = container.recipes.duplicateRecipe(recipeId)
            if (newId != null) onDone(newId)
        }
    }

    fun setActualResult(servings: Int?, cost: BigDecimal?) {
        viewModelScope.launch { container.recipes.setActualResult(recipeId, servings, cost) }
    }

    fun setManualCost(ingredientId: Long, cost: BigDecimal?) {
        viewModelScope.launch {
            val dao = container.database.recipeDao()
            val ingredient = dao.ingredientById(ingredientId) ?: return@launch
            dao.updateIngredient(ingredient.copy(manualCost = cost))
        }
    }

    fun bindProduct(ingredientId: Long, productId: Long?) {
        viewModelScope.launch {
            val dao = container.database.recipeDao()
            val ingredient = dao.ingredientById(ingredientId) ?: return@launch
            dao.updateIngredient(ingredient.copy(productId = productId))
        }
    }

    fun addToShoppingList(listId: Long, servings: Int) {
        viewModelScope.launch { container.shopping.addRecipeToList(listId, recipeId, servings) }
    }
}
