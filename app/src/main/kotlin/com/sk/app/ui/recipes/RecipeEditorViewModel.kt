package com.sk.app.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.domain.ChatGpt
import com.sk.app.domain.MatchResult
import com.sk.app.domain.ProductCandidate
import com.sk.app.domain.ProductMatcher
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class IngredientDraft(
    val id: Long,
    val name: String = "",
    val quantity: String = "",
    val unit: String = "g",
    val note: String = "",
    val isOptional: Boolean = false,
    val isToTaste: Boolean = false,
    val productId: Long? = null,
    val productName: String? = null
)

data class TimerDraft(
    val id: Long,
    val name: String = "",
    val minutes: String = "5"
)

data class StepDraft(
    val id: Long,
    val title: String = "",
    val description: String = "",
    val ingredientIds: List<Long> = emptyList(),
    val timers: List<TimerDraft> = emptyList()
)

data class EditorUiState(
    val id: Long? = null,
    val name: String = "",
    val description: String = "",
    val categoryId: Long? = null,
    val photoPath: String? = null,
    val tagsText: String = "",
    val difficulty: String = "easy",
    val prepTime: String = "0",
    val cookTime: String = "0",
    val servings: String = "2",
    val tips: List<String> = emptyList(),
    val notes: String = "",
    val ingredients: List<IngredientDraft> = emptyList(),
    val steps: List<StepDraft> = emptyList(),
    val categories: List<RecipeCategoryEntity> = emptyList(),
    val products: List<ProductCandidate> = emptyList(),
    /** Каталоги, в которые попадёт рецепт. Пустой список означает «каталог не выбран». */
    val catalogIds: List<String> = emptyList(),
    val catalogNames: List<String> = emptyList(),
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val savedId: Long? = null,
    val error: String? = null
)

class RecipeEditorViewModel(
    private val container: AppContainer,
    private val recipeId: Long?,
    private val draft: com.sk.app.domain.RecipeDraft? = null,
    /** Каталог, в который рецепт попадёт сразу — например, текущий каталог. */
    private val initialCatalogId: String? = null
) : ViewModel() {

    private val state = MutableStateFlow(EditorUiState())
    private var nextIngredientId = -1L
    private var nextStepId = -1L
    private var nextTimerId = -1L

    val uiState: StateFlow<EditorUiState> = combine(
        state,
        container.recipes.observeCategories(),
        container.products.observeProducts()
    ) { current, categories, products ->
        current.copy(
            categories = categories,
            products = products.map { with ->
                ProductCandidate(
                    id = with.product.id,
                    name = with.product.name,
                    packUnit = with.product.packUnit,
                    aliases = with.aliases.map { it.alias },
                    hasPrice = with.product.packPrice != null
                )
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorUiState())

    init {
        viewModelScope.launch {
            if (recipeId != null && recipeId > 0) {
                val details = container.recipes.getRecipe(recipeId)
                if (details != null) {
                    val links = container.database.recipeDao().stepLinks(recipeId)
                    val ingredients = details.ingredients.map { ing ->
                        IngredientDraft(
                            id = ing.id,
                            name = ing.name,
                            quantity = ing.quantity.stripTrailingZeros().toPlainString(),
                            unit = ing.unit,
                            note = ing.note,
                            isOptional = ing.isOptional,
                            isToTaste = ing.isToTaste,
                            productId = ing.productId,
                            productName = ing.productId?.let { pid ->
                                container.database.productDao().getById(pid)?.product?.name
                            }
                        )
                    }
                    val steps = details.steps.map { step ->
                        StepDraft(
                            id = step.id,
                            title = step.title,
                            description = step.description,
                            ingredientIds = links.filter { it.stepId == step.id }.map { it.ingredientId },
                            timers = details.timers.filter { it.stepId == step.id }.map { timer ->
                                TimerDraft(
                                    id = timer.id,
                                    name = timer.name,
                                    minutes = (timer.durationSeconds / 60).toString()
                                )
                            }
                        )
                    }
                    state.value = state.value.copy(
                        id = details.recipe.id,
                        name = details.recipe.name,
                        description = details.recipe.description,
                        categoryId = details.recipe.categoryId,
                        photoPath = details.recipe.photoPath,
                        tagsText = details.recipe.tags.joinToString(", "),
                        difficulty = details.recipe.difficulty,
                        prepTime = details.recipe.prepTimeMinutes.toString(),
                        cookTime = details.recipe.cookTimeMinutes.toString(),
                        servings = details.recipe.baseServings.toString(),
                        tips = details.recipe.tips,
                        notes = details.recipe.notes,
                        ingredients = ingredients,
                        steps = steps,
                        isLoaded = true
                    )
                    applyCatalogs(container.catalogs.catalogsOfRecipe(recipeId))
                }
            } else if (draft != null) {
                applyDraft(draft)
                applyDefaultCatalogs()
            } else {
                applyDefaultCatalogs()
                state.value = state.value.copy(isLoaded = true)
            }
        }
    }

    /** Каталоги нового рецепта: текущий каталог или «Мои блюда». */
    private suspend fun applyDefaultCatalogs() {
        val all = container.catalogs.allCatalogs()
        val id = initialCatalogId
            ?: com.sk.app.domain.CatalogRules.defaultCatalog(all)?.id
            ?: return
        if (all.any { it.id == id }) {
            applyCatalogs(listOf(id))
        }
    }

    /** Проставляет выбранные каталоги вместе с их названиями. */
    private suspend fun applyCatalogs(ids: List<String>) {
        val all = container.catalogs.allCatalogs()
        val names = ids.mapNotNull { id -> all.firstOrNull { it.id == id }?.name }
        state.value = state.value.copy(catalogIds = ids, catalogNames = names)
    }

    /** Выбор каталогов пользователем. */
    fun setCatalogIds(ids: List<String>) {
        viewModelScope.launch { applyCatalogs(ids) }
    }

    private suspend fun applyDraft(draft: com.sk.app.domain.RecipeDraft) {
        val ingredients = draft.ingredients.map { ing ->
            IngredientDraft(
                id = nextIngredientId--,
                name = ing.name,
                quantity = com.sk.app.domain.ChatGpt.quantityOf(ing).toPlainString(),
                unit = ing.unit,
                note = ing.note,
                isOptional = ing.optional,
                isToTaste = ing.toTaste
            )
        }
        // Сопоставление идентификаторов импорта с локальными: шаги сохраняют состав.
        val ingredientIds = draft.ingredients.mapIndexed { index, ing ->
            ing.id to ingredients[index].id
        }.toMap()
        val steps = draft.steps.map { step ->
            StepDraft(
                id = nextStepId--,
                title = step.title,
                description = step.description,
                ingredientIds = step.ingredient_ids.mapNotNull { ingredientIds[it] },
                timers = step.timers.map { timer ->
                    TimerDraft(
                        id = nextTimerId--,
                        name = timer.name,
                        minutes = (timer.duration_seconds / 60).coerceAtLeast(1).toString()
                    )
                }
            )
        }
        state.value = state.value.copy(
            name = draft.name,
            description = draft.description,
            categoryId = resolveCategoryId(draft.category),
            tagsText = draft.tags.joinToString(", "),
            difficulty = draft.difficulty,
            prepTime = draft.prep_time_minutes.toString(),
            cookTime = draft.cook_time_minutes.toString(),
            servings = draft.servings.toString(),
            tips = draft.tips,
            ingredients = ingredients,
            steps = steps,
            isLoaded = true
        )
    }

    /**
     * Категория из ответа ChatGPT сопоставляется с локальным списком категорий.
     * Совпадение ищется без учёта регистра, при близком названии берётся
     * подходящая категория, незнакомая — создаётся как пользовательская.
     */
    private suspend fun resolveCategoryId(name: String): Long? {
        val title = name.trim()
        if (title.isEmpty()) return null
        val categories = container.recipes.categories()
        categories.firstOrNull { it.name.equals(title, ignoreCase = true) }?.let { return it.id }
        categories.firstOrNull {
            title.contains(it.name, ignoreCase = true) || it.name.contains(title, ignoreCase = true)
        }?.let { return it.id }
        return runCatching { container.recipes.insertCategory(title, isCustom = true) }.getOrNull()
    }

    // ------------------------------------------------------------- поля формы

    fun setName(value: String) = update { copy(name = value) }
    fun setDescription(value: String) = update { copy(description = value) }
    fun setCategory(value: Long?) = update { copy(categoryId = value) }
    fun setPhotoPath(value: String?) = update { copy(photoPath = value) }
    fun setTags(value: String) = update { copy(tagsText = value) }
    fun setDifficulty(value: String) = update { copy(difficulty = value) }
    fun setPrepTime(value: String) = update { copy(prepTime = value.filter { it.isDigit() }) }
    fun setCookTime(value: String) = update { copy(cookTime = value.filter { it.isDigit() }) }
    fun setServings(value: String) = update { copy(servings = value.filter { it.isDigit() }) }
    fun setNotes(value: String) = update { copy(notes = value) }

    fun setTips(tips: List<String>) = update { copy(tips = tips) }

    // ------------------------------------------------------------ ингредиенты

    fun addIngredient() = update {
        copy(ingredients = ingredients + IngredientDraft(id = nextIngredientId--, name = ""))
    }

    fun updateIngredient(id: Long, transform: (IngredientDraft) -> IngredientDraft) = update {
        copy(ingredients = ingredients.map { if (it.id == id) transform(it) else it })
    }

    fun removeIngredient(id: Long) = update {
        copy(
            ingredients = ingredients.filterNot { it.id == id },
            steps = steps.map { step -> step.copy(ingredientIds = step.ingredientIds.filterNot { it == id }) }
        )
    }

    fun bindProduct(ingredientId: Long, product: ProductCandidate?) = update {
        copy(
            ingredients = ingredients.map {
                if (it.id == ingredientId) it.copy(productId = product?.id, productName = product?.name) else it
            }
        )
    }

    // ------------------------------------------------------------------ шаги

    fun addStep() = update {
        copy(steps = steps + StepDraft(id = nextStepId--, title = "", description = ""))
    }

    fun updateStep(id: Long, transform: (StepDraft) -> StepDraft) = update {
        copy(steps = steps.map { if (it.id == id) transform(it) else it })
    }

    fun removeStep(id: Long) = update {
        copy(steps = steps.filterNot { it.id == id })
    }

    fun moveStep(from: Int, to: Int) = update {
        if (from !in steps.indices || to !in steps.indices) return@update this
        val reordered = steps.toMutableList()
        val item = reordered.removeAt(from)
        reordered.add(to, item)
        copy(steps = reordered)
    }

    fun toggleStepIngredient(stepId: Long, ingredientId: Long) = update {
        copy(
            steps = steps.map { step ->
                if (step.id != stepId) step else {
                    val exists = step.ingredientIds.contains(ingredientId)
                    step.copy(
                        ingredientIds = if (exists) step.ingredientIds - ingredientId
                        else step.ingredientIds + ingredientId
                    )
                }
            }
        )
    }

    fun addTimer(stepId: Long) = update {
        copy(
            steps = steps.map { step ->
                if (step.id != stepId) step
                else step.copy(timers = step.timers + TimerDraft(id = nextTimerId--, name = "Таймер"))
            }
        )
    }

    fun updateTimer(stepId: Long, timerId: Long, transform: (TimerDraft) -> TimerDraft) = update {
        copy(
            steps = steps.map { step ->
                if (step.id != stepId) step
                else step.copy(timers = step.timers.map { if (it.id == timerId) transform(it) else it })
            }
        )
    }

    fun removeTimer(stepId: Long, timerId: Long) = update {
        copy(
            steps = steps.map { step ->
                if (step.id != stepId) step
                else step.copy(timers = step.timers.filterNot { it.id == timerId })
            }
        )
    }

    private fun update(transform: EditorUiState.() -> EditorUiState) {
        state.value = state.value.transform()
    }

    // ----------------------------------------------------------------- сохранение

    fun save(onSaved: (Long) -> Unit) {
        val current = state.value
        val name = current.name.trim()
        if (name.isEmpty()) {
            state.value = current.copy(error = "Укажите название рецепта")
            return
        }
        if (current.ingredients.none { it.name.isNotBlank() }) {
            state.value = current.copy(error = "Добавьте хотя бы один ингредиент")
            return
        }
        if (current.catalogIds.isEmpty()) {
            state.value = current.copy(error = "Выберите каталог для рецепта")
            return
        }
        state.value = current.copy(isSaving = true, error = null)

        viewModelScope.launch {
            try {
                val input = com.sk.app.data.repo.RecipeInput(
                    id = current.id,
                    name = name,
                    description = current.description,
                    categoryId = current.categoryId,
                    photoPath = current.photoPath,
                    tags = current.tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                    difficulty = current.difficulty,
                    prepTimeMinutes = current.prepTime.toIntOrNull() ?: 0,
                    cookTimeMinutes = current.cookTime.toIntOrNull() ?: 0,
                    baseServings = current.servings.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                    actualServings = null,
                    actualTotalCost = null,
                    tips = current.tips,
                    notes = current.notes,
                    catalogIds = current.catalogIds,
                    ingredients = current.ingredients.filter { it.name.isNotBlank() }.mapIndexed { index, ing ->
                        com.sk.app.data.repo.IngredientInput(
                            id = ing.id,
                            name = ing.name,
                            quantity = ing.quantity.toBigDecimalOrZero(),
                            unit = ing.unit,
                            note = ing.note,
                            isOptional = ing.isOptional,
                            isToTaste = ing.isToTaste,
                            productId = ing.productId,
                            manualCost = null,
                            customFactor = null
                        )
                    },
                    steps = current.steps.map { step ->
                        com.sk.app.data.repo.StepInput(
                            id = step.id,
                            orderIndex = 0,
                            title = step.title,
                            description = step.description,
                            durationSeconds = null,
                            ingredientIds = step.ingredientIds,
                            timers = step.timers.map { timer ->
                                com.sk.app.data.repo.TimerInput(
                                    id = timer.id,
                                    name = timer.name,
                                    durationSeconds = (timer.minutes.toIntOrNull() ?: 1).coerceAtLeast(1) * 60
                                )
                            }
                        )
                    }
                )
                val id = container.recipes.saveRecipe(input)
                state.value = state.value.copy(isSaving = false, savedId = id)
                onSaved(id)
            } catch (e: Exception) {
                state.value = state.value.copy(isSaving = false, error = e.message ?: "Не удалось сохранить рецепт")
            }
        }
    }

    fun clearError() = update { copy(error = null) }

    /** Подбор продуктов для ингредиента. */
    fun matchProducts(ingredientName: String): MatchResult = ProductMatcher.match(ingredientName, state.value.products)

    fun unitTitle(code: String) = Units.title(code)
}

private fun String.toBigDecimalOrZero(): BigDecimal =
    runCatching { BigDecimal(this.replace(',', '.')) }.getOrDefault(BigDecimal.ZERO)
